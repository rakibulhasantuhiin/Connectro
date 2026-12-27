import React, { useEffect, useMemo, useRef, useState } from 'react';
import { getRedirectResult, onAuthStateChanged, signOut, type User as FirebaseUser } from 'firebase/auth';
import {
  Bell,
  BellOff,
  CloudOff,
  Home,
  MessageSquare,
  Phone,
  Pin,
  PinOff,
  Plus,
  RefreshCw,
  Search,
  Settings,
  Users,
  Video,
  X
} from 'lucide-react';
import { auth } from './services/firebase';
import {
  acceptMessageRequest,
  checkIsAdmin,
  createGroupChat,
  declineMessageRequest,
  ensureUserBootstrap,
  getUsersByIds,
  loadFollowedPrivateStories,
  observeCallHistory,
  observeChatMembers,
  observeChats,
  observeOwnStories,
  observePublicStories,
  observeUser,
  prefetchChatMessages,
  searchDiscoverableUsers,
  seedUsersMemoryCache,
  setChatPinned,
  updatePresence
} from './services/connectroService';
import {
  deleteFeedPost,
  getMyPostReaction,
  incrementPostShareCount,
  loadCachedMyReactions,
  observePublicPosts,
  observeSavedMessages,
  postBookmarkIdFor,
  saveCachedMyReactions,
  toggleOrSetPostReaction,
  togglePostBookmark
} from './services/feedService';
import { playReceiveChime, warmupSoundEffects } from './services/soundEffects';
import {
  loadCachedChatMembers,
  loadCachedChats,
  loadCachedDirectory,
  loadCachedUserProfile,
  loadCachedUsers,
  saveCachedChatMembers,
  saveCachedChats,
  saveCachedDirectory,
  saveCachedUserProfile,
  saveCachedUsers
} from './services/localCache';
import { WebCallController, type WebCallState } from './services/webCallManager';
import {
  type Chat,
  type ChatMember,
  type ComposerInitialTab,
  type FeedPost,
  type PostReactionType,
  type SavedMessage,
  type Story,
  type ThemeMode,
  type UserProfile,
  type VoiceCall,
  formatTimestamp,
  isActuallyOnline,
  isIncomingRequestFor,
  isOutgoingRequestFrom,
  tsToMillis
} from './types/models';
import {
  BannedScreen,
  GoogleSignInScreen,
  ProfileSetupForm,
  WelcomeScreen
} from './components/AuthScreens';
import { CallOverlay } from './components/CallOverlay';
import { VideoCallComponent } from './components/VideoCallComponent';
import { ChatDetailPane } from './components/ChatDetailPane';
import { AvatarView, LoadingSpinner, NameWithBadge } from './components/CommonUi';
import { CreatePostModal, PostDetailModal } from './components/FeedComponents';
import { FeedPane } from './components/FeedPane';
import { SavedItemsModal } from './components/SavedItemsModal';
import { PeoplePane, SettingsAndProfilePane, AdminPane } from './components/SocialAndSettingsPanes';
import {
  CreateStoryStudioModal,
  StoriesTray,
  StoryViewerModal
} from './components/StoriesView';
import { UserProfileModal } from './components/UserProfileModal';

const THEME_KEY = 'connectro_theme_mode';
const LOW_DATA_KEY = 'connectro_low_data_mode';

