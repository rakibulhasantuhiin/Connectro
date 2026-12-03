import React, { useEffect, useState } from 'react';
import { signOut } from 'firebase/auth';
import {
  BadgeCheck,
  Bell,
  Cake,
  Check,
  Edit3,
  Lock,
  LogOut,
  MessageCircle,
  Moon,
  Search,
  Shield,
  Sun,
  Trash2,
  UserCheck,
  UserPlus,
  Users,
  X,
  Zap
} from 'lucide-react';
import { auth } from '../services/firebase';
import {
  deleteMyAccount,
  getOrCreateDirectChat,
  loadAdminDashboard,
  loadAdminLogs,
  loadAdminUsers,
  loadUserReports,
  loadVerificationRequests,
  markNotificationRead,
  observeBlockedUsers,
  observeIncomingFollowRequests,
  observeMyVerificationRequest,
  observeNotifications,
  publishAppRelease,
  resolveReport,
  respondToFollowRequest,
  reviewVerificationRequest,
  searchDiscoverableUsers,
  setUserBanned,
  setUserVerified,
  submitVerificationRequest,
  unblockUser
} from '../services/connectroService';
import {
  type AdminDashboardMetrics,
  type AdminLog,
  type AdminUserRow,
  type AppNotification,
  type BlockRecord,
  type FollowRequest,
  type ThemeMode,
  type UserProfile,
  type UserReport,
  type VerificationRequest,
  formatBirthDate,
  formatTimestamp,
  isActuallyOnline
} from '../types/models';
import { ProfileSetupForm } from './AuthScreens';
import { AvatarView, ErrorAlert, LoadingSpinner, NameWithBadge } from './CommonUi';

