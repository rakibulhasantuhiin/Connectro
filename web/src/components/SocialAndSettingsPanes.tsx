import React, { useEffect, useMemo, useState } from 'react';
import { signOut } from 'firebase/auth';
import {
  BadgeCheck,
  Bell,
  Bookmark,
  Cake,
  Contact,
  Edit3,
  Globe,
  Grid,
  History,
  Lock,
  LogOut,
  MessageCircle,
  Moon,
  Phone,
  RefreshCw,
  Search,
  Shield,
  Sun,
  Trash2,
  Users,
  Video,
  X,
  Zap
} from 'lucide-react';
import { CallHistoryList, type CallHistoryFilter } from './CallHistoryList';
import { auth } from '../services/firebase';
import {
  deleteMyAccount,
  findUserByExactUsername,
  findUsersByPhoneNumbers,
  getOrCreateDirectChat,
  loadAdminDashboard,
  loadAdminLogs,
  loadAdminUsers,
  loadRtcRelayConfig,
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
  saveRtcRelayConfig,
  searchDiscoverableUsers,
  setUserBanned,
  setUserVerified,
  submitVerificationRequest,
  unblockUser,
  updateAccountPrivacy
} from '../services/connectroService';
import { loadCachedDirectory, saveCachedDirectory } from '../services/localCache';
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
  type VoiceCall,
  formatBirthDate,
  formatTimestamp,
  isActuallyOnline
} from '../types/models';
import { ProfileSetupForm } from './AuthScreens';
import { AvatarView, ErrorAlert, LoadingSpinner, NameWithBadge } from './CommonUi';

let cachedPeopleList: UserProfile[] = [];
let cachedPeopleOwnerUid = '';