export function App() {
  const [firebaseUser, setFirebaseUser] = useState<FirebaseUser | null>(null);
  const [authReady, setAuthReady] = useState(false);
  const [showWelcome, setShowWelcome] = useState(
    () => sessionStorage.getItem('connectro_redirect_pending') !== '1'
  );
  const [authError, setAuthError] = useState<string | null>(null);

  const [userProfile, setUserProfile] = useState<UserProfile | null>(null);
  const [profileLoading, setProfileLoading] = useState(false);
  const [profileError, setProfileError] = useState<string | null>(null);
  const [bootstrapAttempt, setBootstrapAttempt] = useState(0);
  const [isAdmin, setIsAdmin] = useState(false);

  const [themeMode, setThemeMode] = useState<ThemeMode>(
    () => (localStorage.getItem(THEME_KEY) as ThemeMode) || 'SYSTEM'
  );
  const [lowDataMode, setLowDataMode] = useState<boolean>(
    () => localStorage.getItem(LOW_DATA_KEY) === 'true'
  );
  const [isOnlineNet, setIsOnlineNet] = useState<boolean>(() => navigator.onLine);

  const [mainTab, setMainTab] = useState<'FEED' | 'CHATS' | 'PEOPLE' | 'SETTINGS'>(() => {
    const params = new URLSearchParams(window.location.search);
    return params.get('chat') ? 'CHATS' : 'FEED';
  });
  const [showAdmin, setShowAdmin] = useState(false);
  const [selectedChatId, setSelectedChatId] = useState<string | null>(() => {
    const params = new URLSearchParams(window.location.search);
    return params.get('chat');
  });
  const [viewingProfileUid, setViewingProfileUid] = useState<string | null>(null);

  // Conversations & Stories
  const [chats, setChats] = useState<Chat[]>([]);
  const [chatMembers, setChatMembers] = useState<Record<string, ChatMember>>({});
  const [usersCache, setUsersCache] = useState<Record<string, UserProfile>>({});
  const [chatSearch, setChatSearch] = useState('');
  const [chatFilterTab, setChatFilterTab] = useState<'ALL' | 'REQUESTS'>('ALL');
  const [publicStories, setPublicStories] = useState<Story[]>([]);
  const [ownStories, setOwnStories] = useState<Story[]>([]);
  const [followedStories, setFollowedStories] = useState<Story[]>([]);
  const [showCreateStory, setShowCreateStory] = useState(false);
  const [viewingStoryOwnerUid, setViewingStoryOwnerUid] = useState<string | null>(null);
  const [showNewGroup, setShowNewGroup] = useState(false);
  const [callHistory, setCallHistory] = useState<VoiceCall[]>([]);

  // News Feed & Saved Items
  const [feedPosts, setFeedPosts] = useState<FeedPost[]>([]);
  const [feedLoading, setFeedLoading] = useState(true);
  const [myReactions, setMyReactions] = useState<Record<string, PostReactionType>>({});
  const [savedItems, setSavedItems] = useState<SavedMessage[]>([]);
  const [showSavedModal, setShowSavedModal] = useState(false);
  const [createPostTab, setCreatePostTab] = useState<ComposerInitialTab | null>(null);
  const [draftRevision, setDraftRevision] = useState(0);
  const [postDetailState, setPostDetailState] = useState<{
    postId: string;
    focusComment: boolean;
  } | null>(null);
  const [feedToast, setFeedToast] = useState<string | null>(null);
  const fetchedReactionPostIdsRef = useRef<Set<string>>(new Set());
  const feedToastTimerRef = useRef<number | null>(null);

  // Toast alert for incoming message in another chat (shows sender avatar!)
  const [toastMsg, setToastMsg] = useState<{
    title: string;
    body: string;
    chatId: string;
    avatarData?: string;
    senderName?: string;
  } | null>(null);
  const lastChatSummaryRef = useRef<Record<string, string>>({});
  const recentNotifiedMsgRef = useRef<Record<string, { sig: string; msgTime: number }>>({});
  const chatsSeededRef = useRef(false);
  const sessionStartedAtRef = useRef(Date.now());
  const prefetchedChatsRef = useRef<Set<string>>(new Set());

  // WebRTC Voice Call controller
  const [activeCall, setActiveCall] = useState<WebCallState | null>(null);
  const callControllerRef = useRef<WebCallController | null>(null);
  if (!callControllerRef.current) {
    callControllerRef.current = new WebCallController(setActiveCall);
  }

  const sessionIdRef = useRef(`web_${Math.random().toString(36).slice(2, 10)}`);
  const usersCacheRef = useRef<Record<string, UserProfile>>({});
  const [nowMs, setNowMs] = useState(() => Date.now());

  useEffect(() => {
    usersCacheRef.current = usersCache;
  }, [usersCache]);

  useEffect(() => {
    warmupSoundEffects();
    const id = window.setInterval(() => setNowMs(Date.now()), 30_000);
    return () => clearInterval(id);
  }, []);

  // Theme application
  useEffect(() => {
    localStorage.setItem(THEME_KEY, themeMode);
    const apply = () => {
      const prefersDark = window.matchMedia('(prefers-color-scheme: dark)').matches;
      const isDark = themeMode === 'DARK' || (themeMode === 'SYSTEM' && prefersDark);
      document.documentElement.classList.toggle('dark', isDark);
    };
    apply();
    const mq = window.matchMedia('(prefers-color-scheme: dark)');
    mq.addEventListener('change', apply);
    return () => mq.removeEventListener('change', apply);
  }, [themeMode]);

  useEffect(() => {
    localStorage.setItem(LOW_DATA_KEY, String(lowDataMode));
  }, [lowDataMode]);

  // Network listeners + Service Worker messages
  useEffect(() => {
    const onOnline = () => setIsOnlineNet(true);
    const onOffline = () => setIsOnlineNet(false);
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);

    const onSwMessage = (ev: MessageEvent) => {
      if (ev.data?.type === 'OPEN_CHAT' && ev.data?.chatId) {
        setSelectedChatId(ev.data.chatId);
        setMainTab('CHATS');
      }
    };
    navigator.serviceWorker?.addEventListener('message', onSwMessage);

    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
      navigator.serviceWorker?.removeEventListener('message', onSwMessage);
    };
  }, []);

  // Auth listener + redirect result inspection
  useEffect(() => {
    let active = true;
    const hadRedirectPending = sessionStorage.getItem('connectro_redirect_pending') === '1';

    getRedirectResult(auth)
      .then((res) => {
        if (!active) return;
        if (res?.user) {
          sessionStorage.removeItem('connectro_redirect_pending');
          if (res.user.email) {
            localStorage.setItem('connectro_last_signed_in_email', res.user.email.toLowerCase());
          }
          setAuthError(null);
        } else if (hadRedirectPending && !auth.currentUser) {
          sessionStorage.removeItem('connectro_redirect_pending');
          setShowWelcome(false);
          setAuthError(
            'Your browser blocked the Google redirect session (3rd-party cookies). Please allow popups for this site and tap "Continue with Google" again, or open this link in Chrome/Safari.'
          );
        }
      })
      .catch((err: unknown) => {
        if (!active) return;
        sessionStorage.removeItem('connectro_redirect_pending');
        setShowWelcome(false);
        const code = (err as { code?: string })?.code || '';
        if (code === 'auth/unauthorized-domain') {
          setAuthError(
            `Domain "${window.location.hostname}" is not authorized in Firebase Auth. Add "${window.location.hostname}" in Firebase Console -> Authentication -> Settings -> Authorized domains.`
          );
        } else {
          setAuthError(err instanceof Error ? err.message : 'Google Sign-In failed. Please try again.');
        }
      });

    const unsub = onAuthStateChanged(auth, (user) => {
      if (!active) return;
      setFirebaseUser(user);
      setAuthReady(true);
      if (user) {
        sessionStorage.removeItem('connectro_redirect_pending');
        setAuthError(null);
        if (user.email) {
          localStorage.setItem('connectro_last_signed_in_email', user.email.toLowerCase());
        }
        const cachedMe = loadCachedUserProfile(user.uid);
        if (cachedMe) setUserProfile((prev) => prev || cachedMe);
        const cachedChats = loadCachedChats(user.uid);
        if (cachedChats.length > 0) setChats((prev) => (prev.length > 0 ? prev : cachedChats));
        const cachedMembers = loadCachedChatMembers(user.uid);
        if (Object.keys(cachedMembers).length > 0) {
          setChatMembers((prev) => (Object.keys(prev).length > 0 ? prev : cachedMembers));
        }
        const cachedUsers = loadCachedUsers(user.uid);
        if (Object.keys(cachedUsers).length > 0) {
          seedUsersMemoryCache(Object.values(cachedUsers));
          setUsersCache((prev) => ({ ...cachedUsers, ...prev }));
        }
      } else {
        setUserProfile(null);
        setChats([]);
        setCallHistory([]);
        setChatMembers({});
        setUsersCache({});
        setFeedPosts([]);
        setFeedLoading(true);
        setMyReactions({});
        setSavedItems([]);
        setShowSavedModal(false);
        setCreatePostTab(null);
        setPostDetailState(null);
        fetchedReactionPostIdsRef.current.clear();
        setProfileError(null);
        setProfileLoading(false);
        setIsAdmin(false);
        setShowAdmin(false);
        setSelectedChatId(null);
        prefetchedChatsRef.current.clear();
        lastChatSummaryRef.current = {};
        recentNotifiedMsgRef.current = {};
        chatsSeededRef.current = false;
        sessionStartedAtRef.current = Date.now();
      }
    });
    return () => {
      active = false;
      unsub();
    };
  }, []);

  // Bootstrap & observe user profile with visible error recovery (never stuck silently)
  useEffect(() => {
    if (!firebaseUser) return;
    let cancelled = false;
    setProfileLoading(true);
    setProfileError(null);

    const timeoutId = window.setTimeout(() => {
      if (!cancelled) {
        setProfileLoading(false);
        setProfileError((prev) =>
          prev ||
          'Taking longer than expected to connect to Firebase Firestore. Check your internet connection and tap Retry.'
        );
      }
    }, 12_000);

    Promise.race([
      ensureUserBootstrap(firebaseUser),
      new Promise<never>((_, reject) =>
        setTimeout(() => reject(new Error('Connection to Connectro database timed out. Please retry.')), 10_000)
      )
    ])
      .then(async () => {
        if (cancelled) return;
        const adminOk = await checkIsAdmin(firebaseUser.uid).catch(() => false);
        if (!cancelled) setIsAdmin(adminOk);
      })
      .catch((err: unknown) => {
        if (cancelled) return;
        const msg = err instanceof Error ? err.message : 'Could not load your Connectro profile.';
        setProfileError(msg);
      })
      .finally(() => {
        if (!cancelled) setProfileLoading(false);
      });

    const unsub = observeUser(
      firebaseUser.uid,
      (prof) => {
        if (cancelled) return;
        if (prof) {
          clearTimeout(timeoutId);
          setProfileError(null);
          setUserProfile(prof);
          saveCachedUserProfile(prof.uid, prof);
          setUsersCache((prev) => {
            const next = { ...prev, [prof.uid]: prof };
            saveCachedUsers(prof.uid, next);
            return next;
          });
        } else {
          setUserProfile(null);
        }
      },
      (err) => {
        if (cancelled) return;
        clearTimeout(timeoutId);
        setProfileError(err.message || 'Unable to sync profile from Firestore.');
      }
    );

    return () => {
      cancelled = true;
      clearTimeout(timeoutId);
      unsub();
    };
  }, [firebaseUser, bootstrapAttempt]);

  // Presence heartbeat + Calls listener + Chats/Stories listeners
  useEffect(() => {
    if (!userProfile || !userProfile.profileCompleted || userProfile.banned) return;
    const uid = userProfile.uid;
    const sessionId = sessionIdRef.current;

    const presenceOpts = {
      knownBanned: userProfile.banned,
      knownActiveSessionId: userProfile.activeSessionId || sessionId
    };

    updatePresence(true, sessionId, presenceOpts);
    const hb = window.setInterval(() => {
      if (!document.hidden) updatePresence(true, sessionId, presenceOpts);
    }, 600_000);

    const onVis = () => {
      updatePresence(!document.hidden, sessionId, presenceOpts);
    };
    const onUnload = () => {
      updatePresence(false, sessionId, presenceOpts);
    };
    document.addEventListener('visibilitychange', onVis);
    window.addEventListener('beforeunload', onUnload);

    callControllerRef.current?.observeIncomingCalls(uid);

    const unsubChats = observeChats(uid, async (chatList) => {
      setChats(chatList);
      saveCachedChats(uid, chatList);
      chatList.slice(0, 6).forEach((c) => {
        if (!prefetchedChatsRef.current.has(c.id)) {
          prefetchedChatsRef.current.add(c.id);
          prefetchChatMessages(c.id, uid);
        }
      });
      const memberIds = chatList.flatMap((c) => c.memberUids);
      const missing = memberIds.filter((id) => id && !usersCacheRef.current[id]);
      if (missing.length > 0) {
        const fetched = await getUsersByIds(missing);
        if (Object.keys(fetched).length > 0) {
          setUsersCache((prev) => {
            const next = { ...prev, ...fetched };
            saveCachedUsers(uid, next);
            return next;
          });
        }
      }
    });

    const unsubMembers = observeChatMembers(uid, (membersMap) => {
      setChatMembers(membersMap);
      saveCachedChatMembers(uid, membersMap);
    });
    const unsubPubStories = observePublicStories(setPublicStories);
    const unsubOwnStories = observeOwnStories(uid, setOwnStories);
    const initialMyReactions = loadCachedMyReactions(uid);
    if (Object.keys(initialMyReactions).length > 0) {
      setMyReactions((prev) => ({ ...initialMyReactions, ...prev }));
      Object.keys(initialMyReactions).forEach((pid) => fetchedReactionPostIdsRef.current.add(pid));
    }
    const unsubFeed = observePublicPosts(
      (posts) => {
        setFeedPosts(posts);
        setFeedLoading(false);
        posts.slice(0, 25).forEach((p) => {
          if ((p.reactionsCount || 0) <= 0) return;
          if (fetchedReactionPostIdsRef.current.has(p.id)) return;
          fetchedReactionPostIdsRef.current.add(p.id);
          getMyPostReaction(p.id, uid)
            .then((rx) => {
              if (!rx) return;
              setMyReactions((prev) => {
                if (prev[p.id] === rx) return prev;
                const next = { ...prev, [p.id]: rx };
                saveCachedMyReactions(uid, next);
                return next;
              });
            })
            .catch(() => {
              fetchedReactionPostIdsRef.current.delete(p.id);
            });
        });
      },
      () => setFeedLoading(false)
    );
    const unsubSaved = observeSavedMessages(uid, setSavedItems);
    const unsubCallHistory = observeCallHistory(uid, async (calls) => {
      setCallHistory(calls);
      const callPeerIds = calls.flatMap((c) => c.memberUids).filter((id) => id && id !== uid);
      const missing = callPeerIds.filter((id) => !usersCacheRef.current[id]);
      if (missing.length > 0) {
        const fetched = await getUsersByIds(missing);
        if (Object.keys(fetched).length > 0) {
          setUsersCache((prev) => {
            const next = { ...prev, ...fetched };
            saveCachedUsers(uid, next);
            return next;
          });
        }
      }
    });
    loadFollowedPrivateStories(uid).then(setFollowedStories).catch(() => {});

    return () => {
      clearInterval(hb);
      document.removeEventListener('visibilitychange', onVis);
      window.removeEventListener('beforeunload', onUnload);
      updatePresence(false, sessionId, presenceOpts);
      callControllerRef.current?.stopObservingIncoming();
      unsubChats();
      unsubMembers();
      unsubPubStories();
      unsubOwnStories();
      unsubFeed();
      unsubSaved();
      unsubCallHistory();
    };
  }, [userProfile?.uid, userProfile?.profileCompleted, userProfile?.banned]);

  // Real-time Browser OR In-App Toast notification (strictly 1 notification per new message)
  useEffect(() => {
    if (!userProfile || chats.length === 0) return;

    if (!chatsSeededRef.current) {
      for (const chat of chats) {
        const msgTime = tsToMillis(chat.lastMessageAt) || tsToMillis(chat.updatedAt);
        lastChatSummaryRef.current[chat.id] = `${msgTime}_${chat.lastMessageSenderId}_${chat.lastMessageText}`;
      }
      chatsSeededRef.current = true;
      return;
    }

    for (const chat of chats) {
      const msgTime = tsToMillis(chat.lastMessageAt) || tsToMillis(chat.updatedAt);
      const senderId = chat.lastMessageSenderId || '';
      const text = chat.lastMessageText || '';
      const key = `${msgTime}_${senderId}_${text}`;
      const prev = lastChatSummaryRef.current[chat.id];
      lastChatSummaryRef.current[chat.id] = key;

      const isBrandNewChatAfterSession = !prev && msgTime >= sessionStartedAtRef.current - 5_000;
      if (!prev && !isBrandNewChatAfterSession) continue;
      if (prev === key) continue;
      if (!senderId || senderId === userProfile.uid || !text) continue;
      if (chat.id === selectedChatId && !document.hidden) continue;

      const sig = `${senderId}::${text}`;
      const recent = recentNotifiedMsgRef.current[chat.id];
      if (recent && recent.sig === sig && Math.abs(msgTime - recent.msgTime) <= 8_000) {
        continue;
      }
      recentNotifiedMsgRef.current[chat.id] = { sig, msgTime };

      if (chatMembers[chat.id]?.muted) continue;

      const senderProfile = usersCache[senderId];
      const senderName = senderProfile?.displayName || 'New message';
      const title = chat.type === 'GROUP' ? `${chat.title}: ${senderName}` : senderName;
      const body = text;
      const senderAvatarRaw = senderProfile?.avatarData || '';
      const senderAvatarUrl =
        senderAvatarRaw && (senderAvatarRaw.startsWith('http') || senderAvatarRaw.startsWith('data:'))
          ? senderAvatarRaw
          : senderAvatarRaw
          ? `data:image/jpeg;base64,${senderAvatarRaw}`
          : '/assets/img_connectro_icon_fg.jpg';

      playReceiveChime();

      if (document.hidden) {
        if (typeof Notification !== 'undefined' && Notification.permission === 'granted') {
          const opts: NotificationOptions & { renotify?: boolean } = {
            body,
            icon: senderAvatarUrl,
            tag: `chat_${chat.id}`,
            renotify: false,
            data: { chatId: chat.id }
          };
          if (navigator.serviceWorker?.ready) {
            navigator.serviceWorker.ready
              .then((reg) => reg.showNotification(title, opts))
              .catch(() => {
                try {
                  new Notification(title, opts);
                } catch {}
              });
          } else {
            try {
              new Notification(title, opts);
            } catch {}
          }
        }
      } else {
        setToastMsg({
          title,
          body,
          chatId: chat.id,
          avatarData: senderAvatarRaw,
          senderName
        });
        setTimeout(() => setToastMsg((cur) => (cur?.chatId === chat.id ? null : cur)), 4500);
      }
    }
  }, [chats, chatMembers, selectedChatId, userProfile, usersCache]);

  const allStories = useMemo(() => {
    const map = new Map<string, Story>();
    [...ownStories, ...followedStories, ...publicStories].forEach((s) => map.set(s.id, s));
    return Array.from(map.values()).sort((a, b) => tsToMillis(b.createdAt) - tsToMillis(a.createdAt));
  }, [ownStories, followedStories, publicStories]);

  const incomingRequests = useMemo(() => {
    if (!userProfile) return [];
    return chats.filter((c) => isIncomingRequestFor(c, userProfile.uid));
  }, [chats, userProfile]);

  const inboxChats = useMemo(() => {
    if (!userProfile) return chats;
    return chats.filter((c) => !isIncomingRequestFor(c, userProfile.uid));
  }, [chats, userProfile]);

  const activeFilterTab =
    incomingRequests.length === 0 && chatFilterTab === 'REQUESTS' ? 'ALL' : chatFilterTab;

  const filteredChats = useMemo(() => {
    const source = activeFilterTab === 'REQUESTS' ? incomingRequests : inboxChats;
    const q = chatSearch.trim().toLowerCase();
    const matched = !q
      ? source
      : source.filter((c) => {
          if (c.type === 'GROUP') return c.title.toLowerCase().includes(q);
          const peerUid = c.memberUids.find((u) => u !== userProfile?.uid) || '';
          const peer = usersCache[peerUid];
          const nick = c.nicknames?.[peerUid] || '';
          return (
            (peer?.displayName || '').toLowerCase().includes(q) ||
            (peer?.username || '').toLowerCase().includes(q) ||
            nick.toLowerCase().includes(q) ||
            (c.lastMessageText || '').toLowerCase().includes(q)
          );
        });
    return [...matched].sort((a, b) => {
      const pa = Boolean(chatMembers[a.id]?.pinned);
      const pb = Boolean(chatMembers[b.id]?.pinned);
      if (pa !== pb) return pa ? -1 : 1;
      if (pa && pb) {
        const pta = tsToMillis(chatMembers[a.id]?.pinnedAt) || tsToMillis(a.lastMessageAt) || tsToMillis(a.updatedAt);
        const ptb = tsToMillis(chatMembers[b.id]?.pinnedAt) || tsToMillis(b.lastMessageAt) || tsToMillis(b.updatedAt);
        return ptb - pta;
      }
      const ta = tsToMillis(a.lastMessageAt) || tsToMillis(a.updatedAt) || tsToMillis(a.createdAt);
      const tb = tsToMillis(b.lastMessageAt) || tsToMillis(b.updatedAt) || tsToMillis(b.createdAt);
      return tb - ta;
    });
  }, [activeFilterTab, incomingRequests, inboxChats, chatSearch, userProfile?.uid, usersCache, chatMembers]);

  const totalUnread = useMemo(
    () => Object.values(chatMembers).reduce((acc, m) => acc + (m.unreadCount || 0), 0),
    [chatMembers]
  );

  const savedIds = useMemo(
    () => new Set(savedItems.map((s) => s.id)),
    [savedItems]
  );

  const showFeedToast = (msg: string) => {
    setFeedToast(msg);
    if (feedToastTimerRef.current) window.clearTimeout(feedToastTimerRef.current);
    feedToastTimerRef.current = window.setTimeout(() => setFeedToast(null), 2600);
  };

  const handleReactPost = async (
    post: FeedPost,
    type: PostReactionType,
    forceSet: boolean
  ) => {
    if (!userProfile) return;
    const prevReaction = myReactions[post.id] || null;
    const nextReaction: PostReactionType | null =
      prevReaction === type && !forceSet ? null : type;

    // Optimistic update for snappy zero-lag reaction feedback
    setMyReactions((prev) => {
      const copy = { ...prev };
      if (nextReaction) copy[post.id] = nextReaction;
      else delete copy[post.id];
      return copy;
    });
    setFeedPosts((prev) =>
      prev.map((p) => {
        if (p.id !== post.id) return p;
        const counts = { ...(p.reactionCounts || {}) };
        if (prevReaction) {
          counts[prevReaction] = Math.max(0, (counts[prevReaction] || 0) - 1);
          if (counts[prevReaction] === 0) delete counts[prevReaction];
        }
        if (nextReaction) {
          counts[nextReaction] = (counts[nextReaction] || 0) + 1;
        }
        const total = Object.values(counts).reduce((a, b) => a + b, 0);
        return { ...p, reactionCounts: counts, reactionsCount: total };
      })
    );

    try {
      const applied = await toggleOrSetPostReaction(post, userProfile, type, forceSet);
      setMyReactions((prev) => {
        const copy = { ...prev };
        if (applied) copy[post.id] = applied;
        else delete copy[post.id];
        saveCachedMyReactions(userProfile.uid, copy);
        return copy;
      });
    } catch {
      // Roll back reaction state on failure
      setMyReactions((prev) => {
        const copy = { ...prev };
        if (prevReaction) copy[post.id] = prevReaction;
        else delete copy[post.id];
        saveCachedMyReactions(userProfile.uid, copy);
        return copy;
      });
      showFeedToast('Could not update reaction');
    }
  };

  const handleSharePost = async (post: FeedPost) => {
    const shareText = `${post.authorName}: ${post.text || 'Shared a post on Connectro'}`;
    try {
      await incrementPostShareCount(post.id);
    } catch {}
    if (navigator.share) {
      try {
        await navigator.share({ title: `${post.authorName} on Connectro`, text: shareText });
        return;
      } catch {
        // User cancelled or share failed; fall through only if clipboard wanted
      }
    }
    try {
      await navigator.clipboard.writeText(shareText);
      showFeedToast('Post link text copied');
    } catch {
      showFeedToast('Shared!');
    }
  };

  const handleToggleSavePost = async (post: FeedPost) => {
    if (!userProfile) return;
    try {
      const nowSaved = await togglePostBookmark(post);
      showFeedToast(nowSaved ? 'Saved to your profile' : 'Removed from Saved');
    } catch {
      showFeedToast('Could not update Saved items');
    }
  };

  const handleDeletePost = async (post: FeedPost) => {
    try {
      await deleteFeedPost(post.id);
      setPostDetailState((cur) => (cur?.postId === post.id ? null : cur));
      showFeedToast('Post deleted');
    } catch {
      showFeedToast('Could not delete post');
    }
  };

  if (!authReady) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-[var(--bg-app)]">
        <LoadingSpinner label="Starting Connectro..." />
      </div>
    );
  }

  if (!firebaseUser) {
    return showWelcome ? (
      <WelcomeScreen onGetStarted={() => setShowWelcome(false)} />
    ) : (
      <GoogleSignInScreen
        onBack={() => setShowWelcome(true)}
        externalError={authError}
        onClearExternalError={() => setAuthError(null)}
      />
    );
  }

  if (!userProfile) {
    if (profileError && !profileLoading) {
      return (
        <div className="min-h-screen flex items-center justify-center p-5 bg-[var(--bg-app)]">
          <div className="max-w-md w-full bg-[var(--bg-surface)] border border-[var(--border-subtle)] rounded-3xl p-6 sm:p-7 shadow-xl space-y-4 text-center">
            <h2 className="text-xl font-bold">Could Not Load Profile</h2>
            <p className="text-xs sm:text-sm text-[var(--text-secondary)]">
              Signed in as <span className="font-semibold text-[var(--text-primary)]">{firebaseUser.email}</span>, but Firestore could not load your profile.
            </p>
            <div className="p-3 rounded-xl bg-red-500/12 border border-red-500/30 text-red-600 dark:text-red-300 text-xs text-left break-words">
              {profileError}
            </div>
            <div className="flex gap-2.5 pt-1">
              <button
                type="button"
                onClick={() => setBootstrapAttempt((n) => n + 1)}
                className="flex-1 py-2.5 rounded-xl bg-[#1E6FFF] hover:bg-[#1558D6] text-white text-sm font-semibold flex items-center justify-center gap-1.5 cursor-pointer"
              >
                <RefreshCw size={15} />
                <span>Retry</span>
              </button>
              <button
                type="button"
                onClick={() => signOut(auth)}
                className="flex-1 py-2.5 rounded-xl border border-[var(--border-subtle)] text-sm font-semibold cursor-pointer"
              >
                Sign Out
              </button>
            </div>
          </div>
        </div>
      );
    }

    return (
      <div className="min-h-screen flex flex-col items-center justify-center bg-[var(--bg-app)] gap-4 p-5">
        <LoadingSpinner label="Loading your Connectro profile..." />
        <button
          type="button"
          onClick={() => signOut(auth)}
          className="text-xs font-semibold text-[var(--text-secondary)] underline cursor-pointer"
        >
          Cancel &amp; Sign Out
        </button>
      </div>
    );
  }

  if (userProfile.banned) {
    return <BannedScreen />;
  }

  if (!userProfile.profileCompleted) {
    return (
      <div className="min-h-screen bg-[var(--bg-app)] flex items-center justify-center p-4 sm:p-6">
        <div className="w-full max-w-lg bg-[var(--bg-surface)] border border-[var(--border-subtle)] rounded-3xl p-6 sm:p-8 shadow-xl space-y-5">
          <div>
            <h1 className="text-2xl font-bold">Complete Your Profile</h1>
            <p className="text-xs sm:text-sm text-[var(--text-secondary)] mt-1">
              Claim your unique @username and set your Connectro profile details.
            </p>
          </div>
          <ProfileSetupForm
            user={userProfile}
            isEditing={false}
            onSaved={() => {}}
          />
        </div>
      </div>
    );
  }

  if (showAdmin && isAdmin) {
    return <AdminPane onBack={() => setShowAdmin(false)} />;
  }

  return (
    <div className="h-screen w-screen overflow-hidden flex flex-col md:flex-row liquid-backdrop">
      {/* Desktop Navigation Rail */}
      <aside className="hidden md:flex flex-col items-center w-20 py-5 liquid-glass-strong border-r border-[var(--border-subtle)] justify-between shrink-0 z-10">
        <div className="flex flex-col items-center gap-6">
          <img
            src="/assets/img_connectro_icon_fg.jpg"
            alt="Connectro"
            className="w-11 h-11 rounded-2xl object-cover shadow-md ring-1 ring-white/25"
          />

          <nav className="flex flex-col gap-3">
            <button
              type="button"
              onClick={() => setMainTab('FEED')}
              className={`w-12 h-12 rounded-2xl flex items-center justify-center cursor-pointer ${
                mainTab === 'FEED'
                  ? 'bg-[#1E6FFF] text-white shadow-lg shadow-blue-600/25'
                  : 'liquid-glass-icon text-[var(--text-secondary)]'
              }`}
              title="Home Feed"
            >
              <Home size={22} />
            </button>

            <button
              type="button"
              onClick={() => setMainTab('CHATS')}
              className={`relative w-12 h-12 rounded-2xl flex items-center justify-center cursor-pointer ${
                mainTab === 'CHATS'
                  ? 'bg-[#1E6FFF] text-white shadow-lg shadow-blue-600/25'
                  : 'liquid-glass-icon text-[var(--text-secondary)]'
              }`}
              title="Chats"
            >
              <MessageSquare size={22} />
              {totalUnread > 0 && (
                <span className="absolute -top-1 -right-1 min-w-5 h-5 px-1 rounded-full bg-red-500 text-white text-[10px] font-bold flex items-center justify-center">
                  {totalUnread > 99 ? '99+' : totalUnread}
                </span>
              )}
            </button>

            <button
              type="button"
              onClick={() => setMainTab('PEOPLE')}
              className={`w-12 h-12 rounded-2xl flex items-center justify-center cursor-pointer ${
                mainTab === 'PEOPLE'
                  ? 'bg-[#1E6FFF] text-white shadow-lg shadow-blue-600/25'
                  : 'liquid-glass-icon text-[var(--text-secondary)]'
              }`}
              title="People & Activity"
            >
              <Users size={22} />
            </button>

            <button
              type="button"
              onClick={() => setMainTab('SETTINGS')}
              className={`w-12 h-12 rounded-2xl flex items-center justify-center cursor-pointer ${
                mainTab === 'SETTINGS'
                  ? 'bg-[#1E6FFF] text-white shadow-lg shadow-blue-600/25'
                  : 'liquid-glass-icon text-[var(--text-secondary)]'
              }`}
              title="Profile & Settings"
            >
              <Settings size={22} />
            </button>
          </nav>
        </div>

        <AvatarView
          avatarData={userProfile.avatarData}
          displayName={userProfile.displayName}
          size="sm"
          isOnline
          onClick={() => setMainTab('SETTINGS')}
        />
      </aside>

      {/* Main Content Area */}
      <main className="flex-1 flex min-w-0 min-h-0 relative">
        {mainTab === 'FEED' ? (
          <div key="tab-feed" className="flex-1 h-full min-w-0 animate-liquid-fade">
            <FeedPane
              currentUser={userProfile}
              isAdmin={isAdmin}
              posts={feedPosts}
              loading={feedLoading}
              stories={allStories}
              myReactions={myReactions}
              savedIds={savedIds}
              draftRevision={draftRevision}
              onCreateStory={() => setShowCreateStory(true)}
              onOpenStoryGroup={(uid) => setViewingStoryOwnerUid(uid)}
              onOpenSearch={() => setMainTab('PEOPLE')}
              onOpenSettings={() => setMainTab('SETTINGS')}
              onOpenCreatePost={(tab) => setCreatePostTab(tab)}
              onOpenPostDetail={(postId, focusComment) =>
                setPostDetailState({ postId, focusComment })
              }
              onOpenUserProfile={(uid) => setViewingProfileUid(uid)}
              onReact={handleReactPost}
              onShare={handleSharePost}
              onToggleSave={handleToggleSavePost}
              onDeletePost={handleDeletePost}
            />
          </div>
        ) : mainTab === 'CHATS' ? (
          <>
            {/* Chats Sidebar (Full width on mobile when no chat selected, left 360px column on desktop) */}
            <section
              className={`${
                selectedChatId ? 'hidden md:flex' : 'flex'
              } flex-col w-full md:w-[360px] lg:w-[390px] border-r border-[var(--border-subtle)] liquid-glass shrink-0 h-full animate-liquid-fade`}
            >
              <div className="px-4 pt-4 pb-3 flex items-center justify-between border-b border-[var(--border-subtle)] liquid-glass-strong z-10">
                <div className="flex items-center gap-2.5">
                  <img
                    src="/assets/img_connectro_icon_fg.jpg"
                    alt="Connectro"
                    className="w-8 h-8 rounded-xl md:hidden object-cover ring-1 ring-white/25"
                  />
                  <h1 className="text-xl font-extrabold tracking-tight">Chats</h1>
                  {!isOnlineNet && (
                    <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-amber-500/15 text-amber-600 text-[10px] font-bold">
                      <CloudOff size={11} />
                      Offline
                    </span>
                  )}
                </div>

                <div className="flex items-center gap-1.5">
                  <button
                    type="button"
                    onClick={() => setShowNewGroup(true)}
                    className="w-9 h-9 rounded-full liquid-glass-icon text-[#1E6FFF] flex items-center justify-center cursor-pointer"
                    title="New Group Chat"
                  >
                    <Plus size={19} />
                  </button>
                </div>
              </div>

              <div className="px-4 py-2.5">
                <div className="relative">
                  <Search size={15} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-[var(--text-secondary)]" />
                  <input
                    type="text"
                    value={chatSearch}
                    onChange={(e) => setChatSearch(e.target.value)}
                    placeholder="Search chats..."
                    className="w-full pl-9 pr-4 py-2 rounded-full bg-[var(--bg-surface-variant)]/60 text-sm focus:outline-none focus:ring-2 focus:ring-[#1E6FFF]"
                  />
                </div>
              </div>

              <StoriesTray
                currentUser={userProfile}
                stories={allStories}
                onCreateStory={() => setShowCreateStory(true)}
                onOpenStoryGroup={(uid) => setViewingStoryOwnerUid(uid)}
              />

              {incomingRequests.length > 0 && (
                <div className="px-4 py-2 flex items-center gap-2 border-b border-[var(--border-subtle)]/50">
                  <button
                    type="button"
                    onClick={() => setChatFilterTab('ALL')}
                    className={`px-3 py-1 rounded-full text-xs font-semibold cursor-pointer transition ${
                      activeFilterTab === 'ALL'
                        ? 'bg-[#1E6FFF] text-white'
                        : 'bg-[var(--bg-surface-variant)] text-[var(--text-secondary)]'
                    }`}
                  >
                    Chats ({inboxChats.length})
                  </button>
                  <button
                    type="button"
                    onClick={() => setChatFilterTab('REQUESTS')}
                    className={`px-3 py-1 rounded-full text-xs font-semibold cursor-pointer transition ${
                      activeFilterTab === 'REQUESTS'
                        ? 'bg-[#1E6FFF] text-white'
                        : 'bg-[var(--bg-surface-variant)] text-[var(--text-secondary)]'
                    }`}
                  >
                    Requests ({incomingRequests.length})
                  </button>
                </div>
              )}

              <div className="flex-1 overflow-y-auto px-2.5 py-2 space-y-1.5">
                {filteredChats.length === 0 ? (
                  <div className="p-8 text-center space-y-3">
                    <img
                      src="/assets/img_empty_chats.jpg"
                      alt="No chats"
                      className="w-36 h-36 mx-auto rounded-3xl object-cover opacity-90"
                    />
                    <div className="font-bold text-sm">
                      {activeFilterTab === 'REQUESTS' ? 'No message requests' : 'No conversations yet'}
                    </div>
                    <p className="text-xs text-[var(--text-secondary)]">
                      {activeFilterTab === 'REQUESTS'
                        ? 'Incoming message requests will appear here.'
                        : 'Go to People to discover friends and start messaging.'}
                    </p>
                    {activeFilterTab !== 'REQUESTS' && (
                      <button
                        type="button"
                        onClick={() => setMainTab('PEOPLE')}
                        className="px-4 py-2 rounded-full bg-[#1E6FFF] text-white text-xs font-semibold cursor-pointer"
                      >
                        Find People
                      </button>
                    )}
                  </div>
                ) : (
                  filteredChats.map((chat) => {
                    const isGroup = chat.type === 'GROUP';
                    const peerUid = chat.memberUids.find((u) => u !== userProfile.uid) || '';
                    const peer = usersCache[peerUid];
                    const nick = peerUid ? chat.nicknames?.[peerUid]?.trim() : '';
                    const title = isGroup
                      ? chat.title || 'Group Chat'
                      : nick || peer?.displayName || (peer?.username ? `@${peer.username}` : '');
                    const memberInfo = chatMembers[chat.id];
                    const unread = memberInfo?.unreadCount || 0;
                    const isPinned = Boolean(memberInfo?.pinned);
                    const isMuted = Boolean(memberInfo?.muted);
                    const typingOthers = (chat.typingUids || []).filter((u) => u !== userProfile.uid);
                    const selected = selectedChatId === chat.id;
                    const isIncomingReq = isIncomingRequestFor(chat, userProfile.uid);
                    const isOutgoingReq = isOutgoingRequestFrom(chat, userProfile.uid);

                    return (
                      <div
                        key={chat.id}
                        onClick={() => setSelectedChatId(chat.id)}
                        className={`w-full px-3 py-2.5 rounded-2xl flex flex-col gap-2 text-left transition cursor-pointer liquid-glass group ${
                          selected
                            ? 'ring-2 ring-[#1E6FFF]/60 bg-[#1E6FFF]/10'
                            : isPinned
                            ? 'ring-1 ring-[#1E6FFF]/35 hover:border-[#1E6FFF]/50'
                            : 'hover:border-[#1E6FFF]/40'
                        }`}
                      >
                        <div className="flex items-center gap-3">
                          <AvatarView
                            avatarData={isGroup ? '' : peer?.avatarData}
                            displayName={title || 'U'}
                            size="md"
                            isOnline={!isGroup && !isIncomingReq && isActuallyOnline(peer, nowMs)}
                          />
                          <div className="flex-1 min-w-0">
                            <div className="flex items-start justify-between gap-2">
                              {title ? (
                                <NameWithBadge
                                  name={title}
                                  verified={!isGroup && peer?.verified}
                                  className="font-bold text-sm"
                                  badgeSize={13}
                                />
                              ) : (
                                <span className="inline-block w-28 h-3.5 rounded bg-[var(--bg-surface-variant)]" />
                              )}
                              <div className="flex items-center gap-1 shrink-0 mt-0.5">
                                {isMuted && <BellOff size={11} className="text-amber-500" />}
                                {isPinned && <Pin size={11} className="text-[#1E6FFF]" />}
                                <span className="text-[11px] text-[var(--text-secondary)]">
                                  {formatTimestamp(chat.lastMessageAt || chat.updatedAt)}
                                </span>
                              </div>
                            </div>
                            <div className="flex items-center justify-between gap-2 mt-0.5">
                              <span
                                className={`text-xs truncate flex items-center gap-1 min-w-0 ${
                                  typingOthers.length > 0 || isIncomingReq
                                    ? 'text-[#1E6FFF] font-semibold'
                                    : unread > 0
                                    ? 'text-[var(--text-primary)] font-semibold'
                                    : 'text-[var(--text-secondary)]'
                                }`}
                              >
                                {typingOthers.length > 0 ? (
                                  'typing...'
                                ) : isIncomingReq ? (
                                  `Message request • ${chat.lastMessageText || 'Tap to review'}`
                                ) : isOutgoingReq ? (
                                  `Request pending • ${chat.lastMessageText || 'Waiting for reply'}`
                                ) : chat.lastMessageType === 'CALL' ? (
                                  <>
                                    {chat.lastMessageText.toLowerCase().includes('video') ? (
                                      <Video size={12} className="text-[#1E6FFF] shrink-0" />
                                    ) : (
                                      <Phone size={12} className="text-[#1E6FFF] shrink-0" />
                                    )}
                                    <span className="truncate">{chat.lastMessageText || 'Call'}</span>
                                  </>
                                ) : (
                                  chat.lastMessageText || 'Say hello!'
                                )}
                              </span>
                              <div className="flex items-center gap-1 shrink-0">
                                {!isIncomingReq && (
                                  <button
                                    type="button"
                                    title={isPinned ? 'Unpin chat' : 'Pin chat to top'}
                                    aria-label={isPinned ? 'Unpin chat' : 'Pin chat'}
                                    onClick={(e) => {
                                      e.stopPropagation();
                                      void setChatPinned(chat.id, chat.memberUids, !isPinned);
                                    }}
                                    className={`w-6 h-6 rounded-full flex items-center justify-center transition cursor-pointer ${
                                      isPinned
                                        ? 'text-[#1E6FFF] bg-[#1E6FFF]/12 opacity-100'
                                        : 'text-[var(--text-secondary)] hover:bg-[var(--bg-surface-variant)] opacity-0 group-hover:opacity-100'
                                    }`}
                                  >
                                    {isPinned ? <PinOff size={12} /> : <Pin size={12} />}
                                  </button>
                                )}
                                {unread > 0 && (
                                  <span className="min-w-5 h-5 px-1.5 rounded-full bg-[#1E6FFF] text-white text-[10px] font-bold flex items-center justify-center shrink-0">
                                    {unread}
                                  </span>
                                )}
                              </div>
                            </div>
                          </div>
                        </div>

                        {isIncomingReq && (
                          <div className="flex items-center gap-2 pt-1">
                            <button
                              type="button"
                              onClick={(e) => {
                                e.stopPropagation();
                                declineMessageRequest(chat.id);
                              }}
                              className="flex-1 py-1.5 rounded-xl border border-[var(--border-subtle)] text-xs font-semibold hover:bg-red-500/10 hover:text-red-500 cursor-pointer"
                            >
                              Decline
                            </button>
                            <button
                              type="button"
                              onClick={(e) => {
                                e.stopPropagation();
                                acceptMessageRequest(chat);
                              }}
                              className="flex-1 py-1.5 rounded-xl bg-[#1E6FFF] text-white text-xs font-semibold hover:bg-[#1558D6] cursor-pointer"
                            >
                              Accept
                            </button>
                          </div>
                        )}
                      </div>
                    );
                  })
                )}
              </div>
            </section>

            {/* Active Chat Detail */}
            <section className={`${selectedChatId ? 'flex' : 'hidden md:flex'} flex-1 flex-col h-full min-w-0`}>
              {selectedChatId ? (
                <ChatDetailPane
                  chatId={selectedChatId}
                  currentUser={userProfile}
                  usersCache={usersCache}
                  chats={chats}
                  chatMember={chatMembers[selectedChatId]}
                  callHistory={callHistory}
                  unreadCount={chatMembers[selectedChatId]?.unreadCount ?? 0}
                  sessionId={sessionIdRef.current}
                  lowDataMode={lowDataMode}
                  isOnlineNet={isOnlineNet}
                  onBack={() => setSelectedChatId(null)}
                  onPeerUpdated={(u) => {
                    setUsersCache((prev) => {
                      const next = { ...prev, [u.uid]: u };
                      saveCachedUsers(userProfile.uid, next);
                      return next;
                    });
                  }}
                  onOpenUserProfile={(uid) => setViewingProfileUid(uid)}
                  allStories={allStories}
                  onOpenStoryGroup={(uid) => setViewingStoryOwnerUid(uid)}
                  onStartCall={(target, cId, isVideo = false) =>
                    callControllerRef.current?.startOutgoingCall(userProfile, target, cId, isVideo)
                  }
                />
              ) : (
                <div className="flex-1 flex flex-col items-center justify-center p-8 text-center text-[var(--text-secondary)] space-y-3">
                  <img
                    src="/assets/img_connectro_icon_fg.jpg"
                    alt="Connectro"
                    className="w-16 h-16 rounded-3xl object-cover opacity-90 shadow-lg"
                  />
                  <h2 className="text-xl font-bold text-[var(--text-primary)]">Connectro Web</h2>
                  <p className="text-sm max-w-sm">
                    Select a conversation on the left to message, send HD photos &amp; voice notes, or start a live WebRTC voice call.
                  </p>
                </div>
              )}
            </section>
          </>
        ) : mainTab === 'PEOPLE' ? (
          <div key="tab-people" className="flex-1 h-full animate-liquid-fade">
            <PeoplePane
              currentUser={userProfile}
              callHistory={callHistory}
              usersCache={usersCache}
              onStartCall={(target, cId, isVideo = false) =>
                callControllerRef.current?.startOutgoingCall(userProfile, target, cId, isVideo)
              }
              onOpenUserProfile={(uid) => setViewingProfileUid(uid)}
              onOpenChat={(cid) => {
                setSelectedChatId(cid);
                setMainTab('CHATS');
              }}
            />
          </div>
        ) : (
          <div key="tab-settings" className="flex-1 h-full animate-liquid-fade">
            <SettingsAndProfilePane
              currentUser={userProfile}
              isAdmin={isAdmin}
              themeMode={themeMode}
              onChangeTheme={setThemeMode}
              lowDataMode={lowDataMode}
              onToggleLowData={setLowDataMode}
              callHistory={callHistory}
              usersCache={usersCache}
              savedCount={savedItems.length}
              onStartCall={(target, cId, isVideo = false) =>
                callControllerRef.current?.startOutgoingCall(userProfile, target, cId, isVideo)
              }
              onOpenChat={(cid) => {
                setSelectedChatId(cid);
                setMainTab('CHATS');
              }}
              onOpenSaved={() => setShowSavedModal(true)}
              onOpenMyProfile={() => setViewingProfileUid(userProfile.uid)}
              onOpenAdmin={() => setShowAdmin(true)}
            />
          </div>
        )}
      </main>

      {/* Mobile Bottom Navigation (Messenger Floating Liquid Glass Dock) */}
      {!(mainTab === 'CHATS' && selectedChatId) && (
        <div className="md:hidden fixed bottom-3 inset-x-4 z-30">
          <nav className="h-16 rounded-3xl liquid-glass-strong px-2 flex items-center justify-around">
            <button
              type="button"
              onClick={() => setMainTab('FEED')}
              className={`px-3.5 py-1.5 rounded-2xl flex flex-col items-center gap-0.5 text-xs font-semibold cursor-pointer transition ${
                mainTab === 'FEED' ? 'bg-[#1E6FFF]/14 text-[#1E6FFF]' : 'text-[var(--text-secondary)]'
              }`}
            >
              <Home size={20} />
              <span>Home</span>
            </button>
            <button
              type="button"
              onClick={() => setMainTab('CHATS')}
              className={`relative px-3.5 py-1.5 rounded-2xl flex flex-col items-center gap-0.5 text-xs font-semibold cursor-pointer transition ${
                mainTab === 'CHATS' ? 'bg-[#1E6FFF]/14 text-[#1E6FFF]' : 'text-[var(--text-secondary)]'
              }`}
            >
              <MessageSquare size={20} />
              <span>Chats</span>
              {totalUnread > 0 && (
                <span className="absolute -top-0.5 right-0.5 min-w-4 h-4 px-1 rounded-full bg-red-500 text-white text-[9px] font-bold flex items-center justify-center">
                  {totalUnread}
                </span>
              )}
            </button>
            <button
              type="button"
              onClick={() => setMainTab('PEOPLE')}
              className={`px-3.5 py-1.5 rounded-2xl flex flex-col items-center gap-0.5 text-xs font-semibold cursor-pointer transition ${
                mainTab === 'PEOPLE' ? 'bg-[#1E6FFF]/14 text-[#1E6FFF]' : 'text-[var(--text-secondary)]'
              }`}
            >
              <Users size={20} />
              <span>People</span>
            </button>
            <button
              type="button"
              onClick={() => setMainTab('SETTINGS')}
              className={`px-3.5 py-1.5 rounded-2xl flex flex-col items-center gap-0.5 text-xs font-semibold cursor-pointer transition ${
                mainTab === 'SETTINGS' ? 'bg-[#1E6FFF]/14 text-[#1E6FFF]' : 'text-[var(--text-secondary)]'
              }`}
            >
              <Settings size={20} />
              <span>Profile</span>
            </button>
          </nav>
        </div>
      )}

      {/* Heads-up In-App Toast Notification (with sender's profile picture) */}
      {toastMsg && (
        <button
          type="button"
          onClick={() => {
            setSelectedChatId(toastMsg.chatId);
            setMainTab('CHATS');
            setToastMsg(null);
          }}
          className="fixed top-4 right-4 z-40 max-w-xs w-full p-3 rounded-2xl bg-[#0F172A]/95 backdrop-blur-xl text-white border border-white/15 shadow-2xl flex items-center gap-3 text-left cursor-pointer animate-liquid-pop"
        >
          {toastMsg.avatarData ? (
            <AvatarView
              avatarData={toastMsg.avatarData}
              displayName={toastMsg.senderName || toastMsg.title}
              size="sm"
            />
          ) : (
            <div className="w-9 h-9 rounded-full bg-[#1E6FFF] flex items-center justify-center shrink-0">
              <Bell size={17} />
            </div>
          )}
          <div className="min-w-0 flex-1">
            <div className="text-xs font-bold truncate">{toastMsg.title}</div>
            <div className="text-xs text-white/80 truncate">{toastMsg.body}</div>
          </div>
        </button>
      )}

      {/* User Profile Modal */}
      {viewingProfileUid && (
        <UserProfileModal
          targetUid={viewingProfileUid}
          currentUser={userProfile}
          isAdmin={isAdmin}
          allStories={allStories}
          myReactions={myReactions}
          savedIds={savedIds}
          onClose={() => setViewingProfileUid(null)}
          onOpenChat={(cid) => {
            setSelectedChatId(cid);
            setMainTab('CHATS');
          }}
          onStartCall={(target, isVideo = false) =>
            callControllerRef.current?.startOutgoingCall(userProfile, target, '', isVideo)
          }
          onOpenStoryGroup={(uid) => setViewingStoryOwnerUid(uid)}
          onOpenPostDetail={(postId, focusComment) =>
            setPostDetailState({ postId, focusComment })
          }
          onOpenSaved={() => setShowSavedModal(true)}
          onReact={handleReactPost}
          onShare={handleSharePost}
          onToggleSave={handleToggleSavePost}
          onDeletePost={handleDeletePost}
        />
      )}

      {/* Create Post Studio Modal */}
      {createPostTab !== null && (
        <CreatePostModal
          currentUser={userProfile}
          initialTab={createPostTab}
          onClose={(savedDraft) => {
            setCreatePostTab(null);
            setDraftRevision((n) => n + 1);
            if (savedDraft) showFeedToast('Draft saved');
          }}
          onPublished={() => {
            setCreatePostTab(null);
            setDraftRevision((n) => n + 1);
            showFeedToast('Post published!');
          }}
        />
      )}

      {/* Full Post Detail & Comments Modal */}
      {postDetailState && (() => {
        const detailPost = feedPosts.find((p) => p.id === postDetailState.postId);
        const authorHasStory = detailPost
          ? allStories.some((s) => s.userId === detailPost.authorUid)
          : false;
        return (
          <PostDetailModal
            postId={postDetailState.postId}
            currentUser={userProfile}
            isAdmin={isAdmin}
            myReaction={myReactions[postDetailState.postId] || null}
            isSaved={savedIds.has(postBookmarkIdFor(postDetailState.postId))}
            hasActiveStory={authorHasStory}
            focusCommentOnOpen={postDetailState.focusComment}
            onBack={() => setPostDetailState(null)}
            onReact={handleReactPost}
            onShare={handleSharePost}
            onToggleSave={handleToggleSavePost}
            onDeletePost={handleDeletePost}
            onOpenUserProfile={(uid) => setViewingProfileUid(uid)}
            onOpenAuthorStory={(uid) => setViewingStoryOwnerUid(uid)}
          />
        );
      })()}

      {/* Universal Saved Items Modal */}
      {showSavedModal && (
        <SavedItemsModal
          items={savedItems}
          onClose={() => setShowSavedModal(false)}
          onOpenChat={(cid) => {
            setShowSavedModal(false);
            setSelectedChatId(cid);
            setMainTab('CHATS');
          }}
          onOpenPost={(postId) => {
            setShowSavedModal(false);
            setPostDetailState({ postId, focusComment: false });
          }}
        />
      )}

      {/* Subtle Feed Toast Pill */}
      {feedToast && (
        <div className="fixed bottom-24 md:bottom-6 left-1/2 -translate-x-1/2 z-[60] px-4 py-2 rounded-full bg-[#0F172A]/92 text-white text-xs font-semibold shadow-xl border border-white/15 backdrop-blur-md pointer-events-none animate-liquid-pop">
          {feedToast}
        </div>
      )}

      {/* Story Studio & Viewer */}
      {showCreateStory && (
        <CreateStoryStudioModal
          currentUser={userProfile}
          onClose={() => setShowCreateStory(false)}
        />
      )}

      {viewingStoryOwnerUid && (
        <StoryViewerModal
          stories={allStories.filter((s) => s.userId === viewingStoryOwnerUid)}
          currentUser={userProfile}
          onClose={() => setViewingStoryOwnerUid(null)}
          onOpenChat={(cid) => {
            setSelectedChatId(cid);
            setMainTab('CHATS');
          }}
          onOpenUserProfile={(uid) => setViewingProfileUid(uid)}
        />
      )}

      {/* New Group Chat Modal */}
      {showNewGroup && (
        <NewGroupModal
          currentUser={userProfile}
          onClose={() => setShowNewGroup(false)}
          onCreated={(cid) => {
            setShowNewGroup(false);
            setSelectedChatId(cid);
            setMainTab('CHATS');
          }}
        />
      )}

      {/* Real-Time Voice & Video Call Overlay / Mini PiP */}
      {activeCall?.isVideo ? (
        <VideoCallComponent
          call={activeCall}
          controller={callControllerRef.current}
          onOpenChat={(cid) => {
            setSelectedChatId(cid);
            setMainTab('CHATS');
          }}
        />
      ) : (
        <CallOverlay
          call={activeCall}
          controller={callControllerRef.current}
          onOpenChat={(cid) => {
            setSelectedChatId(cid);
            setMainTab('CHATS');
          }}
        />
      )}
    </div>
  );
}

