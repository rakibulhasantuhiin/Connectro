import React, { useEffect, useMemo, useState } from 'react';
import {
  Ban,
  Bookmark,
  Cake,
  Flag,
  Globe,
  Grid,
  Heart,
  List,
  Lock,
  MessageCircle,
  Phone,
  UserCheck,
  UserPlus,
  Video,
  X
} from 'lucide-react';
import {
  blockUser,
  cancelFollowRequest,
  followOrRequestUser,
  getFollowers,
  getFollowing,
  getOrCreateDirectChat,
  getRelationshipStatus,
  getUser,
  observeUser,
  reportUser,
  unfollowUser
} from '../services/connectroService';
import { observePostsByAuthor, postBookmarkIdFor } from '../services/feedService';
import {
  type FeedPost,
  type PostReactionType,
  type Story,
  type UserProfile,
  formatBirthDate,
  formatLastSeenMs,
  getPostCardGradient,
  isActuallyOnline,
  resolveLastSeenMs,
  resolvedReactionsTotal
} from '../types/models';
import { AvatarView, ErrorAlert, LoadingSpinner, NameWithBadge } from './CommonUi';
import { FeedPostCard, ReactorsModal } from './FeedComponents';

function resolveMediaSrc(raw?: string): string {
  if (!raw) return '';
  if (raw.startsWith('http://') || raw.startsWith('https://') || raw.startsWith('data:')) {
    return raw;
  }
  return `data:image/jpeg;base64,${raw}`;
}