export const PeoplePane: React.FC<{
  currentUser: UserProfile;
  onOpenUserProfile: (uid: string) => void;
  onOpenChat: (chatId: string) => void;
}> = ({ currentUser, onOpenUserProfile, onOpenChat }) => {
  const [tab, setTab] = useState<'DISCOVER' | 'REQUESTS' | 'NOTIFICATIONS'>('DISCOVER');
  const [queryText, setQueryText] = useState('');
  const [users, setUsers] = useState<UserProfile[]>([]);
  const [loading, setLoading] = useState(true);
  const [requests, setRequests] = useState<FollowRequest[]>([]);
  const [notifications, setNotifications] = useState<AppNotification[]>([]);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const u1 = observeIncomingFollowRequests(currentUser.uid, setRequests);
    const u2 = observeNotifications(currentUser.uid, setNotifications);
    return () => {
      u1();
      u2();
    };
  }, [currentUser.uid]);

  useEffect(() => {
    let active = true;
    const t = setTimeout(async () => {
      setLoading(true);
      try {
        const res = await searchDiscoverableUsers(queryText, currentUser.uid);
        if (active) setUsers(res);
      } catch (e) {
        if (active) setError(e instanceof Error ? e.message : 'Search failed');
      } finally {
        if (active) setLoading(false);
      }
    }, 250);
    return () => {
      active = false;
      clearTimeout(t);
    };
  }, [queryText, currentUser.uid]);

  const unreadNotifs = notifications.filter((n) => !n.read).length;

  return (
    <div className="flex flex-col h-full liquid-backdrop">
      <div className="px-4 sm:px-6 pt-5 pb-3 liquid-glass-strong border-b border-[var(--border-subtle)] space-y-3">
        <h1 className="text-2xl font-bold">People &amp; Activity</h1>
        <div className="flex gap-2">
          <button
            type="button"
            onClick={() => setTab('DISCOVER')}
            className={`px-3.5 py-1.5 rounded-full text-xs font-semibold cursor-pointer ${
              tab === 'DISCOVER'
                ? 'bg-[#1E6FFF] text-white'
                : 'bg-[var(--bg-surface-variant)] text-[var(--text-secondary)]'
            }`}
          >
            Discover
          </button>
          <button
            type="button"
            onClick={() => setTab('REQUESTS')}
            className={`px-3.5 py-1.5 rounded-full text-xs font-semibold cursor-pointer ${
              tab === 'REQUESTS'
                ? 'bg-[#1E6FFF] text-white'
                : 'bg-[var(--bg-surface-variant)] text-[var(--text-secondary)]'
            }`}
          >
            Requests {requests.length > 0 ? `(${requests.length})` : ''}
          </button>
          <button
            type="button"
            onClick={() => setTab('NOTIFICATIONS')}
            className={`px-3.5 py-1.5 rounded-full text-xs font-semibold cursor-pointer ${
              tab === 'NOTIFICATIONS'
                ? 'bg-[#1E6FFF] text-white'
                : 'bg-[var(--bg-surface-variant)] text-[var(--text-secondary)]'
            }`}
          >
            Alerts {unreadNotifs > 0 ? `(${unreadNotifs})` : ''}
          </button>
        </div>

        {tab === 'DISCOVER' && (
          <div className="relative">
            <Search size={16} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-[var(--text-secondary)]" />
            <input
              type="text"
              value={queryText}
              onChange={(e) => setQueryText(e.target.value)}
              placeholder="Search name, @username, or UID..."
              className="w-full pl-10 pr-4 py-2.5 rounded-2xl bg-[var(--bg-surface-variant)]/60 border border-[var(--border-subtle)] text-sm focus:outline-none focus:ring-2 focus:ring-[#1E6FFF]"
            />
          </div>
        )}
      </div>

      <div className="flex-1 overflow-y-auto p-4 sm:p-6 space-y-2.5">
        {error && <ErrorAlert message={error} onDismiss={() => setError(null)} />}

        {tab === 'DISCOVER' && (
          loading ? (
            <LoadingSpinner label="Finding people..." />
          ) : users.length === 0 ? (
            <div className="text-center py-12 text-sm text-[var(--text-secondary)]">
              No matching Connectro accounts found.
            </div>
          ) : (
            <div className="grid grid-cols-1 lg:grid-cols-2 gap-3">
              {users.map((u) => (
                <div
                  key={u.uid}
                  className="p-3.5 rounded-2xl liquid-glass flex items-center gap-3 hover:border-[#1E6FFF]/50 transition"
                >
                  <AvatarView
                    avatarData={u.avatarData}
                    displayName={u.displayName}
                    size="md"
                    isOnline={u.accountPrivacy !== 'PRIVATE' && isActuallyOnline(u)}
                    onClick={() => onOpenUserProfile(u.uid)}
                  />
                  <button
                    type="button"
                    onClick={() => onOpenUserProfile(u.uid)}
                    className="flex-1 min-w-0 text-left cursor-pointer"
                  >
                    <NameWithBadge
                      name={u.displayName}
                      verified={u.verified}
                      className="font-bold text-sm block"
                      badgeSize={14}
                    />
                    <div className="text-xs text-[var(--text-secondary)] truncate flex items-center gap-1">
                      <span>@{u.username} &bull; {u.followersCount} followers</span>
                      {u.accountPrivacy === 'PRIVATE' && <Lock size={11} className="shrink-0" />}
                    </div>
                  </button>
                  <button
                    type="button"
                    onClick={async () => {
                      try {
                        const chatId = await getOrCreateDirectChat(u.uid);
                        onOpenChat(chatId);
                      } catch (e) {
                        setError(e instanceof Error ? e.message : 'Cannot start chat');
                      }
                    }}
                    className="w-10 h-10 rounded-full liquid-glass-icon text-[#1E6FFF] flex items-center justify-center cursor-pointer"
                    title={u.accountPrivacy === 'PRIVATE' ? 'Message Request' : 'Message'}
                  >
                    <MessageCircle size={18} />
                  </button>
                </div>
              ))}
            </div>
          )
        )}

        {tab === 'REQUESTS' && (
          requests.length === 0 ? (
            <div className="text-center py-12 text-sm text-[var(--text-secondary)]">
              No pending follow requests.
            </div>
          ) : (
            requests.map((req) => (
              <div
                key={req.id}
                className="p-4 rounded-2xl liquid-glass flex items-center gap-3"
              >
                <AvatarView avatarData={req.fromAvatar} displayName={req.fromName} size="md" />
                <div className="flex-1 min-w-0">
                  <NameWithBadge name={req.fromName} className="font-bold text-sm block" badgeSize={14} />
                  <div className="text-xs text-[var(--text-secondary)]">@{req.fromUsername}</div>
                </div>
                <div className="flex gap-2">
                  <button
                    type="button"
                    onClick={() => respondToFollowRequest(req, true, currentUser)}
                    className="px-3.5 py-2 rounded-xl bg-[#1E6FFF] text-white text-xs font-semibold cursor-pointer"
                  >
                    Accept
                  </button>
                  <button
                    type="button"
                    onClick={() => respondToFollowRequest(req, false, currentUser)}
                    className="px-3.5 py-2 rounded-xl bg-[var(--bg-surface-variant)] text-xs font-semibold cursor-pointer"
                  >
                    Decline
                  </button>
                </div>
              </div>
            ))
          )
        )}

        {tab === 'NOTIFICATIONS' && (
          notifications.length === 0 ? (
            <div className="text-center py-12 text-sm text-[var(--text-secondary)]">
              No notifications yet.
            </div>
          ) : (
            notifications.map((n) => (
              <button
                key={n.id}
                type="button"
                onClick={() => {
                  if (!n.read) markNotificationRead(n.id);
                  if (n.actorUid) onOpenUserProfile(n.actorUid);
                }}
                className={`w-full p-3.5 rounded-2xl text-left flex items-center gap-3 cursor-pointer liquid-glass transition ${
                  n.read ? '' : 'ring-1 ring-[#1E6FFF]/45'
                }`}
              >
                <AvatarView avatarData={n.actorAvatar} displayName={n.actorName} size="sm" />
                <div className="flex-1 min-w-0">
                  <div className="text-sm font-semibold">{n.title}</div>
                  <div className="text-xs text-[var(--text-secondary)] truncate">{n.body}</div>
                </div>
                <span className="text-[11px] text-[var(--text-secondary)]">{formatTimestamp(n.createdAt)}</span>
              </button>
            ))
          )
        )}
      </div>
    </div>
  );
};