const NewGroupModal: React.FC<{
  currentUser: UserProfile;
  onClose: () => void;
  onCreated: (chatId: string) => void;
}> = ({ currentUser, onClose, onCreated }) => {
  const [title, setTitle] = useState('');
  const [people, setPeople] = useState<UserProfile[]>([]);
  const [selected, setSelected] = useState<string[]>([]);
  const [creating, setCreating] = useState(false);

  useEffect(() => {
    const cachedDir = loadCachedDirectory(currentUser.uid);
    if (cachedDir.users.length > 0) {
      setPeople(cachedDir.users);
    }
    if (!cachedDir.isFresh) {
      searchDiscoverableUsers('', currentUser.uid)
        .then((res) => {
          setPeople(res);
          saveCachedDirectory(currentUser.uid, res);
        })
        .catch(() => {});
    }
  }, [currentUser.uid]);

  return (
    <div className="fixed inset-0 z-50 bg-black/45 backdrop-blur-sm flex items-center justify-center p-4 animate-liquid-fade">
      <form
        onSubmit={async (e) => {
          e.preventDefault();
          if (!title.trim() || selected.length === 0) return;
          setCreating(true);
          try {
            const cid = await createGroupChat(title, selected);
            onCreated(cid);
          } finally {
            setCreating(false);
          }
        }}
        className="w-full max-w-md liquid-glass-strong rounded-3xl p-5 space-y-4 animate-liquid-pop"
      >
        <div className="flex justify-between items-center">
          <h3 className="font-bold text-lg">New Group Chat</h3>
          <button
            type="button"
            onClick={onClose}
            className="w-9 h-9 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
            aria-label="Close"
          >
            <X size={18} />
          </button>
        </div>
        <input
          type="text"
          value={title}
          onChange={(e) => setTitle(e.target.value)}
          placeholder="Group name..."
          required
          className="w-full px-3.5 py-2.5 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm"
        />
        <div className="max-h-56 overflow-y-auto space-y-1.5">
          {people.map((u) => {
            const checked = selected.includes(u.uid);
            return (
              <label
                key={u.uid}
                className="flex items-center gap-3 p-2 rounded-xl hover:bg-[var(--bg-surface-variant)]/50 cursor-pointer"
              >
                <input
                  type="checkbox"
                  checked={checked}
                  onChange={() =>
                    setSelected((prev) =>
                      checked ? prev.filter((x) => x !== u.uid) : [...prev, u.uid]
                    )
                  }
                  className="accent-[#1E6FFF]"
                />
                <AvatarView avatarData={u.avatarData} displayName={u.displayName} size="sm" />
                <div className="min-w-0 flex-1">
                  <NameWithBadge
                    name={u.displayName}
                    verified={u.verified}
                    className="text-sm font-semibold block"
                    badgeSize={13}
                  />
                  <div className="text-xs text-[var(--text-secondary)]">@{u.username}</div>
                </div>
              </label>
            );
          })}
        </div>
        <button
          type="submit"
          disabled={creating || !title.trim() || selected.length === 0}
          className="w-full py-2.5 rounded-xl bg-[#1E6FFF] disabled:opacity-50 text-white text-sm font-semibold cursor-pointer"
        >
          {creating ? 'Creating...' : `Create Group (${selected.length})`}
        </button>
      </form>
    </div>
  );
};

export default App;