export const PeoplePane: React.FC<{
  currentUser: UserProfile;
  callHistory?: VoiceCall[];
  usersCache?: Record<string, UserProfile>;
  onStartCall?: (target: UserProfile, chatId: string, isVideo: boolean) => void;
  onOpenUserProfile: (uid: string) => void;
  onOpenChat: (chatId: string) => void;
}> = ({
  currentUser,
  callHistory = [],
  usersCache = {},
  onStartCall,
  onOpenUserProfile,
  onOpenChat
}) => {
  const [tab, setTab] = useState<'CONTACTS' | 'CALL_HISTORY'>('CONTACTS');
  const [callFilter, setCallFilter] = useState<CallHistoryFilter>('ALL');
  const [showActivityModal, setShowActivityModal] = useState(false);
  const [activitySubTab, setActivitySubTab] = useState<'REQUESTS' | 'ALERTS'>('REQUESTS');
  const [queryText, setQueryText] = useState('');
  const [allUsers, setAllUsers] = useState<UserProfile[]>(() =>
    cachedPeopleOwnerUid === currentUser.uid ? cachedPeopleList : []
  );
  const [loading, setLoading] = useState(() =>
    cachedPeopleOwnerUid === currentUser.uid ? cachedPeopleList.length === 0 : true
  );
  const [refreshing, setRefreshing] = useState(false);
  const [requests, setRequests] = useState<FollowRequest[]>([]);
  const [notifications, setNotifications] = useState<AppNotification[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [busyRequestId, setBusyRequestId] = useState<string | null>(null);
  const [requestError, setRequestError] = useState<string | null>(null);
  const [phoneMatches, setPhoneMatches] = useState<UserProfile[]>([]);
  const [phoneSyncing, setPhoneSyncing] = useState(false);
  const [phoneSyncTried, setPhoneSyncTried] = useState(false);
  const [manualPhoneQuery, setManualPhoneQuery] = useState('');
  const [exactMatch, setExactMatch] = useState<UserProfile | null>(null);

  useEffect(() => {
    const u1 = observeIncomingFollowRequests(currentUser.uid, setRequests);
    const u2 = observeNotifications(currentUser.uid, setNotifications);
    return () => {
      u1();
      u2();
    };
  }, [currentUser.uid]);

  const loadPeople = async (showSpinner: boolean, forceRemote = false) => {
    if (!forceRemote && cachedPeopleOwnerUid === currentUser.uid && cachedPeopleList.length > 0) {
      const disk = loadCachedDirectory(currentUser.uid);
      if (disk.isFresh) {
        setAllUsers(cachedPeopleList);
        setLoading(false);
        return;
      }
    }
    if (showSpinner) setLoading(true);
    else setRefreshing(true);
    try {
      const res = await searchDiscoverableUsers('', currentUser.uid);
      cachedPeopleOwnerUid = currentUser.uid;
      cachedPeopleList = res;
      saveCachedDirectory(currentUser.uid, res);
      setAllUsers(res);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to load contacts');
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  };

  useEffect(() => {
    const memFresh = cachedPeopleOwnerUid === currentUser.uid && cachedPeopleList.length > 0;
    const disk = loadCachedDirectory(currentUser.uid);
    if (memFresh) {
      setAllUsers(cachedPeopleList);
      setLoading(false);
      if (!disk.isFresh) void loadPeople(false, true);
    } else if (disk.users.length > 0) {
      cachedPeopleOwnerUid = currentUser.uid;
      cachedPeopleList = disk.users;
      setAllUsers(disk.users);
      setLoading(false);
      if (!disk.isFresh) void loadPeople(false, true);
    } else {
      void loadPeople(true, true);
    }
  }, [currentUser.uid]);

  useEffect(() => {
    const q = queryText.trim().toLowerCase().replace(/^@/, '');
    if (q.length < 3) {
      setExactMatch(null);
      return;
    }
    const alreadyLocal = allUsers.some(
      (u) =>
        u.displayNameLower.includes(q) ||
        u.username.toLowerCase().includes(q) ||
        u.uid.toLowerCase() === q
    );
    if (alreadyLocal) {
      setExactMatch(null);
      return;
    }
    let cancelled = false;
    const t = window.setTimeout(() => {
      findUserByExactUsername(q, currentUser.uid)
        .then((u) => {
          if (!cancelled) setExactMatch(u);
        })
        .catch(() => {});
    }, 350);
    return () => {
      cancelled = true;
      clearTimeout(t);
    };
  }, [queryText, allUsers, currentUser.uid]);

  const filteredUsers = useMemo(() => {
    const q = queryText.trim().toLowerCase().replace(/^@/, '');
    if (!q) return allUsers;
    const matches = allUsers.filter(
      (u) =>
        u.displayNameLower.includes(q) ||
        u.username.toLowerCase().includes(q) ||
        u.uid.toLowerCase() === q
    );
    if (exactMatch && !matches.some((u) => u.uid === exactMatch.uid)) {
      return [exactMatch, ...matches];
    }
    return matches;
  }, [allUsers, queryText, exactMatch]);

  const unreadNotifs = notifications.filter((n) => !n.read).length;
  const activityBadge = requests.length + unreadNotifs;
  const supportsWebContactsPicker =
    typeof navigator !== 'undefined' &&
    'contacts' in navigator &&
    typeof (navigator as unknown as { contacts?: { select?: unknown } }).contacts?.select === 'function';

  const handleWebContactsSync = async () => {
    setError(null);
    setPhoneSyncing(true);
    try {
      const picker = (navigator as unknown as {
        contacts: { select: (props: string[], opts: { multiple: boolean }) => Promise<Array<{ tel?: string[] }>> };
      }).contacts;
      const picked = await picker.select(['tel'], { multiple: true });
      const phones = picked.flatMap((c) => c.tel || []).filter(Boolean);
      const matches = await findUsersByPhoneNumbers(phones, currentUser.uid);
      setPhoneMatches(matches);
      setPhoneSyncTried(true);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unable to access contacts');
    } finally {
      setPhoneSyncing(false);
    }
  };

  const handleManualPhoneLookup = async (e: React.FormEvent) => {
    e.preventDefault();
    const phones = manualPhoneQuery
      .split(/[,;\n]+/)
      .map((s) => s.trim())
      .filter((s) => s.length >= 5);
    if (phones.length === 0) return;
    setError(null);
    setPhoneSyncing(true);
    try {
      const matches = await findUsersByPhoneNumbers(phones, currentUser.uid);
      setPhoneMatches(matches);
      setPhoneSyncTried(true);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Phone lookup failed');
    } finally {
      setPhoneSyncing(false);
    }
  };

  const phoneMatchIds = useMemo(() => new Set(phoneMatches.map((m) => m.uid)), [phoneMatches]);

  return (
    <div className="flex flex-col h-full liquid-backdrop">
      <div className="px-4 sm:px-6 pt-5 pb-3 liquid-glass-strong border-b border-[var(--border-subtle)] space-y-3">
        <div className="flex items-center justify-between gap-3">
          <div className="min-w-0">
            <h1 className="text-2xl font-bold truncate">People</h1>
            <p className="text-xs text-[var(--text-secondary)]">
              {tab === 'CONTACTS'
                ? `${allUsers.length} ${allUsers.length === 1 ? 'person' : 'people'} on Connectro`
                : `${callHistory.length} recorded ${callHistory.length === 1 ? 'call' : 'calls'}`}
            </p>
          </div>
          <div className="flex items-center gap-2 shrink-0">
            {tab === 'CONTACTS' && (
              <button
                type="button"
                onClick={() => void loadPeople(allUsers.length === 0, true)}
                className="w-9 h-9 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
                title="Refresh people"
                aria-label="Refresh people"
              >
                <RefreshCw size={16} className={refreshing ? 'animate-spin text-[#1E6FFF]' : ''} />
              </button>
            )}
            <button
              type="button"
              onClick={() => {
                setActivitySubTab(requests.length > 0 ? 'REQUESTS' : 'ALERTS');
                setShowActivityModal(true);
              }}
              className="relative w-9 h-9 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
              title="Follow requests & alerts"
              aria-label="Follow requests and alerts"
            >
              <Bell size={17} />
              {activityBadge > 0 && (
                <span className="absolute -top-1 -right-1 min-w-4 h-4 px-1 rounded-full bg-red-500 text-white text-[9px] font-bold flex items-center justify-center">
                  {activityBadge > 99 ? '99+' : activityBadge}
                </span>
              )}
            </button>
          </div>
        </div>

        {/* Clean 2-tab Liquid-Glass Switcher */}
        <div className="grid grid-cols-2 gap-1.5 p-1 rounded-2xl bg-[var(--bg-surface-variant)]/70 border border-[var(--border-subtle)]">
          <button
            type="button"
            onClick={() => setTab('CONTACTS')}
            className={`py-2 px-3 rounded-xl text-xs font-bold flex items-center justify-center gap-1.5 cursor-pointer transition ${
              tab === 'CONTACTS'
                ? 'bg-[#1E6FFF] text-white shadow-sm'
                : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'
            }`}
          >
            <Users size={15} />
            <span>Contacts &amp; People</span>
          </button>
          <button
            type="button"
            onClick={() => setTab('CALL_HISTORY')}
            className={`py-2 px-3 rounded-xl text-xs font-bold flex items-center justify-center gap-1.5 cursor-pointer transition ${
              tab === 'CALL_HISTORY'
                ? 'bg-[#1E6FFF] text-white shadow-sm'
                : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'
            }`}
          >
            <History size={15} />
            <span>Call History</span>
            {callHistory.length > 0 && (
              <span
                className={`px-1.5 py-0.5 rounded-full text-[10px] font-extrabold ${
                  tab === 'CALL_HISTORY'
                    ? 'bg-white/22 text-white'
                    : 'bg-[#1E6FFF]/12 text-[#1E6FFF]'
                }`}
              >
                {callHistory.length}
              </span>
            )}
          </button>
        </div>

        {tab === 'CONTACTS' && (
          <div className="relative">
            <Search size={16} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-[var(--text-secondary)]" />
            <input
              type="text"
              value={queryText}
              onChange={(e) => setQueryText(e.target.value)}
              placeholder="Search name, @username, or UID..."
              className="w-full pl-10 pr-9 py-2.5 rounded-2xl bg-[var(--bg-surface-variant)]/60 border border-[var(--border-subtle)] text-sm focus:outline-none focus:ring-2 focus:ring-[#1E6FFF]"
            />
            {queryText && (
              <button
                type="button"
                onClick={() => setQueryText('')}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 w-6 h-6 rounded-full hover:bg-black/10 dark:hover:bg-white/10 flex items-center justify-center cursor-pointer"
                aria-label="Clear search"
              >
                <X size={13} />
              </button>
            )}
          </div>
        )}
      </div>

      <div className="flex-1 overflow-y-auto p-4 sm:p-6 pb-24 md:pb-8 space-y-2.5">
        {error && <ErrorAlert message={error} onDismiss={() => setError(null)} />}

        {tab === 'CONTACTS' ? (
          <>
            <div className="p-3.5 rounded-2xl liquid-glass space-y-2.5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2.5 min-w-0">
                  <div className="w-9 h-9 rounded-full bg-[#1E6FFF]/14 text-[#1E6FFF] flex items-center justify-center shrink-0">
                    <Contact size={18} />
                  </div>
                  <div className="min-w-0">
                    <div className="text-sm font-bold">Phone Contacts on Connectro</div>
                    <div className="text-xs text-[var(--text-secondary)]">
                      Find friends using the mobile numbers saved on their Connectro profiles.
                    </div>
                  </div>
                </div>
                {supportsWebContactsPicker && (
                  <button
                    type="button"
                    disabled={phoneSyncing}
                    onClick={handleWebContactsSync}
                    className="px-3.5 py-2 rounded-xl bg-[#1E6FFF] text-white text-xs font-semibold cursor-pointer disabled:opacity-60"
                  >
                    {phoneSyncing ? 'Syncing...' : 'Sync Phone Contacts'}
                  </button>
                )}
              </div>

              <form onSubmit={handleManualPhoneLookup} className="flex gap-2">
                <input
                  type="tel"
                  value={manualPhoneQuery}
                  onChange={(e) => setManualPhoneQuery(e.target.value)}
                  placeholder="Enter phone number(s) to find friends (e.g. +8801...)"
                  className="flex-1 px-3.5 py-2 rounded-xl bg-[var(--bg-surface-variant)]/60 border border-[var(--border-subtle)] text-xs focus:outline-none focus:ring-2 focus:ring-[#1E6FFF]"
                />
                <button
                  type="submit"
                  disabled={phoneSyncing || manualPhoneQuery.trim().length < 5}
                  className="px-3.5 py-2 rounded-xl bg-[#1E6FFF]/15 text-[#1E6FFF] hover:bg-[#1E6FFF]/25 text-xs font-semibold cursor-pointer disabled:opacity-50"
                >
                  {phoneSyncing ? 'Searching...' : 'Find'}
                </button>
              </form>

              {phoneSyncTried && phoneMatches.length === 0 && (
                <div className="text-xs text-[var(--text-secondary)]">
                  No Connectro account found for those phone number(s).
                </div>
              )}

              {phoneMatches.length > 0 && (
                <div className="pt-1 space-y-2">
                  <div className="text-[11px] font-bold uppercase tracking-wider text-[#1E6FFF]">
                    Matched Contacts ({phoneMatches.length})
                  </div>
                  <div className="grid grid-cols-1 lg:grid-cols-2 gap-2.5">
                    {phoneMatches.map((u) => (
                      <div
                        key={`phone_${u.uid}`}
                        className="p-3.5 rounded-2xl liquid-glass border border-[#1E6FFF]/30 flex items-center gap-3 hover:border-[#1E6FFF]/50 transition"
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
                            singleLine
                            className="font-bold text-sm block"
                            badgeSize={14}
                          />
                          <div className="text-xs text-[var(--text-secondary)] flex items-center gap-1.5 min-w-0">
                            <span className="truncate">@{u.username}</span>
                            {u.accountPrivacy === 'PRIVATE' && <Lock size={11} className="shrink-0" />}
                            <span className="shrink-0 whitespace-nowrap px-1.5 py-0.5 rounded bg-[#1E6FFF]/14 text-[#1E6FFF] text-[10px] font-semibold">
                              In Contacts
                            </span>
                          </div>
                        </button>
                        <div className="flex items-center gap-1.5 shrink-0">
                          {onStartCall && (
                            <>
                              <button
                                type="button"
                                onClick={async () => {
                                  try {
                                    const chatId = await getOrCreateDirectChat(u.uid);
                                    onStartCall(u, chatId, false);
                                  } catch (e) {
                                    setError(e instanceof Error ? e.message : 'Cannot start voice call');
                                  }
                                }}
                                className="w-9 h-9 rounded-full liquid-glass-icon text-[#1E6FFF] flex items-center justify-center cursor-pointer"
                                title="Voice Call"
                                aria-label={`Voice call ${u.displayName}`}
                              >
                                <Phone size={16} />
                              </button>
                              <button
                                type="button"
                                onClick={async () => {
                                  try {
                                    const chatId = await getOrCreateDirectChat(u.uid);
                                    onStartCall(u, chatId, true);
                                  } catch (e) {
                                    setError(e instanceof Error ? e.message : 'Cannot start video call');
                                  }
                                }}
                                className="w-9 h-9 rounded-full liquid-glass-icon text-[#1E6FFF] flex items-center justify-center cursor-pointer"
                                title="Video Call"
                                aria-label={`Video call ${u.displayName}`}
                              >
                                <Video size={16} />
                              </button>
                            </>
                          )}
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
                            className="w-9 h-9 rounded-full bg-[#1E6FFF]/12 text-[#1E6FFF] hover:bg-[#1E6FFF]/20 flex items-center justify-center cursor-pointer transition"
                            title={u.accountPrivacy === 'PRIVATE' ? 'Message Request' : 'Message'}
                            aria-label={`Message ${u.displayName}`}
                          >
                            <MessageCircle size={16} />
                          </button>
                        </div>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>

            {loading ? (
              <LoadingSpinner label="Loading contacts..." />
            ) : filteredUsers.length === 0 ? (
              <div className="text-center py-12 text-sm text-[var(--text-secondary)]">
                No matching Connectro accounts found.
              </div>
            ) : (
              <div className="grid grid-cols-1 lg:grid-cols-2 gap-3">
                {filteredUsers.map((u) => (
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
                        singleLine
                        className="font-bold text-sm block"
                        badgeSize={14}
                      />
                      <div className="text-xs text-[var(--text-secondary)] flex items-center gap-1.5 min-w-0">
                        <span className="truncate">@{u.username} &bull; {u.followersCount} followers</span>
                        {u.accountPrivacy === 'PRIVATE' && <Lock size={11} className="shrink-0" />}
                        {phoneMatchIds.has(u.uid) && (
                          <span className="shrink-0 whitespace-nowrap px-1.5 py-0.5 rounded bg-[#1E6FFF]/14 text-[#1E6FFF] text-[10px] font-semibold">
                            In Contacts
                          </span>
                        )}
                      </div>
                    </button>
                    <div className="flex items-center gap-1.5 shrink-0">
                      {onStartCall && (
                        <>
                          <button
                            type="button"
                            onClick={async () => {
                              try {
                                const chatId = await getOrCreateDirectChat(u.uid);
                                onStartCall(u, chatId, false);
                              } catch (e) {
                                setError(e instanceof Error ? e.message : 'Cannot start voice call');
                              }
                            }}
                            className="w-9 h-9 rounded-full liquid-glass-icon text-[#1E6FFF] flex items-center justify-center cursor-pointer"
                            title="Voice Call"
                            aria-label={`Voice call ${u.displayName}`}
                          >
                            <Phone size={16} />
                          </button>
                          <button
                            type="button"
                            onClick={async () => {
                              try {
                                const chatId = await getOrCreateDirectChat(u.uid);
                                onStartCall(u, chatId, true);
                              } catch (e) {
                                setError(e instanceof Error ? e.message : 'Cannot start video call');
                              }
                            }}
                            className="w-9 h-9 rounded-full liquid-glass-icon text-[#1E6FFF] flex items-center justify-center cursor-pointer"
                            title="Video Call"
                            aria-label={`Video call ${u.displayName}`}
                          >
                            <Video size={16} />
                          </button>
                        </>
                      )}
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
                        className="w-9 h-9 rounded-full bg-[#1E6FFF]/12 text-[#1E6FFF] hover:bg-[#1E6FFF]/20 flex items-center justify-center cursor-pointer transition"
                        title={u.accountPrivacy === 'PRIVATE' ? 'Message Request' : 'Message'}
                        aria-label={`Message ${u.displayName}`}
                      >
                        <MessageCircle size={16} />
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </>
        ) : (
          <div className="max-w-3xl mx-auto">
            <CallHistoryList
              calls={callHistory}
              currentUid={currentUser.uid}
              usersCache={usersCache}
              filter={callFilter}
              onChangeFilter={setCallFilter}
              onStartCall={onStartCall}
              onOpenChat={onOpenChat}
            />
          </div>
        )}
      </div>

      {showActivityModal && (
        <div
          className="fixed inset-0 z-50 bg-black/45 backdrop-blur-sm flex items-center justify-center p-4 animate-liquid-fade"
          onClick={() => setShowActivityModal(false)}
        >
          <div
            className="w-full max-w-md max-h-[82vh] flex flex-col liquid-glass-strong rounded-3xl p-5 shadow-2xl space-y-3 animate-liquid-pop"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <Bell size={18} className="text-[#1E6FFF]" />
                <h3 className="font-bold text-base">Requests &amp; Alerts</h3>
              </div>
              <button
                type="button"
                onClick={() => setShowActivityModal(false)}
                className="w-8 h-8 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
                aria-label="Close"
              >
                <X size={16} />
              </button>
            </div>

            <div className="flex gap-2">
              <button
                type="button"
                onClick={() => setActivitySubTab('REQUESTS')}
                className={`px-3.5 py-1.5 rounded-full text-xs font-semibold cursor-pointer ${
                  activitySubTab === 'REQUESTS'
                    ? 'bg-[#1E6FFF] text-white'
                    : 'bg-[var(--bg-surface-variant)] text-[var(--text-secondary)]'
                }`}
              >
                Requests {requests.length > 0 ? `(${requests.length})` : ''}
              </button>
              <button
                type="button"
                onClick={() => setActivitySubTab('ALERTS')}
                className={`px-3.5 py-1.5 rounded-full text-xs font-semibold cursor-pointer ${
                  activitySubTab === 'ALERTS'
                    ? 'bg-[#1E6FFF] text-white'
                    : 'bg-[var(--bg-surface-variant)] text-[var(--text-secondary)]'
                }`}
              >
                Alerts {unreadNotifs > 0 ? `(${unreadNotifs})` : ''}
              </button>
            </div>

            <div className="flex-1 overflow-y-auto space-y-2.5 pr-1">
              {requestError && <ErrorAlert message={requestError} onDismiss={() => setRequestError(null)} />}
              {activitySubTab === 'REQUESTS' ? (
                requests.length === 0 ? (
                  <div className="text-center py-10 text-sm text-[var(--text-secondary)]">
                    No pending follow requests.
                  </div>
                ) : (
                  requests.map((req) => {
                    const isReqBusy = busyRequestId === req.id;
                    return (
                      <div
                        key={req.id}
                        className="p-3.5 rounded-2xl liquid-glass flex items-center gap-3"
                      >
                        <AvatarView avatarData={req.fromAvatar} displayName={req.fromName} size="md" />
                        <div className="flex-1 min-w-0">
                          <NameWithBadge name={req.fromName} className="font-bold text-sm block" badgeSize={14} />
                          <div className="text-xs text-[var(--text-secondary)]">@{req.fromUsername}</div>
                        </div>
                        <div className="flex gap-2">
                          <button
                            type="button"
                            disabled={isReqBusy}
                            onClick={async () => {
                              setBusyRequestId(req.id);
                              setRequestError(null);
                              try {
                                await respondToFollowRequest(req, true, currentUser);
                              } catch (err) {
                                setRequestError(err instanceof Error ? err.message : 'Unable to accept request');
                              } finally {
                                setBusyRequestId(null);
                              }
                            }}
                            className="px-3 py-1.5 rounded-xl bg-[#1E6FFF] text-white text-xs font-semibold cursor-pointer disabled:opacity-50"
                          >
                            {isReqBusy ? '...' : 'Accept'}
                          </button>
                          <button
                            type="button"
                            disabled={isReqBusy}
                            onClick={async () => {
                              setBusyRequestId(req.id);
                              setRequestError(null);
                              try {
                                await respondToFollowRequest(req, false, currentUser);
                              } catch (err) {
                                setRequestError(err instanceof Error ? err.message : 'Unable to decline request');
                              } finally {
                                setBusyRequestId(null);
                              }
                            }}
                            className="px-3 py-1.5 rounded-xl bg-[var(--bg-surface-variant)] text-xs font-semibold cursor-pointer disabled:opacity-50"
                          >
                            Decline
                          </button>
                        </div>
                      </div>
                    );
                  })
                )
              ) : notifications.length === 0 ? (
                <div className="text-center py-10 text-sm text-[var(--text-secondary)]">
                  No notifications yet.
                </div>
              ) : (
                notifications.map((n) => (
                  <button
                    key={n.id}
                    type="button"
                    onClick={() => {
                      if (!n.read) markNotificationRead(n.id);
                      if (n.actorUid) {
                        setShowActivityModal(false);
                        onOpenUserProfile(n.actorUid);
                      }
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
              )}
            </div>
          </div>
        </div>
      )}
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
  callHistory?: VoiceCall[];
  usersCache?: Record<string, UserProfile>;
  savedCount?: number;
  onStartCall?: (target: UserProfile, chatId: string, isVideo: boolean) => void;
  onOpenChat?: (chatId: string) => void;
  onOpenSaved?: () => void;
  onOpenMyProfile?: () => void;
  onOpenAdmin: () => void;
}> = ({
  currentUser,
  isAdmin,
  themeMode,
  onChangeTheme,
  lowDataMode,
  onToggleLowData,
  callHistory = [],
  usersCache = {},
  savedCount = 0,
  onStartCall,
  onOpenChat,
  onOpenSaved,
  onOpenMyProfile,
  onOpenAdmin
}) => {
  const [editingProfile, setEditingProfile] = useState(false);
  const [callFilter, setCallFilter] = useState<CallHistoryFilter>('ALL');
  const [showAllCallsModal, setShowAllCallsModal] = useState(false);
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
          <div className="flex flex-wrap sm:flex-col items-center justify-center gap-2 shrink-0">
            <button
              type="button"
              onClick={() => setEditingProfile(true)}
              className="px-4 py-2.5 rounded-xl bg-[#1E6FFF] text-white text-xs font-semibold flex items-center gap-1.5 cursor-pointer"
            >
              <Edit3 size={14} />
              <span>Edit Profile</span>
            </button>
            <div className="flex items-center gap-2">
              {onOpenSaved && (
                <button
                  type="button"
                  onClick={onOpenSaved}
                  className="px-3.5 py-2 rounded-xl bg-[#1E6FFF]/12 hover:bg-[#1E6FFF]/20 text-[#1E6FFF] text-xs font-semibold flex items-center gap-1.5 cursor-pointer transition"
                >
                  <Bookmark size={14} />
                  <span>Saved{savedCount > 0 ? ` (${savedCount})` : ''}</span>
                </button>
              )}
              {onOpenMyProfile && (
                <button
                  type="button"
                  onClick={onOpenMyProfile}
                  className="px-3.5 py-2 rounded-xl liquid-glass-icon text-[var(--text-primary)] text-xs font-semibold flex items-center gap-1.5 cursor-pointer transition"
                >
                  <Grid size={14} />
                  <span>My Posts</span>
                </button>
              )}
            </div>
          </div>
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

          <div className="flex items-center justify-between pt-2 border-t border-[var(--border-subtle)]">
            <div className="flex items-center gap-2.5">
              <div className="w-9 h-9 rounded-full liquid-glass-icon flex items-center justify-center text-[#1E6FFF]">
                {currentUser.accountPrivacy === 'PRIVATE' ? <Lock size={17} /> : <Globe size={17} />}
              </div>
              <div>
                <div className="text-sm font-semibold">
                  {currentUser.accountPrivacy === 'PRIVATE' ? 'Private Account' : 'Public Account'}
                </div>
                <div className="text-xs text-[var(--text-secondary)]">
                  {currentUser.accountPrivacy === 'PRIVATE'
                    ? 'Followers must be approved before viewing full details'
                    : 'Anyone on Connectro can follow directly'}
                </div>
              </div>
            </div>
            <button
              type="button"
              onClick={async () => {
                setError(null);
                const next = currentUser.accountPrivacy === 'PRIVATE' ? 'PUBLIC' : 'PRIVATE';
                try {
                  await updateAccountPrivacy(next);
                } catch (err) {
                  setError(err instanceof Error ? err.message : 'Unable to switch account privacy');
                }
              }}
              className={`px-3 py-1.5 rounded-xl text-xs font-semibold cursor-pointer transition ${
                currentUser.accountPrivacy === 'PRIVATE'
                  ? 'bg-amber-500/15 text-amber-600 dark:text-amber-300'
                  : 'bg-[#1E6FFF]/15 text-[#1E6FFF]'
              }`}
            >
              {currentUser.accountPrivacy === 'PRIVATE' ? 'Switch to Public' : 'Switch to Private'}
            </button>
          </div>
        </div>

        {/* Call History */}
        <div className="p-5 rounded-3xl liquid-glass space-y-3">
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <div className="w-8 h-8 rounded-full liquid-glass-icon flex items-center justify-center text-[#1E6FFF]">
                <History size={16} />
              </div>
              <div>
                <h3 className="font-bold text-sm">Call History</h3>
                <p className="text-[11px] text-[var(--text-secondary)]">
                  Recent audio &amp; video calls ({callHistory.length})
                </p>
              </div>
            </div>
            {callHistory.length > 4 && (
              <button
                type="button"
                onClick={() => setShowAllCallsModal(true)}
                className="text-xs font-semibold text-[#1E6FFF] hover:underline cursor-pointer"
              >
                View all
              </button>
            )}
          </div>

          <CallHistoryList
            calls={callHistory}
            currentUid={currentUser.uid}
            usersCache={usersCache}
            filter={callFilter}
            onChangeFilter={setCallFilter}
            onStartCall={onStartCall}
            onOpenChat={onOpenChat}
            maxVisible={4}
          />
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

      {showAllCallsModal && (
        <div
          className="fixed inset-0 z-50 bg-black/45 backdrop-blur-sm flex items-center justify-center p-4 animate-liquid-fade"
          onClick={() => setShowAllCallsModal(false)}
        >
          <div
            className="w-full max-w-lg max-h-[85vh] flex flex-col liquid-glass-strong rounded-3xl p-5 shadow-2xl space-y-3 animate-liquid-pop"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <History size={18} className="text-[#1E6FFF]" />
                <h3 className="font-bold text-base">Call History ({callHistory.length})</h3>
              </div>
              <button
                type="button"
                onClick={() => setShowAllCallsModal(false)}
                className="w-8 h-8 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
                aria-label="Close"
              >
                <X size={16} />
              </button>
            </div>
            <div className="overflow-y-auto pr-1">
              <CallHistoryList
                calls={callHistory}
                currentUid={currentUser.uid}
                usersCache={usersCache}
                filter={callFilter}
                onChangeFilter={setCallFilter}
                onStartCall={(target, cId, isVideo) => {
                  setShowAllCallsModal(false);
                  onStartCall?.(target, cId, isVideo);
                }}
                onOpenChat={(cid) => {
                  setShowAllCallsModal(false);
                  onOpenChat?.(cid);
                }}
              />
            </div>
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
  const [tab, setTab] = useState<'METRICS' | 'USERS' | 'VERIFICATIONS' | 'REPORTS' | 'RELAY' | 'RELEASE' | 'LOGS'>('METRICS');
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

  const [meteredDomain, setMeteredDomain] = useState('');
  const [meteredApiKey, setMeteredApiKey] = useState('');
  const [turnUrls, setTurnUrls] = useState('');
  const [turnUsername, setTurnUsername] = useState('');
  const [turnCredential, setTurnCredential] = useState('');
  const [forceRelay, setForceRelay] = useState(false);
  const [relaySuccess, setRelaySuccess] = useState<string | null>(null);

  const refresh = async () => {
    setLoading(true);
    setError(null);
    try {
      const [m, u, v, r, l, rtc] = await Promise.all([
        loadAdminDashboard(),
        loadAdminUsers(search),
        loadVerificationRequests(),
        loadUserReports(),
        loadAdminLogs(),
        loadRtcRelayConfig()
      ]);
      setMetrics(m);
      setUsers(u);
      setVerifs(v);
      setReports(r);
      setLogs(l);
      if (rtc) {
        setMeteredDomain(rtc.meteredDomain || '');
        setMeteredApiKey(rtc.meteredApiKey || '');
        setTurnUrls(rtc.turnUrls || '');
        setTurnUsername(rtc.turnUsername || '');
        setTurnCredential(rtc.turnCredential || '');
        setForceRelay(Boolean(rtc.forceRelay));
      }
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
          {(['METRICS', 'USERS', 'VERIFICATIONS', 'REPORTS', 'RELAY', 'RELEASE', 'LOGS'] as const).map((t) => (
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

            {tab === 'RELAY' && (
              <form
                onSubmit={async (e) => {
                  e.preventDefault();
                  setRelaySuccess(null);
                  setError(null);
                  try {
                    await saveRtcRelayConfig({
                      meteredDomain,
                      meteredApiKey,
                      turnUrls,
                      turnUsername,
                      turnCredential,
                      forceRelay
                    });
                    setRelaySuccess('Cross-network TURN relay saved to appConfig/rtcConfig!');
                  } catch (err) {
                    setError(err instanceof Error ? err.message : 'Failed to save TURN relay');
                  }
                }}
                className="p-5 rounded-3xl bg-[var(--bg-surface)] border border-[var(--border-subtle)] space-y-3"
              >
                <h3 className="font-bold">Cross-Network Call Relay (TURN)</h3>
                <p className="text-xs text-[var(--text-secondary)]">
                  Required for mobile data (CGNAT) and cross-network voice/video calls when direct P2P is blocked. You can get 20 GB/month free credentials at metered.ca/tools/openrelay or enter any TURN server.
                </p>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                  <input
                    type="text"
                    value={meteredDomain}
                    onChange={(e) => setMeteredDomain(e.target.value)}
                    placeholder="Metered Domain (e.g. yourapp.metered.live)"
                    className="px-3 py-2 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm"
                  />
                  <input
                    type="text"
                    value={meteredApiKey}
                    onChange={(e) => setMeteredApiKey(e.target.value)}
                    placeholder="Metered API Key"
                    className="px-3 py-2 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm"
                  />
                </div>
                <textarea
                  rows={2}
                  value={turnUrls}
                  onChange={(e) => setTurnUrls(e.target.value)}
                  placeholder="Custom TURN URLs (comma/newline separated, e.g. turn:host:3478, turns:host:443?transport=tcp)"
                  className="w-full px-3 py-2 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm"
                />
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                  <input
                    type="text"
                    value={turnUsername}
                    onChange={(e) => setTurnUsername(e.target.value)}
                    placeholder="Custom TURN Username"
                    className="px-3 py-2 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm"
                  />
                  <input
                    type="text"
                    value={turnCredential}
                    onChange={(e) => setTurnCredential(e.target.value)}
                    placeholder="Custom TURN Credential"
                    className="px-3 py-2 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm"
                  />
                </div>
                <label className="flex items-center gap-2 text-xs font-semibold cursor-pointer">
                  <input
                    type="checkbox"
                    checked={forceRelay}
                    onChange={(e) => setForceRelay(e.target.checked)}
                    className="w-4 h-4 accent-[#1E6FFF]"
                  />
                  <span>Force TURN relay only (strict firewall / CGNAT bypass)</span>
                </label>
                {relaySuccess && <p className="text-xs text-emerald-500 font-semibold">{relaySuccess}</p>}
                <button type="submit" className="w-full py-2.5 rounded-xl bg-[#1E6FFF] text-white text-sm font-semibold cursor-pointer">
                  Save Cross-Network Relay Config
                </button>
              </form>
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