export const SettingsAndProfilePane: React.FC<{
  currentUser: UserProfile;
  isAdmin: boolean;
  themeMode: ThemeMode;
  onChangeTheme: (m: ThemeMode) => void;
  lowDataMode: boolean;
  onToggleLowData: (v: boolean) => void;
  onOpenAdmin: () => void;
}> = ({
  currentUser,
  isAdmin,
  themeMode,
  onChangeTheme,
  lowDataMode,
  onToggleLowData,
  onOpenAdmin
}) => {
  const [editingProfile, setEditingProfile] = useState(false);
  const [blockedUsers, setBlockedUsers] = useState<BlockRecord[]>([]);
  const [myVerification, setMyVerification] = useState<VerificationRequest | null>(null);
  const [showVerifyForm, setShowVerifyForm] = useState(false);
  const [verCategory, setVerCategory] = useState('Creator');
  const [verReason, setVerReason] = useState('');
  const [verLink, setVerLink] = useState('');
  const [verBusy, setVerBusy] = useState(false);
  const [notifPerm, setNotifPerm] = useState<string>(() =>
    typeof Notification !== 'undefined' ? Notification.permission : 'unsupported'
  );
  const [error, setError] = useState<string | null>(null);
  const [confirmDelete, setConfirmDelete] = useState(false);

  useEffect(() => {
    const u1 = observeBlockedUsers(currentUser.uid, setBlockedUsers);
    const u2 = observeMyVerificationRequest(currentUser.uid, setMyVerification);
    return () => {
      u1();
      u2();
    };
  }, [currentUser.uid]);

  const requestBrowserNotifications = async () => {
    if (typeof Notification === 'undefined') return;
    const perm = await Notification.requestPermission();
    setNotifPerm(perm);
  };

  return (
    <div className="h-full overflow-y-auto liquid-backdrop p-4 sm:p-6">
      <div className="max-w-2xl mx-auto space-y-5 pb-20 md:pb-8">
        {/* Profile Card */}
        <div className="p-6 rounded-3xl liquid-glass-strong flex flex-col sm:flex-row items-center gap-5">
          <AvatarView
            avatarData={currentUser.avatarData}
            displayName={currentUser.displayName}
            size="xl"
            isOnline
          />
          <div className="flex-1 text-center sm:text-left min-w-0">
            <div className="flex items-center justify-center sm:justify-start">
              <NameWithBadge
                name={currentUser.displayName}
                verified={currentUser.verified}
                className="text-xl font-bold block"
                badgeSize={18}
              />
            </div>
            <div className="text-sm text-[var(--text-secondary)]">@{currentUser.username}</div>
            {currentUser.bio && <p className="text-sm mt-2">{currentUser.bio}</p>}
            <div className="mt-2.5 flex flex-wrap items-center justify-center sm:justify-start gap-2">
              <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-[#1E6FFF]/10 text-[#1E6FFF] text-xs font-semibold">
                <Cake size={13} />
                <span>Born {formatBirthDate(currentUser)}</span>
              </span>
              <span className="inline-flex items-center gap-1 px-3 py-1 rounded-full bg-[var(--bg-surface-variant)] text-xs font-medium">
                {currentUser.followersCount} followers &bull; {currentUser.followingCount} following
              </span>
            </div>
          </div>
          <button
            type="button"
            onClick={() => setEditingProfile(true)}
            className="px-4 py-2.5 rounded-xl bg-[#1E6FFF] text-white text-xs font-semibold flex items-center gap-1.5 shrink-0 cursor-pointer"
          >
            <Edit3 size={14} />
            <span>Edit Profile</span>
          </button>
        </div>

        {isAdmin && (
          <button
            type="button"
            onClick={onOpenAdmin}
            className="w-full p-4 rounded-2xl bg-gradient-to-r from-[#1E6FFF] to-[#6C4DFF] text-white flex items-center justify-between shadow-lg cursor-pointer"
          >
            <div className="flex items-center gap-3">
              <Shield size={22} />
              <div className="text-left">
                <div className="font-bold text-sm">Admin Control Center</div>
                <div className="text-xs text-white/80">Metrics, verifications, moderation &amp; live updates</div>
              </div>
            </div>
            <span className="text-xs font-bold px-3 py-1 rounded-full bg-white/20">Open</span>
          </button>
        )}

        {/* Preferences */}
        <div className="p-5 rounded-3xl liquid-glass space-y-4">
          <h3 className="font-bold text-sm uppercase tracking-wider text-[var(--text-secondary)]">
            App &amp; Browser Preferences
          </h3>

          <div>
            <div className="text-sm font-semibold mb-2">Theme Mode</div>
            <div className="grid grid-cols-3 gap-2">
              {(['SYSTEM', 'LIGHT', 'DARK'] as ThemeMode[]).map((m) => (
                <button
                  key={m}
                  type="button"
                  onClick={() => onChangeTheme(m)}
                  className={`py-2.5 rounded-xl text-xs font-semibold flex items-center justify-center gap-1.5 border cursor-pointer transition ${
                    themeMode === m
                      ? 'border-[#1E6FFF] bg-[#1E6FFF]/14 text-[#1E6FFF]'
                      : 'border-[var(--border-subtle)] bg-white/30 dark:bg-white/5'
                  }`}
                >
                  {m === 'DARK' ? <Moon size={14} /> : <Sun size={14} />}
                  <span>{m}</span>
                </button>
              ))}
            </div>
          </div>

          <div className="flex items-center justify-between pt-2 border-t border-[var(--border-subtle)]">
            <div className="flex items-center gap-2.5">
              <div className="w-9 h-9 rounded-full liquid-glass-icon flex items-center justify-center text-[#00C2A8]">
                <Zap size={17} />
              </div>
              <div>
                <div className="text-sm font-semibold">Ultra-Lite Data Saver</div>
                <div className="text-xs text-[var(--text-secondary)]">
                  Lower media size on weak mobile data
                </div>
              </div>
            </div>
            <input
              type="checkbox"
              checked={lowDataMode}
              onChange={(e) => onToggleLowData(e.target.checked)}
              className="w-5 h-5 accent-[#1E6FFF] cursor-pointer"
            />
          </div>

          <div className="flex items-center justify-between pt-2 border-t border-[var(--border-subtle)]">
            <div className="flex items-center gap-2.5">
              <div className="w-9 h-9 rounded-full liquid-glass-icon flex items-center justify-center text-[#1E6FFF]">
                <Bell size={17} />
              </div>
              <div>
                <div className="text-sm font-semibold">Browser Message &amp; Call Alerts</div>
                <div className="text-xs text-[var(--text-secondary)]">
                  Status: {notifPerm === 'granted' ? 'Enabled' : notifPerm === 'denied' ? 'Blocked in browser' : 'Not enabled'}
                </div>
              </div>
            </div>
            {notifPerm !== 'granted' && notifPerm !== 'unsupported' && (
              <button
                type="button"
                onClick={requestBrowserNotifications}
                className="px-3 py-1.5 rounded-xl bg-[#1E6FFF] text-white text-xs font-semibold cursor-pointer"
              >
                Enable
              </button>
            )}
          </div>
        </div>

        {/* Verification Badge */}
        <div className="p-5 rounded-3xl liquid-glass space-y-3">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <BadgeCheck size={18} className="text-[#1D9BF0]" />
              <span className="font-bold text-sm">Verified Blue Tick</span>
            </div>
            {currentUser.verified ? (
              <span className="text-xs font-bold text-[#1D9BF0]">Verified</span>
            ) : myVerification ? (
              <span className="text-xs font-semibold px-2.5 py-1 rounded-full bg-amber-500/15 text-amber-600 dark:text-amber-300">
                {myVerification.status}
              </span>
            ) : (
              <button
                type="button"
                onClick={() => setShowVerifyForm(!showVerifyForm)}
                className="text-xs font-semibold text-[#1E6FFF] cursor-pointer"
              >
                Apply Now
              </button>
            )}
          </div>

          {showVerifyForm && !currentUser.verified && (
            <form
              onSubmit={async (e) => {
                e.preventDefault();
                setVerBusy(true);
                setError(null);
                try {
                  await submitVerificationRequest({
                    user: currentUser,
                    category: verCategory,
                    reason: verReason,
                    referenceLink: verLink
                  });
                  setShowVerifyForm(false);
                } catch (err) {
                  setError(err instanceof Error ? err.message : 'Request failed');
                } finally {
                  setVerBusy(false);
                }
              }}
              className="space-y-2.5 pt-2"
            >
              <input
                type="text"
                value={verCategory}
                onChange={(e) => setVerCategory(e.target.value)}
                placeholder="Category (e.g. Creator, Developer)"
                className="w-full px-3 py-2 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm"
              />
              <textarea
                rows={2}
                value={verReason}
                onChange={(e) => setVerReason(e.target.value)}
                placeholder="Why should this account be verified?"
                required
                className="w-full px-3 py-2 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm"
              />
              <input
                type="url"
                value={verLink}
                onChange={(e) => setVerLink(e.target.value)}
                placeholder="Reference link (optional)"
                className="w-full px-3 py-2 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm"
              />
              <button
                type="submit"
                disabled={verBusy}
                className="w-full py-2.5 rounded-xl bg-[#1E6FFF] text-white text-xs font-semibold cursor-pointer"
              >
                {verBusy ? 'Submitting...' : 'Submit Verification Request'}
              </button>
            </form>
          )}
        </div>

        {/* Blocked Users */}
        <div className="p-5 rounded-3xl liquid-glass space-y-3">
          <div className="flex items-center gap-2 font-bold text-sm">
            <Lock size={16} />
            <span>Blocked Users ({blockedUsers.length})</span>
          </div>
          {blockedUsers.length === 0 ? (
            <p className="text-xs text-[var(--text-secondary)]">You have not blocked anyone.</p>
          ) : (
            <div className="space-y-2">
              {blockedUsers.map((b) => (
                <div key={b.id} className="flex items-center justify-between p-2.5 rounded-xl bg-[var(--bg-surface-variant)]/40">
                  <div>
                    <div className="text-sm font-semibold">{b.blockedName}</div>
                    <div className="text-xs text-[var(--text-secondary)]">@{b.blockedUsername}</div>
                  </div>
                  <button
                    type="button"
                    onClick={() => unblockUser(b.blockedUid)}
                    className="px-3 py-1.5 rounded-xl liquid-glass-icon text-xs font-semibold cursor-pointer"
                  >
                    Unblock
                  </button>
                </div>
              ))}
            </div>
          )}
        </div>

        {error && <ErrorAlert message={error} onDismiss={() => setError(null)} />}

        {/* Sign Out & Account Actions */}
        <div className="flex flex-col sm:flex-row gap-3">
          <button
            type="button"
            onClick={() => signOut(auth)}
            className="flex-1 py-3 rounded-2xl liquid-glass font-semibold text-sm flex items-center justify-center gap-2 cursor-pointer"
          >
            <LogOut size={16} />
            <span>Sign Out</span>
          </button>
          <button
            type="button"
            onClick={() => setConfirmDelete(true)}
            className="flex-1 py-3 rounded-2xl border border-red-500/30 bg-red-500/10 text-red-500 font-semibold text-sm flex items-center justify-center gap-2 hover:bg-red-500/20 cursor-pointer"
          >
            <Trash2 size={16} />
            <span>Delete Account</span>
          </button>
        </div>
      </div>

      {editingProfile && (
        <div className="fixed inset-0 z-50 bg-black/45 backdrop-blur-sm flex items-center justify-center p-4 animate-liquid-fade">
          <div className="w-full max-w-lg max-h-[90vh] overflow-y-auto liquid-glass-strong rounded-3xl p-6 animate-liquid-pop">
            <div className="flex items-center justify-between mb-4">
              <h3 className="text-lg font-bold">Edit Profile</h3>
              <button
                type="button"
                onClick={() => setEditingProfile(false)}
                className="w-9 h-9 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
                aria-label="Close"
              >
                <X size={18} />
              </button>
            </div>
            <ProfileSetupForm
              user={currentUser}
              isEditing
              onSaved={() => setEditingProfile(false)}
              onCancel={() => setEditingProfile(false)}
            />
          </div>
        </div>
      )}

      {confirmDelete && (
        <div className="fixed inset-0 z-50 bg-black/45 backdrop-blur-sm flex items-center justify-center p-4 animate-liquid-fade">
          <div className="w-full max-w-sm liquid-glass-strong rounded-3xl p-6 border border-red-500/30 space-y-4 animate-liquid-pop">
            <h3 className="font-bold text-lg">Delete Connectro Account?</h3>
            <p className="text-xs text-[var(--text-secondary)]">
              This permanently removes your profile, username reservation, and Google Auth record.
            </p>
            <div className="flex gap-2 justify-end">
              <button type="button" onClick={() => setConfirmDelete(false)} className="px-4 py-2 text-sm cursor-pointer">
                Cancel
              </button>
              <button
                type="button"
                onClick={async () => {
                  try {
                    await deleteMyAccount(currentUser.username);
                  } catch (err) {
                    setError(err instanceof Error ? err.message : 'Re-sign in recently required to delete account.');
                    setConfirmDelete(false);
                  }
                }}
                className="px-4 py-2 rounded-xl bg-red-500 text-white text-sm font-semibold cursor-pointer"
              >
                Delete Forever
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

export const AdminPane: React.FC<{ onBack: () => void }> = ({ onBack }) => {
  const [tab, setTab] = useState<'METRICS' | 'USERS' | 'VERIFICATIONS' | 'REPORTS' | 'RELEASE' | 'LOGS'>('METRICS');
  const [metrics, setMetrics] = useState<AdminDashboardMetrics | null>(null);
  const [users, setUsers] = useState<AdminUserRow[]>([]);
  const [verifs, setVerifs] = useState<VerificationRequest[]>([]);
  const [reports, setReports] = useState<UserReport[]>([]);
  const [logs, setLogs] = useState<AdminLog[]>([]);
  const [search, setSearch] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [relCode, setRelCode] = useState('2');
  const [relName, setRelName] = useState('1.1.0');
  const [relTitle, setRelTitle] = useState('Connectro Update');
  const [relNotes, setRelNotes] = useState('');
  const [relUrl, setRelUrl] = useState('https://');
  const [relSuccess, setRelSuccess] = useState<string | null>(null);

  const refresh = async () => {
    setLoading(true);
    setError(null);
    try {
      const [m, u, v, r, l] = await Promise.all([
        loadAdminDashboard(),
        loadAdminUsers(search),
        loadVerificationRequests(),
        loadUserReports(),
        loadAdminLogs()
      ]);
      setMetrics(m);
      setUsers(u);
      setVerifs(v);
      setReports(r);
      setLogs(l);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to load admin data');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    refresh();
  }, []);

  return (
    <div className="h-full flex flex-col liquid-backdrop animate-liquid-fade">
      <div className="px-4 sm:px-6 py-4 liquid-glass-strong border-b border-[var(--border-subtle)] space-y-3">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <Shield className="text-[#1E6FFF]" size={22} />
            <h2 className="text-lg font-bold">Admin Control Panel</h2>
          </div>
          <button
            type="button"
            onClick={onBack}
            className="px-3.5 py-1.5 rounded-xl border border-[var(--border-subtle)] text-xs font-semibold cursor-pointer"
          >
            Exit Admin
          </button>
        </div>

        <div className="flex gap-1.5 overflow-x-auto pb-1">
          {(['METRICS', 'USERS', 'VERIFICATIONS', 'REPORTS', 'RELEASE', 'LOGS'] as const).map((t) => (
            <button
              key={t}
              type="button"
              onClick={() => setTab(t)}
              className={`px-3 py-1.5 rounded-full text-xs font-semibold shrink-0 cursor-pointer ${
                tab === t ? 'bg-[#1E6FFF] text-white' : 'bg-[var(--bg-surface-variant)] text-[var(--text-secondary)]'
              }`}
            >
              {t}
            </button>
          ))}
        </div>
      </div>

      <div className="flex-1 overflow-y-auto p-4 sm:p-6">
        {error && <ErrorAlert message={error} onDismiss={() => setError(null)} />}
        {loading ? (
          <LoadingSpinner label="Loading admin console..." />
        ) : (
          <div className="max-w-4xl mx-auto space-y-4">
            {tab === 'METRICS' && metrics && (
              <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
                {[
                  ['Total Users', metrics.totalRegisteredUsers],
                  ['Online Now', metrics.currentlyOnlineUsers],
                  ['Monthly Active', metrics.monthlyActiveUsers],
                  ['Daily New', metrics.dailyNewRegistrations],
                  ['Total Messages', metrics.totalMessages],
                  ['Pending Ticks', metrics.pendingVerifications],
                  ['Open Reports', metrics.openReports],
                  ['Banned Users', metrics.bannedAccounts]
                ].map(([label, val]) => (
                  <div key={String(label)} className="p-4 rounded-2xl liquid-glass">
                    <div className="text-2xl font-extrabold text-[#1E6FFF]">{val}</div>
                    <div className="text-xs text-[var(--text-secondary)] mt-1">{label}</div>
                  </div>
                ))}
              </div>
            )}

            {tab === 'USERS' && (
              <div className="space-y-3">
                <div className="flex gap-2">
                  <input
                    type="text"
                    value={search}
                    onChange={(e) => setSearch(e.target.value)}
                    placeholder="Filter users..."
                    className="flex-1 px-3.5 py-2 rounded-xl bg-[var(--bg-surface-variant)]/60 border border-[var(--border-subtle)] text-sm"
                  />
                  <button
                    type="button"
                    onClick={refresh}
                    className="px-4 py-2 rounded-xl bg-[#1E6FFF] text-white text-xs font-semibold cursor-pointer"
                  >
                    Search
                  </button>
                </div>
                {users.map(({ profile, email }) => (
                  <div key={profile.uid} className="p-3.5 rounded-2xl liquid-glass flex flex-wrap items-center gap-3">
                    <AvatarView avatarData={profile.avatarData} displayName={profile.displayName} size="sm" isOnline={isActuallyOnline(profile)} />
                    <div className="flex-1 min-w-[160px]">
                      <NameWithBadge
                        name={profile.displayName}
                        verified={profile.verified}
                        className="text-sm font-bold block"
                        badgeSize={14}
                      />
                      <div className="text-xs text-[var(--text-secondary)]">
                        @{profile.username} &bull; {email || profile.uid}
                      </div>
                    </div>
                    <div className="flex gap-2">
                      <button
                        type="button"
                        onClick={async () => {
                          await setUserVerified(profile.uid, !profile.verified);
                          refresh();
                        }}
                        className="px-3 py-1.5 rounded-xl bg-[#1D9BF0]/15 text-[#1D9BF0] text-xs font-semibold cursor-pointer"
                      >
                        {profile.verified ? 'Remove Tick' : 'Verify'}
                      </button>
                      <button
                        type="button"
                        onClick={async () => {
                          await setUserBanned(profile.uid, !profile.banned);
                          refresh();
                        }}
                        className={`px-3 py-1.5 rounded-xl text-xs font-semibold cursor-pointer ${
                          profile.banned ? 'bg-emerald-500/15 text-emerald-500' : 'bg-red-500/15 text-red-500'
                        }`}
                      >
                        {profile.banned ? 'Unban' : 'Ban'}
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}

            {tab === 'VERIFICATIONS' && (
              <div className="space-y-3">
                {verifs.map((v) => (
                  <div key={v.id} className="p-4 rounded-2xl bg-[var(--bg-surface)] border border-[var(--border-subtle)] space-y-2">
                    <div className="flex justify-between">
                      <div className="font-bold text-sm">
                        {v.displayName} (@{v.username}) &bull; {v.category}
                      </div>
                      <span className="text-xs font-bold">{v.status}</span>
                    </div>
                    <p className="text-xs text-[var(--text-secondary)]">{v.reason}</p>
                    {v.status === 'PENDING' && (
                      <div className="flex gap-2 pt-1">
                        <button
                          type="button"
                          onClick={async () => {
                            await reviewVerificationRequest(v, true, 'Approved by admin');
                            refresh();
                          }}
                          className="px-3.5 py-1.5 rounded-xl bg-[#1E6FFF] text-white text-xs font-semibold cursor-pointer"
                        >
                          Approve
                        </button>
                        <button
                          type="button"
                          onClick={async () => {
                            await reviewVerificationRequest(v, false, 'Not eligible yet');
                            refresh();
                          }}
                          className="px-3.5 py-1.5 rounded-xl bg-red-500/15 text-red-500 text-xs font-semibold cursor-pointer"
                        >
                          Reject
                        </button>
                      </div>
                    )}
                  </div>
                ))}
              </div>
            )}

            {tab === 'REPORTS' && (
              <div className="space-y-3">
                {reports.map((r) => (
                  <div key={r.id} className="p-4 rounded-2xl bg-[var(--bg-surface)] border border-[var(--border-subtle)] space-y-2">
                    <div className="flex justify-between text-sm font-bold">
                      <span>@{r.reportedUsername} &mdash; {r.reason}</span>
                      <span className="text-xs">{r.status}</span>
                    </div>
                    {r.details && <p className="text-xs text-[var(--text-secondary)]">{r.details}</p>}
                    {r.status === 'OPEN' && (
                      <div className="flex gap-2 pt-1">
                        <button
                          type="button"
                          onClick={async () => {
                            await resolveReport(r, 'RESOLVED', 'Resolved & warned', false);
                            refresh();
                          }}
                          className="px-3 py-1.5 rounded-xl bg-[#1E6FFF] text-white text-xs font-semibold cursor-pointer"
                        >
                          Resolve
                        </button>
                        <button
                          type="button"
                          onClick={async () => {
                            await resolveReport(r, 'RESOLVED', 'Account banned', true);
                            refresh();
                          }}
                          className="px-3 py-1.5 rounded-xl bg-red-500 text-white text-xs font-semibold cursor-pointer"
                        >
                          Resolve &amp; Ban
                        </button>
                        <button
                          type="button"
                          onClick={async () => {
                            await resolveReport(r, 'DISMISSED', 'Dismissed', false);
                            refresh();
                          }}
                          className="px-3 py-1.5 rounded-xl bg-[var(--bg-surface-variant)] text-xs font-semibold cursor-pointer"
                        >
                          Dismiss
                        </button>
                      </div>
                    )}
                  </div>
                ))}
              </div>
            )}

            {tab === 'RELEASE' && (
              <form
                onSubmit={async (e) => {
                  e.preventDefault();
                  setRelSuccess(null);
                  setError(null);
                  try {
                    await publishAppRelease({
                      versionCode: Number(relCode),
                      versionName: relName,
                      title: relTitle,
                      changelog: relNotes,
                      downloadUrl: relUrl,
                      mandatory: false
                    });
                    setRelSuccess('Live release published to appConfig/latestRelease!');
                  } catch (err) {
                    setError(err instanceof Error ? err.message : 'Failed to publish release');
                  }
                }}
                className="p-5 rounded-3xl bg-[var(--bg-surface)] border border-[var(--border-subtle)] space-y-3"
              >
                <h3 className="font-bold">Publish App Release</h3>
                <div className="grid grid-cols-2 gap-2">
                  <input type="number" value={relCode} onChange={(e) => setRelCode(e.target.value)} placeholder="Version Code" className="px-3 py-2 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm" />
                  <input type="text" value={relName} onChange={(e) => setRelName(e.target.value)} placeholder="Version Name" className="px-3 py-2 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm" />
                </div>
                <input type="text" value={relTitle} onChange={(e) => setRelTitle(e.target.value)} placeholder="Release Title" className="w-full px-3 py-2 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm" />
                <textarea rows={3} value={relNotes} onChange={(e) => setRelNotes(e.target.value)} placeholder="Changelog..." required className="w-full px-3 py-2 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm" />
                <input type="url" value={relUrl} onChange={(e) => setRelUrl(e.target.value)} placeholder="https://..." required className="w-full px-3 py-2 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm" />
                {relSuccess && <p className="text-xs text-emerald-500 font-semibold">{relSuccess}</p>}
                <button type="submit" className="w-full py-2.5 rounded-xl bg-[#1E6FFF] text-white text-sm font-semibold cursor-pointer">
                  Publish Update Notification
                </button>
              </form>
            )}

            {tab === 'LOGS' && (
              <div className="space-y-2">
                {logs.map((l) => (
                  <div key={l.id} className="p-3 rounded-2xl bg-[var(--bg-surface)] border border-[var(--border-subtle)] text-xs">
                    <span className="font-bold text-[#1E6FFF]">{l.action}</span> &bull; {l.details} ({formatTimestamp(l.createdAt)})
                  </div>
                ))}
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
};
