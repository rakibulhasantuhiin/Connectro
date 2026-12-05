import React, { useEffect, useState } from 'react';
import {
  Ban,
  Cake,
  Flag,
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
import {
  type UserProfile,
  formatBirthDate,
  formatLastSeenMs,
  isActuallyOnline,
  resolveLastSeenMs
} from '../types/models';
import { AvatarView, ErrorAlert, LoadingSpinner, NameWithBadge } from './CommonUi';

export const UserProfileModal: React.FC<{
  targetUid: string;
  currentUser: UserProfile;
  onClose: () => void;
  onOpenChat: (chatId: string) => void;
  onStartCall: (targetUser: UserProfile, isVideo?: boolean) => void;
}> = ({ targetUid, currentUser, onClose, onOpenChat, onStartCall }) => {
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

  const isMe = targetUid === currentUser.uid;

  useEffect(() => {
    const id = window.setInterval(() => setNowMs(Date.now()), 30_000);
    return () => clearInterval(id);
  }, []);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError(null);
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
    <div className="fixed inset-0 z-50 bg-black/45 backdrop-blur-sm flex items-center justify-center p-4 animate-liquid-fade">
      <div className="w-full max-w-md max-h-[90vh] overflow-y-auto liquid-glass-strong rounded-3xl shadow-2xl p-6 relative animate-liquid-pop">
        <button
          type="button"
          onClick={onClose}
          className="absolute top-4 right-4 w-9 h-9 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
          aria-label="Close profile"
        >
          <X size={18} />
        </button>

        {loading ? (
          <LoadingSpinner label="Loading profile..." />
        ) : !profile ? (
          <ErrorAlert message={error || 'Profile not found.'} />
        ) : (() => {
          const canViewFull =
            profile.accountPrivacy !== 'PRIVATE' || isMe || relationship === 'FOLLOWING';
          return (
            <div className="flex flex-col items-center text-center pt-2">
              <AvatarView
                avatarData={profile.avatarData}
                displayName={profile.displayName}
                size="xl"
                isOnline={canViewFull && isActuallyOnline(profile, nowMs)}
              />

              <h2 className="mt-3 text-xl font-bold text-center max-w-full px-2">
                <NameWithBadge name={profile.displayName} verified={profile.verified} badgeSize={18} />
              </h2>
              <div className="text-sm text-[var(--text-secondary)]">@{profile.username || 'user'}</div>
              {canViewFull && (() => {
                const online = isActuallyOnline(profile, nowMs);
                const lastSeenMs = resolveLastSeenMs(profile);
                return (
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
                );
              })()}

              {canViewFull ? (
                <>
                  {profile.bio && (
                    <p className="mt-3 text-sm text-[var(--text-primary)]/90 bg-[var(--bg-surface-variant)]/50 px-4 py-2.5 rounded-2xl w-full">
                      {profile.bio}
                    </p>
                  )}

                  <div className="mt-3 inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-[#1E6FFF]/10 text-[#1E6FFF] text-xs font-semibold">
                    <Cake size={14} />
                    <span>Born {formatBirthDate(profile)}</span>
                  </div>
                </>
              ) : (
                <div className="mt-4 w-full p-3.5 rounded-2xl bg-[var(--bg-surface-variant)]/55 border border-[var(--border-subtle)] flex items-center gap-3 text-left">
                  <div className="w-9 h-9 rounded-full bg-[#1E6FFF]/12 text-[#1E6FFF] flex items-center justify-center shrink-0">
                    <Lock size={16} />
                  </div>
                  <div className="min-w-0">
                    <div className="text-xs font-bold">This Account is Private</div>
                    <div className="text-[11px] text-[var(--text-secondary)]">
                      Follow to see bio, details, stories &amp; calls, or send a Message Request.
                    </div>
                  </div>
                </div>
              )}

              {profile.accountPrivacy === 'PRIVATE' && (
                <div className="mt-2 inline-flex items-center gap-1 text-xs text-[var(--text-secondary)]">
                  <Lock size={12} />
                  <span>Private Account</span>
                </div>
              )}

              <div className="grid grid-cols-2 gap-3 w-full mt-5">
                <button
                  type="button"
                  disabled={!canViewFull}
                  onClick={() => canViewFull && openList('FOLLOWERS')}
                  className={`p-3 rounded-2xl bg-[var(--bg-surface-variant)]/60 transition ${
                    canViewFull ? 'hover:bg-[var(--bg-surface-variant)] cursor-pointer' : 'opacity-80 cursor-default'
                  }`}
                >
                  <div className="text-lg font-bold">{profile.followersCount}</div>
                  <div className="text-xs text-[var(--text-secondary)]">Followers</div>
                </button>
                <button
                  type="button"
                  disabled={!canViewFull}
                  onClick={() => canViewFull && openList('FOLLOWING')}
                  className={`p-3 rounded-2xl bg-[var(--bg-surface-variant)]/60 transition ${
                    canViewFull ? 'hover:bg-[var(--bg-surface-variant)] cursor-pointer' : 'opacity-80 cursor-default'
                  }`}
                >
                  <div className="text-lg font-bold">{profile.followingCount}</div>
                  <div className="text-xs text-[var(--text-secondary)]">Following</div>
                </button>
              </div>

              {!isMe && (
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
                          <span>{profile.accountPrivacy === 'PRIVATE' ? 'Request' : 'Follow'}</span>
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

                  <div className="flex gap-3 mt-4 text-xs">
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
              <form onSubmit={handleReportSubmit} className="w-full mt-4 p-3 rounded-2xl bg-[var(--bg-surface-variant)]/50 text-left space-y-2">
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
                <button type="submit" className="w-full py-2 rounded-xl bg-red-500 text-white text-xs font-semibold cursor-pointer">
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
                    className="text-xs text-[#1E6FFF] cursor-pointer"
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
                      <div key={u.uid} className="flex items-center gap-2.5 p-2 rounded-xl bg-[var(--bg-surface-variant)]/40">
                        <AvatarView avatarData={u.avatarData} displayName={u.displayName} size="sm" isOnline={isActuallyOnline(u)} />
                        <div className="min-w-0 flex-1">
                          <NameWithBadge
                            name={u.displayName}
                            verified={u.verified}
                            className="text-xs font-semibold block"
                            badgeSize={12}
                          />
                          <div className="text-[11px] text-[var(--text-secondary)] truncate">@{u.username}</div>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            )}
            </div>
          );
        })()}
      </div>
    </div>
  );
};