export const UserProfileModal: React.FC<{
  targetUid: string;
  currentUser: UserProfile;
  isAdmin?: boolean;
  allStories?: Story[];
  myReactions?: Record<string, PostReactionType>;
  savedIds?: Set<string>;
  onClose: () => void;
  onOpenChat: (chatId: string) => void;
  onStartCall: (targetUser: UserProfile, isVideo?: boolean) => void;
  onOpenStoryGroup?: (ownerUid: string) => void;
  onOpenPostDetail?: (postId: string, focusComment: boolean) => void;
  onOpenSaved?: () => void;
  onReact?: (post: FeedPost, type: PostReactionType, forceSet: boolean) => void;
  onShare?: (post: FeedPost) => void;
  onToggleSave?: (post: FeedPost) => void;
  onDeletePost?: (post: FeedPost) => void;
}> = ({
  targetUid,
  currentUser,
  isAdmin = false,
  allStories = [],
  myReactions = {},
  savedIds = new Set<string>(),
  onClose,
  onOpenChat,
  onStartCall,
  onOpenStoryGroup,
  onOpenPostDetail,
  onOpenSaved,
  onReact,
  onShare,
  onToggleSave,
  onDeletePost
}) => {
  const [profile, setProfile] = useState<UserProfile | null>(null);
  const [relationship, setRelationship] = useState<'FOLLOWING' | 'REQUESTED' | 'NONE'>('NONE');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [listMode, setListMode] = useState<'FOLLOWERS' | 'FOLLOWING' | null>(null);
  const [listUsers, setListUsers] = useState<UserProfile[]>([]);
  const [listLoading, setListLoading] = useState(false);
  const [showReport, setShowReport] = useState(false);
  const [reportReason, setReportReason] = useState('Spam or Harassment');
  const [reportDetails, setReportDetails] = useState('');
  const [nowMs, setNowMs] = useState(() => Date.now());

  // Posts state
  const [posts, setPosts] = useState<FeedPost[]>([]);
  const [postsLoading, setPostsLoading] = useState(false);
  const [postsViewMode, setPostsViewMode] = useState<'GRID' | 'LIST'>('GRID');
  const [reactorsPostId, setReactorsPostId] = useState<string | null>(null);

  const isMe = targetUid === currentUser.uid;
  const hasActiveStory = useMemo(
    () => allStories.some((s) => s.userId === targetUid),
    [allStories, targetUid]
  );

  useEffect(() => {
    const id = window.setInterval(() => setNowMs(Date.now()), 30_000);
    return () => clearInterval(id);
  }, []);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !reactorsPostId) onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose, reactorsPostId]);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError(null);
    setListMode(null);
    setPosts([]);
    const unsub = observeUser(
      targetUid,
      (u) => {
        if (!active) return;
        setProfile(u);
        setNowMs(Date.now());
        setLoading(false);
      },
      (e) => {
        if (!active) return;
        setError(e.message || 'Failed to load profile');
        setLoading(false);
      }
    );
    if (!isMe) {
      getRelationshipStatus(currentUser.uid, targetUid)
        .then((rel) => {
          if (active) setRelationship(rel);
        })
        .catch(() => {});
    }
    return () => {
      active = false;
      unsub();
    };
  }, [targetUid, currentUser.uid, isMe]);

  const canViewFull =
    !profile ||
    profile.accountPrivacy !== 'PRIVATE' ||
    isMe ||
    isAdmin ||
    relationship === 'FOLLOWING';

  useEffect(() => {
    if (!profile || !canViewFull) {
      setPosts([]);
      setPostsLoading(false);
      return;
    }
    setPostsLoading(true);
    const unsub = observePostsByAuthor(
      profile.uid,
      (list) => {
        setPosts(list);
        setPostsLoading(false);
      },
      () => setPostsLoading(false)
    );
    return () => unsub();
  }, [profile?.uid, canViewFull]); // eslint-disable-line react-hooks/exhaustive-deps

  const handleFollowToggle = async () => {
    if (!profile) return;
    setBusy(true);
    setError(null);
    try {
      if (relationship === 'FOLLOWING') {
        await unfollowUser(profile.uid);
        setRelationship('NONE');
        setProfile({ ...profile, followersCount: Math.max(0, profile.followersCount - 1) });
      } else if (relationship === 'REQUESTED') {
        await cancelFollowRequest(profile.uid);
        setRelationship('NONE');
      } else {
        const res = await followOrRequestUser(currentUser, profile);
        setRelationship(res);
      }
      const fresh = await getUser(profile.uid);
      if (fresh) setProfile(fresh);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Action failed');
    } finally {
      setBusy(false);
    }
  };

  const handleMessage = async () => {
    if (!profile) return;
    setBusy(true);
    setError(null);
    try {
      const chatId = await getOrCreateDirectChat(profile.uid);
      onClose();
      onOpenChat(chatId);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not open chat');
    } finally {
      setBusy(false);
    }
  };

  const openList = async (mode: 'FOLLOWERS' | 'FOLLOWING') => {
    if (!profile) return;
    setListMode(mode);
    setListLoading(true);
    setError(null);
    try {
      const isPub = profile.accountPrivacy === 'PUBLIC';
      const rows =
        mode === 'FOLLOWERS'
          ? await getFollowers(profile.uid, currentUser.uid, isPub)
          : await getFollowing(profile.uid, currentUser.uid, isPub);
      setListUsers(rows);
    } catch (e) {
      setListUsers([]);
      setError(e instanceof Error ? e.message : 'Could not load list');
    } finally {
      setListLoading(false);
    }
  };

  const handleBlock = async () => {
    if (!profile) return;
    setBusy(true);
    try {
      await blockUser(profile);
      onClose();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to block user');
    } finally {
      setBusy(false);
    }
  };

  const handleReportSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!profile) return;
    await reportUser({
      reportedUid: profile.uid,
      reportedUsername: profile.username,
      reason: reportReason,
      details: reportDetails
    });
    setShowReport(false);
    setReportDetails('');
  };

  return (
    <div
      className="fixed inset-0 z-50 bg-black/55 backdrop-blur-sm flex items-stretch sm:items-center justify-center sm:p-4 animate-liquid-fade"
      onClick={onClose}
    >
      <div
        className="w-full sm:max-w-xl sm:max-h-[92vh] overflow-y-auto bg-[var(--bg-app)] sm:rounded-3xl sm:border border-[var(--border-subtle)] shadow-2xl relative animate-liquid-pop"
        onClick={(e) => e.stopPropagation()}
      >
        {loading ? (
          <div className="p-10 relative">
            <button
              type="button"
              onClick={onClose}
              className="absolute top-4 right-4 w-9 h-9 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
              aria-label="Close profile"
            >
              <X size={18} />
            </button>
            <LoadingSpinner label="Loading profile..." />
          </div>
        ) : !profile ? (
          <div className="p-6 relative">
            <button
              type="button"
              onClick={onClose}
              className="absolute top-4 right-4 w-9 h-9 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
              aria-label="Close profile"
            >
              <X size={18} />
            </button>
            <div className="pt-8">
              <ErrorAlert message={error || 'Profile not found.'} />
            </div>
          </div>
        ) : (() => {
          const online = canViewFull && isActuallyOnline(profile, nowMs);
          const lastSeenMs = resolveLastSeenMs(profile);
          const isPrivate = profile.accountPrivacy === 'PRIVATE';

          return (
            <div className="pb-6">
              {/* Gradient Cover Banner */}
              <div className="relative h-32 sm:h-36 overflow-hidden sm:rounded-t-3xl bg-gradient-to-br from-[#1E6FFF] via-[#5B4BFF] to-[#00C2A8]">
                <div className="absolute -top-10 -right-10 w-44 h-44 rounded-full bg-white/18 blur-2xl pointer-events-none" />
                <div className="absolute -bottom-12 -left-10 w-48 h-48 rounded-full bg-[#00FFD1]/20 blur-2xl pointer-events-none" />

                {/* Floating Privacy Badge */}
                <div className="absolute top-3.5 left-3.5 inline-flex items-center gap-1 px-2.5 py-1 rounded-full bg-black/30 backdrop-blur-md text-white text-[11px] font-semibold border border-white/20">
                  {isPrivate ? <Lock size={12} /> : <Globe size={12} />}
                  <span>{isPrivate ? 'Private' : 'Public'}</span>
                </div>

                {/* Close button */}
                <button
                  type="button"
                  onClick={onClose}
                  className="absolute top-3.5 right-3.5 w-9 h-9 rounded-full bg-black/30 hover:bg-black/45 backdrop-blur-md text-white border border-white/20 flex items-center justify-center cursor-pointer transition"
                  aria-label="Close profile"
                >
                  <X size={18} />
                </button>
              </div>

              {/* Overlapping Avatar + Identity */}
              <div className="px-5 flex flex-col items-center text-center">
                <div
                  className={`-mt-12 relative rounded-full p-1 bg-[var(--bg-app)] shadow-lg ${
                    canViewFull && hasActiveStory && onOpenStoryGroup ? 'cursor-pointer' : ''
                  }`}
                  onClick={() => {
                    if (canViewFull && hasActiveStory && onOpenStoryGroup) {
                      onOpenStoryGroup(profile.uid);
                    }
                  }}
                  title={canViewFull && hasActiveStory ? 'View story' : undefined}
                >
                  <div className={canViewFull && hasActiveStory ? 'p-[2.5px] rounded-full connectro-ring' : ''}>
                    <AvatarView
                      avatarData={profile.avatarData}
                      displayName={profile.displayName}
                      size="xl"
                      isOnline={online}
                    />
                  </div>
                </div>

                <h2 className="mt-2.5 text-xl font-extrabold max-w-full px-2">
                  <NameWithBadge name={profile.displayName} verified={profile.verified} badgeSize={18} />
                </h2>
                <div className="text-sm text-[var(--text-secondary)]">@{profile.username || 'user'}</div>

                {canViewFull && (
                  <div
                    className={`text-xs font-medium mt-1 ${
                      online ? 'text-[#22C55E]' : 'text-[var(--text-secondary)]'
                    }`}
                  >
                    {online
                      ? 'Online now'
                      : lastSeenMs > 0
                      ? `Last seen ${formatLastSeenMs(lastSeenMs, nowMs)}`
                      : 'Offline'}
                  </div>
                )}

                {canViewFull ? (
                  <>
                    {profile.bio && (
                      <p className="mt-3 text-sm text-[var(--text-primary)]/90 bg-[var(--bg-surface-variant)]/55 px-4 py-2.5 rounded-2xl w-full leading-relaxed">
                        {profile.bio}
                      </p>
                    )}

                    <div className="mt-2.5 flex flex-wrap items-center justify-center gap-2">
                      <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-[#1E6FFF]/10 text-[#1E6FFF] text-xs font-semibold">
                        <Cake size={13} />
                        <span>Born {formatBirthDate(profile)}</span>
                      </span>
                      {hasActiveStory && onOpenStoryGroup && (
                        <button
                          type="button"
                          onClick={() => onOpenStoryGroup(profile.uid)}
                          className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-gradient-to-r from-[#1E6FFF]/15 to-[#00C2A8]/15 text-[#1E6FFF] text-xs font-semibold cursor-pointer hover:opacity-85 transition"
                        >
                          <span>View Story</span>
                        </button>
                      )}
                    </div>
                  </>
                ) : (
                  <div className="mt-4 w-full p-4 rounded-2xl bg-[var(--bg-surface-variant)]/55 border border-[var(--border-subtle)] flex items-center gap-3.5 text-left">
                    <div className="w-11 h-11 rounded-full bg-[#1E6FFF]/12 text-[#1E6FFF] flex items-center justify-center shrink-0">
                      <Lock size={19} />
                    </div>
                    <div className="min-w-0">
                      <div className="text-sm font-bold">This Account is Private</div>
                      <div className="text-xs text-[var(--text-secondary)] mt-0.5 leading-snug">
                        Follow to view bio, details, stories, posts &amp; calls, or send a Message Request.
                      </div>
                    </div>
                  </div>
                )}

                {/* 3-Stat Strip: Posts / Followers / Following */}
                <div className="grid grid-cols-3 gap-2.5 w-full mt-5">
                  <div className="p-3 rounded-2xl liquid-glass">
                    <div className="text-lg font-extrabold">{canViewFull ? posts.length : '—'}</div>
                    <div className="text-[11px] font-medium text-[var(--text-secondary)]">Posts</div>
                  </div>
                  <button
                    type="button"
                    disabled={!canViewFull}
                    onClick={() => canViewFull && openList('FOLLOWERS')}
                    className={`p-3 rounded-2xl liquid-glass transition ${
                      canViewFull ? 'hover:border-[#1E6FFF]/40 cursor-pointer' : 'opacity-80 cursor-default'
                    }`}
                  >
                    <div className="text-lg font-extrabold">{profile.followersCount}</div>
                    <div className="text-[11px] font-medium text-[var(--text-secondary)]">Followers</div>
                  </button>
                  <button
                    type="button"
                    disabled={!canViewFull}
                    onClick={() => canViewFull && openList('FOLLOWING')}
                    className={`p-3 rounded-2xl liquid-glass transition ${
                      canViewFull ? 'hover:border-[#1E6FFF]/40 cursor-pointer' : 'opacity-80 cursor-default'
                    }`}
                  >
                    <div className="text-lg font-extrabold">{profile.followingCount}</div>
                    <div className="text-[11px] font-medium text-[var(--text-secondary)]">Following</div>
                  </button>
                </div>

                {/* Action buttons */}
                {isMe ? (
                  onOpenSaved && (
                    <button
                      type="button"
                      onClick={() => {
                        onClose();
                        onOpenSaved();
                      }}
                      className="mt-4 w-full py-2.5 px-4 rounded-xl bg-[#1E6FFF]/12 hover:bg-[#1E6FFF]/20 text-[#1E6FFF] font-semibold text-xs flex items-center justify-center gap-2 transition cursor-pointer"
                    >
                      <Bookmark size={15} />
                      <span>Open Saved Posts &amp; Messages</span>
                    </button>
                  )
                ) : (
                  <>
                    <div className={`grid gap-2 w-full mt-4 ${canViewFull ? 'grid-cols-2 sm:grid-cols-4' : 'grid-cols-2'}`}>
                      <button
                        type="button"
                        disabled={busy}
                        onClick={handleFollowToggle}
                        className={`py-2.5 px-2 rounded-xl font-semibold text-xs flex items-center justify-center gap-1.5 transition cursor-pointer ${
                          relationship === 'FOLLOWING'
                            ? 'bg-[var(--bg-surface-variant)] text-[var(--text-primary)]'
                            : relationship === 'REQUESTED'
                            ? 'bg-amber-500/15 text-amber-600 dark:text-amber-300'
                            : 'bg-[#1E6FFF] text-white'
                        }`}
                      >
                        {relationship === 'FOLLOWING' ? (
                          <>
                            <UserCheck size={15} />
                            <span>Following</span>
                          </>
                        ) : relationship === 'REQUESTED' ? (
                          <span>Requested</span>
                        ) : (
                          <>
                            <UserPlus size={15} />
                            <span>{isPrivate ? 'Request' : 'Follow'}</span>
                          </>
                        )}
                      </button>

                      <button
                        type="button"
                        disabled={busy}
                        onClick={handleMessage}
                        className="py-2.5 px-2 rounded-xl bg-[#00C2A8]/15 text-[#00A892] dark:text-[#66E8D6] font-semibold text-xs flex items-center justify-center gap-1.5 hover:bg-[#00C2A8]/25 transition cursor-pointer"
                      >
                        <MessageCircle size={15} />
                        <span>{canViewFull ? 'Message' : 'Msg Request'}</span>
                      </button>

                      {canViewFull && (
                        <>
                          <button
                            type="button"
                            disabled={busy}
                            onClick={() => {
                              onClose();
                              onStartCall(profile, false);
                            }}
                            className="py-2.5 px-2 rounded-xl bg-emerald-500/15 text-emerald-600 dark:text-emerald-400 font-semibold text-xs flex items-center justify-center gap-1.5 hover:bg-emerald-500/25 transition cursor-pointer"
                            title="Voice Call"
                          >
                            <Phone size={15} />
                            <span>Call</span>
                          </button>

                          <button
                            type="button"
                            disabled={busy}
                            onClick={() => {
                              onClose();
                              onStartCall(profile, true);
                            }}
                            className="py-2.5 px-2 rounded-xl bg-[#1E6FFF]/15 text-[#1E6FFF] dark:text-[#66A3FF] font-semibold text-xs flex items-center justify-center gap-1.5 hover:bg-[#1E6FFF]/25 transition cursor-pointer"
                            title="Video Call"
                          >
                            <Video size={15} />
                            <span>Video</span>
                          </button>
                        </>
                      )}
                    </div>

                    <div className="flex gap-4 mt-3 text-xs">
                      <button
                        type="button"
                        onClick={handleBlock}
                        className="inline-flex items-center gap-1 text-red-500 hover:underline cursor-pointer"
                      >
                        <Ban size={13} />
                        <span>Block User</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => setShowReport(!showReport)}
                        className="inline-flex items-center gap-1 text-[var(--text-secondary)] hover:underline cursor-pointer"
                      >
                        <Flag size={13} />
                        <span>Report</span>
                      </button>
                    </div>
                  </>
                )}

                {showReport && (
                  <form
                    onSubmit={handleReportSubmit}
                    className="w-full mt-4 p-3 rounded-2xl bg-[var(--bg-surface-variant)]/50 text-left space-y-2"
                  >
                    <input
                      type="text"
                      value={reportReason}
                      onChange={(e) => setReportReason(e.target.value)}
                      className="w-full px-3 py-2 rounded-xl bg-[var(--bg-surface)] border border-[var(--border-subtle)] text-xs"
                      placeholder="Reason"
                      required
                    />
                    <textarea
                      rows={2}
                      value={reportDetails}
                      onChange={(e) => setReportDetails(e.target.value)}
                      className="w-full px-3 py-2 rounded-xl bg-[var(--bg-surface)] border border-[var(--border-subtle)] text-xs"
                      placeholder="Details (optional)"
                    />
                    <button
                      type="submit"
                      className="w-full py-2 rounded-xl bg-red-500 text-white text-xs font-semibold cursor-pointer"
                    >
                      Submit Report
                    </button>
                  </form>
                )}

                {error && (
                  <div className="w-full mt-3">
                    <ErrorAlert message={error} onDismiss={() => setError(null)} />
                  </div>
                )}

                {listMode && (
                  <div className="w-full mt-4 pt-4 border-t border-[var(--border-subtle)] text-left">
                    <div className="flex items-center justify-between mb-2">
                      <span className="text-xs font-bold uppercase tracking-wider text-[var(--text-secondary)]">
                        {listMode}
                      </span>
                      <button
                        type="button"
                        onClick={() => setListMode(null)}
                        className="text-xs text-[#1E6FFF] font-semibold cursor-pointer"
                      >
                        Hide
                      </button>
                    </div>
                    {listLoading ? (
                      <LoadingSpinner label="Loading..." />
                    ) : listUsers.length === 0 ? (
                      <p className="text-xs text-[var(--text-secondary)]">No users to show.</p>
                    ) : (
                      <div className="max-h-48 overflow-y-auto space-y-2">
                        {listUsers.map((u) => (
                          <div
                            key={u.uid}
                            className="flex items-center gap-2.5 p-2 rounded-xl bg-[var(--bg-surface-variant)]/40"
                          >
                            <AvatarView
                              avatarData={u.avatarData}
                              displayName={u.displayName}
                              size="sm"
                              isOnline={isActuallyOnline(u)}
                            />
                            <div className="min-w-0 flex-1">
                              <NameWithBadge
                                name={u.displayName}
                                verified={u.verified}
                                className="text-xs font-semibold block"
                                badgeSize={12}
                              />
                              <div className="text-[11px] text-[var(--text-secondary)] truncate">
                                @{u.username}
                              </div>
                            </div>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                )}

                {/* Posts Section with Grid / List Switcher */}
                {canViewFull && (
                  <div className="w-full mt-5 pt-4 border-t border-[var(--border-subtle)] text-left">
                    <div className="flex items-center justify-between mb-3">
                      <span className="text-xs font-bold uppercase tracking-wider text-[var(--text-secondary)]">
                        Posts ({posts.length})
                      </span>
                      <div className="inline-flex items-center p-0.5 rounded-xl bg-[var(--bg-surface-variant)]/70">
                        <button
                          type="button"
                          onClick={() => setPostsViewMode('GRID')}
                          aria-label="Grid view"
                          className={`px-2.5 py-1.5 rounded-lg flex items-center gap-1 text-xs font-semibold cursor-pointer transition ${
                            postsViewMode === 'GRID'
                              ? 'bg-[var(--bg-surface)] text-[#1E6FFF] shadow-sm'
                              : 'text-[var(--text-secondary)]'
                          }`}
                        >
                          <Grid size={14} />
                          <span>Grid</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => setPostsViewMode('LIST')}
                          aria-label="List view"
                          className={`px-2.5 py-1.5 rounded-lg flex items-center gap-1 text-xs font-semibold cursor-pointer transition ${
                            postsViewMode === 'LIST'
                              ? 'bg-[var(--bg-surface)] text-[#1E6FFF] shadow-sm'
                              : 'text-[var(--text-secondary)]'
                          }`}
                        >
                          <List size={14} />
                          <span>List</span>
                        </button>
                      </div>
                    </div>

                    {postsLoading ? (
                      <LoadingSpinner label="Loading posts..." />
                    ) : posts.length === 0 ? (
                      <div className="py-8 rounded-2xl bg-[var(--bg-surface-variant)]/35 text-center text-xs text-[var(--text-secondary)]">
                        {isMe ? 'You have not shared any posts yet.' : 'No posts yet.'}
                      </div>
                    ) : postsViewMode === 'GRID' ? (
                      <div className="grid grid-cols-3 gap-1.5">
                        {posts.map((p) => {
                          const totalRx = resolvedReactionsTotal(p);
                          const gradient = !p.mediaData && p.cardTheme ? getPostCardGradient(p.cardTheme) : null;
                          return (
                            <button
                              key={p.id}
                              type="button"
                              onClick={() => {
                                if (onOpenPostDetail) {
                                  onClose();
                                  onOpenPostDetail(p.id, false);
                                }
                              }}
                              className="group relative aspect-square rounded-xl overflow-hidden bg-[var(--bg-surface-variant)] border border-[var(--border-subtle)]/50 cursor-pointer text-left"
                            >
                              {p.mediaData ? (
                                <img
                                  src={resolveMediaSrc(p.mediaData)}
                                  alt={p.text || 'Post'}
                                  className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
                                />
                              ) : gradient ? (
                                <div
                                  className="w-full h-full p-2.5 flex items-center justify-center text-center text-white font-bold text-[11px] leading-snug"
                                  style={{ background: gradient }}
                                >
                                  <span className="line-clamp-4">{p.text}</span>
                                </div>
                              ) : (
                                <div className="w-full h-full p-2.5 flex flex-col justify-between bg-gradient-to-br from-[#1E6FFF]/8 via-transparent to-[#00C2A8]/10">
                                  {p.moodTag && (
                                    <span className="self-start px-1.5 py-0.5 rounded-full bg-[#1E6FFF]/14 text-[#1E6FFF] text-[9px] font-bold truncate max-w-full">
                                      {p.moodTag}
                                    </span>
                                  )}
                                  <span className="text-[11px] font-medium text-[var(--text-primary)] line-clamp-4 leading-snug">
                                    {p.text || 'Shared post'}
                                  </span>
                                </div>
                              )}
                              <div className="absolute inset-x-0 bottom-0 px-1.5 py-1 bg-gradient-to-t from-black/65 via-black/30 to-transparent text-white text-[10px] font-semibold flex items-center gap-2">
                                <span className="inline-flex items-center gap-0.5">
                                  <Heart size={10} />
                                  {totalRx}
                                </span>
                                <span className="inline-flex items-center gap-0.5">
                                  <MessageCircle size={10} />
                                  {p.commentsCount || 0}
                                </span>
                              </div>
                            </button>
                          );
                        })}
                      </div>
                    ) : (
                      <div className="space-y-3">
                        {posts.map((p) => (
                          <FeedPostCard
                            key={p.id}
                            post={p}
                            currentUid={currentUser.uid}
                            isAdmin={isAdmin}
                            myReaction={myReactions[p.id] || null}
                            isSaved={savedIds.has(postBookmarkIdFor(p.id))}
                            hasActiveStory={hasActiveStory}
                            onOpenAuthorStory={
                              onOpenStoryGroup ? () => onOpenStoryGroup(p.authorUid) : undefined
                            }
                            onReact={(type, forceSet) => onReact?.(p, type, forceSet)}
                            onOpenComments={() => {
                              if (onOpenPostDetail) {
                                onClose();
                                onOpenPostDetail(p.id, true);
                              }
                            }}
                            onOpenPostDetail={() => {
                              if (onOpenPostDetail) {
                                onClose();
                                onOpenPostDetail(p.id, false);
                              }
                            }}
                            onOpenReactors={() => setReactorsPostId(p.id)}
                            onShare={() => onShare?.(p)}
                            onToggleSave={onToggleSave ? () => onToggleSave(p) : undefined}
                            onOpenAuthorProfile={() => {}}
                            onDeletePost={() => onDeletePost?.(p)}
                          />
                        ))}
                      </div>
                    )}
                  </div>
                )}
              </div>
            </div>
          );
        })()}
      </div>

      {reactorsPostId && (
        <ReactorsModal
          postId={reactorsPostId}
          onClose={() => setReactorsPostId(null)}
          onOpenUserProfile={(uid) => {
            setReactorsPostId(null);
            if (uid !== targetUid) onClose();
          }}
        />
      )}
    </div>
  );
};
