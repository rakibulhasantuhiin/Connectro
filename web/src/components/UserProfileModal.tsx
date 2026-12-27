import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  BadgeCheck,
  Ban,
  Bookmark,
  Cake,
  Calendar,
  Camera,
  Copy,
  Flag,
  Globe,
  Grid,
  Heart,
  Info,
  List,
  Lock,
  MessageCircle,
  MoreVertical,
  Share2,
  Trash2,
  UserCheck,
  UserPlus,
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
  unfollowUser,
  updateCoverPhoto
} from '../services/connectroService';
import { observePostsByAuthor, postBookmarkIdFor } from '../services/feedService';
import { compressCoverPhotoToDataUri } from '../services/mediaUtils';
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
  resolvedReactionsTotal,
  tsToMillis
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

function formatJoinedDate(user: UserProfile): string {
  const ms = tsToMillis(user.createdAt);
  if (ms <= 0) return 'Connectro member';
  try {
    return new Date(ms).toLocaleDateString(undefined, {
      year: 'numeric',
      month: 'long',
      day: 'numeric'
    });
  } catch {
    return 'Connectro member';
  }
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
  onStartCall?: (targetUser: UserProfile, isVideo?: boolean) => void;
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
  const [coverBusy, setCoverBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [toast, setToast] = useState<string | null>(null);
  const [listMode, setListMode] = useState<'FOLLOWERS' | 'FOLLOWING' | null>(null);
  const [listUsers, setListUsers] = useState<UserProfile[]>([]);
  const [listLoading, setListLoading] = useState(false);

  // Three-dot menu & secondary dialogs
  const [showMenu, setShowMenu] = useState(false);
  const [showAbout, setShowAbout] = useState(false);
  const [showReport, setShowReport] = useState(false);
  const [reportReason, setReportReason] = useState('Spam or Harassment');
  const [reportDetails, setReportDetails] = useState('');
  const [nowMs, setNowMs] = useState(() => Date.now());
  const menuWrapRef = useRef<HTMLDivElement | null>(null);
  const coverInputRef = useRef<HTMLInputElement | null>(null);

  // Posts state (LIST is default & first!)
  const [posts, setPosts] = useState<FeedPost[]>([]);
  const [postsLoading, setPostsLoading] = useState(false);
  const [postsViewMode, setPostsViewMode] = useState<'LIST' | 'GRID'>('LIST');
  const [reactorsPostId, setReactorsPostId] = useState<string | null>(null);

  const isMe = targetUid === currentUser.uid;
  const hasActiveStory = useMemo(
    () => allStories.some((s) => s.userId === targetUid),
    [allStories, targetUid]
  );

  const flashToast = (msg: string) => {
    setToast(msg);
    window.setTimeout(() => setToast((cur) => (cur === msg ? null : cur)), 2400);
  };

  useEffect(() => {
    const id = window.setInterval(() => setNowMs(Date.now()), 30_000);
    return () => clearInterval(id);
  }, []);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        if (showMenu) setShowMenu(false);
        else if (showAbout) setShowAbout(false);
        else if (showReport) setShowReport(false);
        else if (!reactorsPostId) onClose();
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose, reactorsPostId, showMenu, showAbout, showReport]);

  useEffect(() => {
    if (!showMenu) return;
    const onOutside = (e: MouseEvent) => {
      if (menuWrapRef.current && !menuWrapRef.current.contains(e.target as Node)) {
        setShowMenu(false);
      }
    };
    document.addEventListener('mousedown', onOutside);
    return () => document.removeEventListener('mousedown', onOutside);
  }, [showMenu]);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError(null);
    setListMode(null);
    setPosts([]);
    setPostsViewMode('LIST');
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

  const handleCoverSelected = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    setCoverBusy(true);
    setError(null);
    try {
      const encoded = await compressCoverPhotoToDataUri(file, 1000, 340, 420_000);
      await updateCoverPhoto(encoded.dataUri);
      flashToast('Cover photo updated');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not update cover photo');
    } finally {
      setCoverBusy(false);
    }
  };

  const handleRemoveCover = async () => {
    setShowMenu(false);
    setCoverBusy(true);
    setError(null);
    try {
      await updateCoverPhoto('');
      flashToast('Cover photo removed');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not remove cover photo');
    } finally {
      setCoverBusy(false);
    }
  };

  const handleCopyUsername = () => {
    setShowMenu(false);
    if (!profile) return;
    navigator.clipboard?.writeText(`@${profile.username}`).catch(() => {});
    flashToast(`Copied @${profile.username}`);
  };

  const handleShareProfile = async () => {
    setShowMenu(false);
    if (!profile) return;
    const text = `${profile.displayName} (@${profile.username}) on Connectro`;
    if (navigator.share) {
      try {
        await navigator.share({ title: profile.displayName, text });
        return;
      } catch {}
    }
    navigator.clipboard?.writeText(text).catch(() => {});
    flashToast('Profile info copied');
  };

  const handleBlock = async () => {
    if (!profile) return;
    setShowMenu(false);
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
    flashToast('Report submitted');
  };

  return (
    <div
      className="fixed inset-0 z-50 bg-black/55 backdrop-blur-sm flex items-stretch sm:items-center justify-center sm:p-4 animate-liquid-fade"
      onClick={onClose}
    >
      <input
        ref={coverInputRef}
        type="file"
        accept="image/*"
        className="hidden"
        onChange={handleCoverSelected}
      />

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
          const hasCover = Boolean(profile.coverData && profile.coverData.trim().length > 0);

          return (
            <div className="pb-6">
              {/* Auto-Adjusted Cover Banner */}
              <div className="relative aspect-[1000/340] max-h-44 w-full overflow-hidden sm:rounded-t-3xl bg-gradient-to-br from-[#1E6FFF] via-[#5B4BFF] to-[#00C2A8]">
                {hasCover ? (
                  <img
                    src={resolveMediaSrc(profile.coverData)}
                    alt={`${profile.displayName} cover`}
                    className="w-full h-full object-cover object-center"
                  />
                ) : (
                  <>
                    <div className="absolute -top-10 -right-10 w-44 h-44 rounded-full bg-white/18 blur-2xl pointer-events-none" />
                    <div className="absolute -bottom-12 -left-10 w-48 h-48 rounded-full bg-[#00FFD1]/20 blur-2xl pointer-events-none" />
                  </>
                )}

                {/* Subtle top vignette for readability of floating icons */}
                <div className="absolute inset-x-0 top-0 h-16 bg-gradient-to-b from-black/35 to-transparent pointer-events-none" />

                {/* Floating Privacy Badge */}
                <div className="absolute top-3 left-3 inline-flex items-center gap-1 px-2.5 py-1 rounded-full bg-black/35 backdrop-blur-md text-white text-[11px] font-semibold border border-white/20">
                  {isPrivate ? <Lock size={11} /> : <Globe size={11} />}
                  <span>{isPrivate ? 'Private' : 'Public'}</span>
                </div>

                {/* Top-right Controls: Three-Dot Menu + Close */}
                <div className="absolute top-3 right-3 flex items-center gap-1.5" ref={menuWrapRef}>
                  <button
                    type="button"
                    onClick={() => setShowMenu((v) => !v)}
                    aria-label="Profile options"
                    className="w-9 h-9 rounded-full bg-black/35 hover:bg-black/50 backdrop-blur-md text-white border border-white/20 flex items-center justify-center cursor-pointer transition"
                  >
                    <MoreVertical size={18} />
                  </button>
                  <button
                    type="button"
                    onClick={onClose}
                    aria-label="Close profile"
                    className="w-9 h-9 rounded-full bg-black/35 hover:bg-black/50 backdrop-blur-md text-white border border-white/20 flex items-center justify-center cursor-pointer transition"
                  >
                    <X size={18} />
                  </button>

                  {showMenu && (
                    <div className="absolute top-11 right-10 w-56 rounded-2xl liquid-glass-strong border border-[var(--border-subtle)] shadow-2xl py-1.5 z-40 animate-liquid-pop text-left">
                      <button
                        type="button"
                        onClick={() => {
                          setShowMenu(false);
                          setShowAbout(true);
                        }}
                        className="w-full px-3.5 py-2.5 flex items-center gap-2.5 text-xs font-semibold hover:bg-[var(--bg-surface-variant)]/70 cursor-pointer"
                      >
                        <Info size={15} className="text-[#1E6FFF]" />
                        <span>About this profile</span>
                      </button>
                      <button
                        type="button"
                        onClick={handleCopyUsername}
                        className="w-full px-3.5 py-2.5 flex items-center gap-2.5 text-xs font-semibold hover:bg-[var(--bg-surface-variant)]/70 cursor-pointer"
                      >
                        <Copy size={15} className="text-[var(--text-secondary)]" />
                        <span>Copy @{profile.username}</span>
                      </button>
                      <button
                        type="button"
                        onClick={handleShareProfile}
                        className="w-full px-3.5 py-2.5 flex items-center gap-2.5 text-xs font-semibold hover:bg-[var(--bg-surface-variant)]/70 cursor-pointer"
                      >
                        <Share2 size={15} className="text-[var(--text-secondary)]" />
                        <span>Share profile</span>
                      </button>

                      {isMe ? (
                        <>
                          <div className="my-1 border-t border-[var(--border-subtle)]/70" />
                          <button
                            type="button"
                            onClick={() => {
                              setShowMenu(false);
                              coverInputRef.current?.click();
                            }}
                            className="w-full px-3.5 py-2.5 flex items-center gap-2.5 text-xs font-semibold hover:bg-[var(--bg-surface-variant)]/70 cursor-pointer"
                          >
                            <Camera size={15} className="text-[#1E6FFF]" />
                            <span>{hasCover ? 'Change cover photo' : 'Add cover photo'}</span>
                          </button>
                          {hasCover && (
                            <button
                              type="button"
                              onClick={handleRemoveCover}
                              className="w-full px-3.5 py-2.5 flex items-center gap-2.5 text-xs font-semibold text-red-500 hover:bg-red-500/10 cursor-pointer"
                            >
                              <Trash2 size={15} />
                              <span>Remove cover photo</span>
                            </button>
                          )}
                          {onOpenSaved && (
                            <button
                              type="button"
                              onClick={() => {
                                setShowMenu(false);
                                onClose();
                                onOpenSaved();
                              }}
                              className="w-full px-3.5 py-2.5 flex items-center gap-2.5 text-xs font-semibold hover:bg-[var(--bg-surface-variant)]/70 cursor-pointer"
                            >
                              <Bookmark size={15} className="text-[#1E6FFF]" />
                              <span>Saved posts &amp; messages</span>
                            </button>
                          )}
                        </>
                      ) : (
                        <>
                          <div className="my-1 border-t border-[var(--border-subtle)]/70" />
                          <button
                            type="button"
                            onClick={() => {
                              setShowMenu(false);
                              setShowReport(true);
                            }}
                            className="w-full px-3.5 py-2.5 flex items-center gap-2.5 text-xs font-semibold hover:bg-[var(--bg-surface-variant)]/70 cursor-pointer"
                          >
                            <Flag size={15} className="text-amber-500" />
                            <span>Report user</span>
                          </button>
                          <button
                            type="button"
                            onClick={handleBlock}
                            className="w-full px-3.5 py-2.5 flex items-center gap-2.5 text-xs font-semibold text-red-500 hover:bg-red-500/10 cursor-pointer"
                          >
                            <Ban size={15} />
                            <span>Block user</span>
                          </button>
                        </>
                      )}
                    </div>
                  )}
                </div>

                {/* Cover Photo Upload Button (Own Profile Only) */}
                {isMe && (
                  <button
                    type="button"
                    disabled={coverBusy}
                    onClick={() => coverInputRef.current?.click()}
                    className="absolute bottom-2.5 right-2.5 px-2.5 py-1.5 rounded-full bg-black/45 hover:bg-black/60 backdrop-blur-md text-white text-[11px] font-semibold border border-white/25 flex items-center gap-1.5 cursor-pointer transition disabled:opacity-60"
                    title="Upload cover photo (auto-adjusted to banner size)"
                  >
                    <Camera size={13} />
                    <span>{coverBusy ? 'Adjusting...' : hasCover ? 'Edit Cover' : 'Add Cover'}</span>
                  </button>
                )}
              </div>

              {/* Overlapping Avatar + Identity */}
              <div className="px-4 sm:px-5 flex flex-col items-center text-center">
                <div
                  className={`-mt-11 relative rounded-full p-1 bg-[var(--bg-app)] shadow-lg ${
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
                      size="lg"
                      isOnline={online}
                    />
                  </div>
                </div>

                <h2 className="mt-2 text-lg font-extrabold max-w-full px-2 leading-tight">
                  <NameWithBadge name={profile.displayName} verified={profile.verified} badgeSize={16} />
                </h2>
                <div className="flex items-center justify-center gap-2 mt-0.5 text-xs text-[var(--text-secondary)]">
                  <span>@{profile.username || 'user'}</span>
                  {canViewFull && (
                    <>
                      <span>&bull;</span>
                      <span className={online ? 'text-[#22C55E] font-medium' : ''}>
                        {online
                          ? 'Online'
                          : lastSeenMs > 0
                          ? `Last seen ${formatLastSeenMs(lastSeenMs, nowMs)}`
                          : 'Offline'}
                      </span>
                    </>
                  )}
                </div>

                {canViewFull ? (
                  <>
                    {profile.bio && (
                      <p className="mt-2 text-xs sm:text-[13px] text-[var(--text-primary)]/90 max-w-md leading-relaxed">
                        {profile.bio}
                      </p>
                    )}

                    {/* Compact birthday chip */}
                    <div className="mt-1.5 flex flex-wrap items-center justify-center gap-1.5">
                      <span className="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full bg-[#1E6FFF]/10 text-[#1E6FFF] text-[11px] font-semibold">
                        <Cake size={11} />
                        <span>Born {formatBirthDate(profile)}</span>
                      </span>
                      {hasActiveStory && onOpenStoryGroup && (
                        <button
                          type="button"
                          onClick={() => onOpenStoryGroup(profile.uid)}
                          className="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full bg-gradient-to-r from-[#1E6FFF]/15 to-[#00C2A8]/15 text-[#1E6FFF] text-[11px] font-semibold cursor-pointer hover:opacity-85 transition"
                        >
                          <span>View Story</span>
                        </button>
                      )}
                    </div>
                  </>
                ) : (
                  <div className="mt-3 w-full p-3.5 rounded-2xl bg-[var(--bg-surface-variant)]/55 border border-[var(--border-subtle)] flex items-center gap-3 text-left">
                    <div className="w-10 h-10 rounded-full bg-[#1E6FFF]/12 text-[#1E6FFF] flex items-center justify-center shrink-0">
                      <Lock size={17} />
                    </div>
                    <div className="min-w-0">
                      <div className="text-xs font-bold">This Account is Private</div>
                      <div className="text-[11px] text-[var(--text-secondary)] mt-0.5 leading-snug">
                        Follow to view bio, details, stories &amp; posts, or send a Message Request.
                      </div>
                    </div>
                  </div>
                )}

                {/* Compact Inline Stats Strip: Posts · Followers · Following */}
                <div className="mt-3 w-full flex items-center justify-center divide-x divide-[var(--border-subtle)] py-1.5 rounded-xl bg-[var(--bg-surface-variant)]/35">
                  <div className="flex-1 px-2 py-0.5 flex flex-col items-center">
                    <span className="text-sm font-extrabold leading-tight">
                      {canViewFull ? posts.length : '—'}
                    </span>
                    <span className="text-[10px] font-medium text-[var(--text-secondary)]">Posts</span>
                  </div>
                  <button
                    type="button"
                    disabled={!canViewFull}
                    onClick={() => canViewFull && openList('FOLLOWERS')}
                    className={`flex-1 px-2 py-0.5 flex flex-col items-center transition ${
                      canViewFull ? 'hover:opacity-75 cursor-pointer' : 'cursor-default'
                    }`}
                  >
                    <span className="text-sm font-extrabold leading-tight">{profile.followersCount}</span>
                    <span className="text-[10px] font-medium text-[var(--text-secondary)]">Followers</span>
                  </button>
                  <button
                    type="button"
                    disabled={!canViewFull}
                    onClick={() => canViewFull && openList('FOLLOWING')}
                    className={`flex-1 px-2 py-0.5 flex flex-col items-center transition ${
                      canViewFull ? 'hover:opacity-75 cursor-pointer' : 'cursor-default'
                    }`}
                  >
                    <span className="text-sm font-extrabold leading-tight">{profile.followingCount}</span>
                    <span className="text-[10px] font-medium text-[var(--text-secondary)]">Following</span>
                  </button>
                </div>

                {/* Clean Action Buttons (Call & Video Call removed — available inside Message!) */}
                {isMe ? (
                  onOpenSaved && (
                    <button
                      type="button"
                      onClick={() => {
                        onClose();
                        onOpenSaved();
                      }}
                      className="mt-3 w-full py-2 px-4 rounded-xl bg-[#1E6FFF]/12 hover:bg-[#1E6FFF]/20 text-[#1E6FFF] font-semibold text-xs flex items-center justify-center gap-1.5 transition cursor-pointer"
                    >
                      <Bookmark size={14} />
                      <span>Saved Posts &amp; Messages</span>
                    </button>
                  )
                ) : (
                  <div className="grid grid-cols-2 gap-2 w-full mt-3">
                    <button
                      type="button"
                      disabled={busy}
                      onClick={handleFollowToggle}
                      className={`py-2 px-3 rounded-xl font-semibold text-xs flex items-center justify-center gap-1.5 transition cursor-pointer ${
                        relationship === 'FOLLOWING'
                          ? 'bg-[var(--bg-surface-variant)] text-[var(--text-primary)]'
                          : relationship === 'REQUESTED'
                          ? 'bg-amber-500/15 text-amber-600 dark:text-amber-300'
                          : 'bg-[#1E6FFF] text-white'
                      }`}
                    >
                      {relationship === 'FOLLOWING' ? (
                        <>
                          <UserCheck size={14} />
                          <span>Following</span>
                        </>
                      ) : relationship === 'REQUESTED' ? (
                        <span>Requested</span>
                      ) : (
                        <>
                          <UserPlus size={14} />
                          <span>{isPrivate ? 'Request' : 'Follow'}</span>
                        </>
                      )}
                    </button>

                    <button
                      type="button"
                      disabled={busy}
                      onClick={handleMessage}
                      className="py-2 px-3 rounded-xl bg-[#00C2A8]/15 text-[#00A892] dark:text-[#66E8D6] font-semibold text-xs flex items-center justify-center gap-1.5 hover:bg-[#00C2A8]/25 transition cursor-pointer"
                    >
                      <MessageCircle size={14} />
                      <span>{canViewFull ? 'Message' : 'Msg Request'}</span>
                    </button>
                  </div>
                )}

                {toast && (
                  <div className="mt-2.5 px-3 py-1 rounded-full bg-[#0F172A]/88 text-white text-[11px] font-semibold animate-liquid-pop">
                    {toast}
                  </div>
                )}

                {error && (
                  <div className="w-full mt-3">
                    <ErrorAlert message={error} onDismiss={() => setError(null)} />
                  </div>
                )}

                {listMode && (
                  <div className="w-full mt-3 pt-3 border-t border-[var(--border-subtle)] text-left">
                    <div className="flex items-center justify-between mb-2">
                      <span className="text-[11px] font-bold uppercase tracking-wider text-[var(--text-secondary)]">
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
                      <div className="max-h-44 overflow-y-auto space-y-1.5">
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

                {/* Posts Section: LIST first & default, GRID second */}
                {canViewFull && (
                  <div className="w-full mt-4 pt-3 border-t border-[var(--border-subtle)] text-left">
                    <div className="flex items-center justify-between mb-2.5">
                      <span className="text-xs font-bold uppercase tracking-wider text-[var(--text-secondary)]">
                        Posts ({posts.length})
                      </span>
                      <div className="inline-flex items-center p-0.5 rounded-xl bg-[var(--bg-surface-variant)]/70">
                        <button
                          type="button"
                          onClick={() => setPostsViewMode('LIST')}
                          aria-label="List view"
                          className={`px-2.5 py-1 rounded-lg flex items-center gap-1 text-xs font-semibold cursor-pointer transition ${
                            postsViewMode === 'LIST'
                              ? 'bg-[var(--bg-surface)] text-[#1E6FFF] shadow-sm'
                              : 'text-[var(--text-secondary)]'
                          }`}
                        >
                          <List size={13} />
                          <span>List</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => setPostsViewMode('GRID')}
                          aria-label="Grid view"
                          className={`px-2.5 py-1 rounded-lg flex items-center gap-1 text-xs font-semibold cursor-pointer transition ${
                            postsViewMode === 'GRID'
                              ? 'bg-[var(--bg-surface)] text-[#1E6FFF] shadow-sm'
                              : 'text-[var(--text-secondary)]'
                          }`}
                        >
                          <Grid size={13} />
                          <span>Grid</span>
                        </button>
                      </div>
                    </div>

                    {postsLoading ? (
                      <LoadingSpinner label="Loading posts..." />
                    ) : posts.length === 0 ? (
                      <div className="py-8 rounded-2xl bg-[var(--bg-surface-variant)]/35 text-center text-xs text-[var(--text-secondary)]">
                        {isMe ? 'You have not shared any posts yet.' : 'No posts yet.'}
                      </div>
                    ) : postsViewMode === 'LIST' ? (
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
                    ) : (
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
                    )}
                  </div>
                )}
              </div>

              {/* About Profile Dialog */}
              {showAbout && (
                <div
                  className="fixed inset-0 z-[60] bg-black/50 backdrop-blur-xs flex items-center justify-center p-4 animate-liquid-fade"
                  onClick={() => setShowAbout(false)}
                >
                  <div
                    className="w-full max-w-sm rounded-3xl liquid-glass-strong border border-[var(--border-subtle)] shadow-2xl p-5 space-y-3.5 text-left animate-liquid-pop"
                    onClick={(e) => e.stopPropagation()}
                  >
                    <div className="flex items-center justify-between">
                      <h3 className="font-bold text-base">About this profile</h3>
                      <button
                        type="button"
                        onClick={() => setShowAbout(false)}
                        className="w-8 h-8 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
                        aria-label="Close about"
                      >
                        <X size={16} />
                      </button>
                    </div>
                    <div className="space-y-2.5 text-xs">
                      <div className="flex items-center gap-2.5 p-2.5 rounded-xl bg-[var(--bg-surface-variant)]/45">
                        <Calendar size={16} className="text-[#1E6FFF] shrink-0" />
                        <div>
                          <div className="text-[10px] uppercase tracking-wider text-[var(--text-secondary)] font-semibold">Date joined</div>
                          <div className="font-semibold text-[var(--text-primary)]">{formatJoinedDate(profile)}</div>
                        </div>
                      </div>
                      <div className="flex items-center gap-2.5 p-2.5 rounded-xl bg-[var(--bg-surface-variant)]/45">
                        {isPrivate ? (
                          <Lock size={16} className="text-amber-500 shrink-0" />
                        ) : (
                          <Globe size={16} className="text-[#00C2A8] shrink-0" />
                        )}
                        <div>
                          <div className="text-[10px] uppercase tracking-wider text-[var(--text-secondary)] font-semibold">Account privacy</div>
                          <div className="font-semibold text-[var(--text-primary)]">
                            {isPrivate ? 'Private account' : 'Public account'}
                          </div>
                        </div>
                      </div>
                      {profile.verified && (
                        <div className="flex items-center gap-2.5 p-2.5 rounded-xl bg-[#1D9BF0]/10">
                          <BadgeCheck size={16} className="text-[#1D9BF0] shrink-0" />
                          <div>
                            <div className="text-[10px] uppercase tracking-wider text-[#1D9BF0] font-semibold">Verification</div>
                            <div className="font-semibold text-[var(--text-primary)]">Verified Connectro account</div>
                          </div>
                        </div>
                      )}
                      {canViewFull && (
                        <div className="flex items-center gap-2.5 p-2.5 rounded-xl bg-[var(--bg-surface-variant)]/45">
                          <Cake size={16} className="text-[#1E6FFF] shrink-0" />
                          <div>
                            <div className="text-[10px] uppercase tracking-wider text-[var(--text-secondary)] font-semibold">Birthday</div>
                            <div className="font-semibold text-[var(--text-primary)]">{formatBirthDate(profile)}</div>
                          </div>
                        </div>
                      )}
                      <div className="flex items-center justify-between gap-2 p-2.5 rounded-xl bg-[var(--bg-surface-variant)]/45">
                        <div className="min-w-0">
                          <div className="text-[10px] uppercase tracking-wider text-[var(--text-secondary)] font-semibold">User ID</div>
                          <div className="font-mono text-[11px] truncate">{profile.uid}</div>
                        </div>
                        <button
                          type="button"
                          onClick={() => {
                            navigator.clipboard?.writeText(profile.uid).catch(() => {});
                            flashToast('UID copied');
                          }}
                          className="px-2.5 py-1 rounded-lg bg-[#1E6FFF]/14 text-[#1E6FFF] text-[11px] font-semibold cursor-pointer shrink-0"
                        >
                          Copy
                        </button>
                      </div>
                    </div>
                  </div>
                </div>
              )}

              {/* Report User Dialog */}
              {showReport && (
                <div
                  className="fixed inset-0 z-[60] bg-black/50 backdrop-blur-xs flex items-center justify-center p-4 animate-liquid-fade"
                  onClick={() => setShowReport(false)}
                >
                  <form
                    onSubmit={handleReportSubmit}
                    onClick={(e) => e.stopPropagation()}
                    className="w-full max-w-sm rounded-3xl liquid-glass-strong border border-[var(--border-subtle)] shadow-2xl p-5 space-y-3 text-left animate-liquid-pop"
                  >
                    <div className="flex items-center justify-between">
                      <h3 className="font-bold text-base">Report @{profile.username}</h3>
                      <button
                        type="button"
                        onClick={() => setShowReport(false)}
                        className="w-8 h-8 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
                        aria-label="Close report"
                      >
                        <X size={16} />
                      </button>
                    </div>
                    <input
                      type="text"
                      value={reportReason}
                      onChange={(e) => setReportReason(e.target.value)}
                      className="w-full px-3 py-2 rounded-xl bg-[var(--bg-surface)] border border-[var(--border-subtle)] text-xs"
                      placeholder="Reason"
                      required
                    />
                    <textarea
                      rows={3}
                      value={reportDetails}
                      onChange={(e) => setReportDetails(e.target.value)}
                      className="w-full px-3 py-2 rounded-xl bg-[var(--bg-surface)] border border-[var(--border-subtle)] text-xs"
                      placeholder="Details (optional)"
                    />
                    <div className="flex gap-2 justify-end">
                      <button
                        type="button"
                        onClick={() => setShowReport(false)}
                        className="px-3.5 py-2 rounded-xl text-xs font-semibold cursor-pointer"
                      >
                        Cancel
                      </button>
                      <button
                        type="submit"
                        className="px-4 py-2 rounded-xl bg-red-500 text-white text-xs font-semibold cursor-pointer"
                      >
                        Submit Report
                      </button>
                    </div>
                  </form>
                </div>
              )}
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
