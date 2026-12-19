import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  Ban,
  Bell,
  BellOff,
  BookOpen,
  Camera,
  Check,
  CheckCheck,
  CheckCircle2,
  Circle,
  Clock,
  CloudOff,
  Copy,
  Download,
  FileText,
  Flag,
  Forward,
  History,
  Image as ImageIcon,
  Lock,
  Mic,
  MoreVertical,
  Palette,
  Phone,
  PhoneMissed,
  PhoneOff,
  Pin,
  PinOff,
  Reply,
  Search,
  Send,
  Share2,
  SmilePlus,
  Trash2,
  User,
  Users,
  Video,
  X,
  Zap,
  ZoomIn,
  ZoomOut
} from 'lucide-react';
import {
  acceptMessageRequest,
  blockUser,
  declineMessageRequest,
  deleteMessage,
  loadOlderMessages,
  markChatSeen,
  observeChat,
  observeLatestMessages,
  observeUser,
  reportUser,
  sendMessage,
  setChatMuted,
  setChatPinned,
  setTyping,
  toggleMessageReaction,
  touchPresenceIfStale,
  updateChatNickname,
  updateChatQuickEmoji,
  updateChatTheme
} from '../services/connectroService';
import { loadCachedMessages, saveCachedMessages } from '../services/localCache';
import {
  WebVoiceRecorder,
  compressImageToDataUri
} from '../services/mediaUtils';
import { playReactionPop, playSendPop } from '../services/soundEffects';
import {
  type Chat,
  type ChatMember,
  MESSENGER_REACTIONS,
  type Message,
  type Story,
  type UserProfile,
  type VoiceCall,
  formatCallDurationShort,
  formatDurationMs,
  formatLastSeenMs,
  formatTimestamp,
  getChatTheme,
  isActuallyOnline,
  isIncomingRequestFor,
  isOutgoingRequestFrom,
  isPendingDirectRequest,
  resolveChatDisplayName,
  resolveLastSeenMs,
  tsToMillis
} from '../types/models';
import { CallHistoryList, type CallHistoryFilter } from './CallHistoryList';
import { ChatCustomizeModal } from './ChatCustomizeModal';
import {
  AudioWaveformPlayer,
  AvatarView,
  ErrorAlert,
  LoadingSpinner,
  NameWithBadge
} from './CommonUi';

export const ChatDetailPane: React.FC<{
  chatId: string;
  currentUser: UserProfile;
  usersCache: Record<string, UserProfile>;
  chats?: Chat[];
  chatMember?: ChatMember;
  callHistory?: VoiceCall[];
  unreadCount?: number;
  sessionId?: string;
  lowDataMode: boolean;
  isOnlineNet: boolean;
  allStories?: Story[];
  onBack?: () => void;
  onPeerUpdated?: (user: UserProfile) => void;
  onOpenUserProfile: (uid: string) => void;
  onOpenStoryGroup?: (ownerUid: string) => void;
  onStartCall: (targetUser: UserProfile, chatId: string, isVideo?: boolean) => void;
}> = ({
  chatId,
  currentUser,
  usersCache,
  chats = [],
  chatMember,
  callHistory = [],
  unreadCount = 0,
  sessionId = '',
  lowDataMode,
  isOnlineNet,
  allStories = [],
  onBack,
  onPeerUpdated,
  onOpenUserProfile,
  onOpenStoryGroup,
  onStartCall
}) => {
  const [chat, setChat] = useState<Chat | null>(
    () => chats.find((c) => c.id === chatId) || null
  );
  const [messages, setMessages] = useState<Message[]>(
    () => loadCachedMessages(currentUser.uid, chatId)
  );
  const [olderMessages, setOlderMessages] = useState<Message[]>([]);
  const [loading, setLoading] = useState(
    () => loadCachedMessages(currentUser.uid, chatId).length === 0
  );
  const [loadingOlder, setLoadingOlder] = useState(false);
  const [hasMoreOlder, setHasMoreOlder] = useState(true);

  const [inputText, setInputText] = useState('');
  const [replyTo, setReplyTo] = useState<Message | null>(null);
  const [showSearch, setShowSearch] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');
  const [showMenu, setShowMenu] = useState(false);
  const [showCustomize, setShowCustomize] = useState(false);
  const [showMembers, setShowMembers] = useState(false);
  const [showCallHistory, setShowCallHistory] = useState(false);
  const [chatCallFilter, setChatCallFilter] = useState<CallHistoryFilter>('ALL');
  const [reportTarget, setReportTarget] = useState<Message | null>(null);
  const [reportReason, setReportReason] = useState('Spam or Harassment');
  const [reportDetails, setReportDetails] = useState('');
  const [lightboxMsg, setLightboxMsg] = useState<Message | null>(null);
  const [lightboxZoom, setLightboxZoom] = useState<number>(1);
  const [lightboxMenuOpen, setLightboxMenuOpen] = useState<boolean>(false);
  const [downloadingPhoto, setDownloadingPhoto] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);
  const [livePeerUser, setLivePeerUser] = useState<UserProfile | null>(null);
  const [nowMs, setNowMs] = useState(() => Date.now());

  const [selectedMsgActions, setSelectedMsgActions] = useState<Message | null>(null);
  const [reactionPickerMsgId, setReactionPickerMsgId] = useState<string | null>(null);
  const [forwardTarget, setForwardTarget] = useState<Message | null>(null);
  const [selectedForwardIds, setSelectedForwardIds] = useState<string[]>([]);
  const [forwardSearch, setForwardSearch] = useState('');
  const [forwardNote, setForwardNote] = useState('');
  const [isForwardSending, setIsForwardSending] = useState(false);
  const [toastText, setToastText] = useState<string | null>(null);
  const [swipingMsgId, setSwipingMsgId] = useState<string | null>(null);
  const [swipeOffset, setSwipeOffset] = useState<number>(0);
  const pointerSwipeRef = useRef<{
    msgId: string;
    startX: number;
    startY: number;
    offset: number;
  } | null>(null);
  const didSwipeRef = useRef(false);

  const showToast = (msg: string) => {
    setToastText(msg);
    window.setTimeout(() => {
      setToastText((cur) => (cur === msg ? null : cur));
    }, 2200);
  };

  const [deletedForMeIds, setDeletedForMeIds] = useState<Set<string>>(() => {
    try {
      const raw = localStorage.getItem(`connectro_deleted_for_me_${chatId}`);
      return raw ? new Set(JSON.parse(raw)) : new Set();
    } catch {
      return new Set();
    }
  });

  useEffect(() => {
    try {
      const raw = localStorage.getItem(`connectro_deleted_for_me_${chatId}`);
      setDeletedForMeIds(raw ? new Set(JSON.parse(raw)) : new Set());
    } catch {
      setDeletedForMeIds(new Set());
    }
    setSelectedMsgActions(null);
    setForwardTarget(null);
    setLightboxMsg(null);
    setShowCustomize(false);
  }, [chatId]);

  useEffect(() => {
    setLightboxZoom(1);
    setLightboxMenuOpen(false);
    if (!lightboxMsg) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setLightboxMsg(null);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [lightboxMsg?.id]);

  const handleDeleteForMe = (messageId: string) => {
    setDeletedForMeIds((prev) => {
      const next = new Set(prev);
      next.add(messageId);
      try {
        localStorage.setItem(`connectro_deleted_for_me_${chatId}`, JSON.stringify(Array.from(next)));
      } catch {}
      return next;
    });
    setSelectedMsgActions(null);
  };

  // Voice recording state (supports both Hold-to-Record and Single-Tap Studio)
  const recorderRef = useRef<WebVoiceRecorder | null>(null);
  const [recMode, setRecMode] = useState<'IDLE' | 'HOLD' | 'TAP'>('IDLE');
  const [recDuration, setRecDuration] = useState(0);
  const [recBars, setRecBars] = useState<number[]>(Array(28).fill(14));
  const [recLevel, setRecLevel] = useState(0);
  const [holdDragX, setHoldDragX] = useState(0);
  const holdTimerRef = useRef<number | null>(null);
  const holdStartXRef = useRef(0);
  const holdStartedRef = useRef(false);
  const pointerActiveRef = useRef(false);

  const typingTimeoutRef = useRef<number | null>(null);
  const typingSentRef = useRef<{ sent: boolean; lastMs: number }>({ sent: false, lastMs: 0 });
  const messagesContainerRef = useRef<HTMLDivElement>(null);

  const scrollToLatest = (smooth = true) => {
    const el = messagesContainerRef.current;
    if (!el) return;
    el.scrollTo({ top: 0, behavior: smooth ? 'smooth' : 'auto' });
  };

  useEffect(() => {
    const cachedMsgs = loadCachedMessages(currentUser.uid, chatId);
    const parentChat = chats.find((c) => c.id === chatId) || null;
    if (parentChat) setChat(parentChat);
    setMessages(cachedMsgs);
    setLoading(cachedMsgs.length === 0);
    setOlderMessages([]);
    setHasMoreOlder(true);
    setReplyTo(null);
    setError(null);
    typingSentRef.current = { sent: false, lastMs: 0 };

    const unsubChat = observeChat(chatId, (c) => {
      if (c) setChat(c);
    });
    const unsubMsgs = observeLatestMessages(chatId, currentUser.uid, (msgs) => {
      setMessages(msgs);
      saveCachedMessages(currentUser.uid, chatId, msgs);
      setLoading(false);
      markChatSeen(chatId, msgs, unreadCount);
    });

    return () => {
      unsubChat();
      unsubMsgs();
      if (typingTimeoutRef.current) {
        clearTimeout(typingTimeoutRef.current);
        typingTimeoutRef.current = null;
      }
      if (typingSentRef.current.sent) {
        typingSentRef.current = { sent: false, lastMs: 0 };
        setTyping(chatId, false);
      }
      recorderRef.current?.cancel();
    };
  }, [chatId, currentUser.uid]);

  const combinedMessages = useMemo(() => {
    const map = new Map<string, Message>();
    messages.forEach((m) => {
      if (!deletedForMeIds.has(m.id)) map.set(m.id, m);
    });
    olderMessages.forEach((m) => {
      if (!map.has(m.id) && !deletedForMeIds.has(m.id)) map.set(m.id, m);
    });
    return Array.from(map.values()).sort((a, b) => a.id.localeCompare(b.id));
  }, [messages, olderMessages, deletedForMeIds]);

  const filteredMessages = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return combinedMessages;
    return combinedMessages.filter(
      (m) =>
        m.text.toLowerCase().includes(q) ||
        (m.fileName || '').toLowerCase().includes(q)
    );
  }, [combinedMessages, searchQuery]);

  // Smoothly auto-scroll to the latest message whenever messages change or a new message arrives
  useEffect(() => {
    if (filteredMessages.length > 0) {
      scrollToLatest(true);
    }
  }, [filteredMessages[0]?.id]);

  const isGroup = chat?.type === 'GROUP';
  const peerUid = chat?.memberUids.find((m) => m !== currentUser.uid) || '';
  const peerUser = peerUid
    ? livePeerUser?.uid === peerUid
      ? livePeerUser
      : usersCache[peerUid]
    : undefined;
  const isPendingRequest = isPendingDirectRequest(chat);
  const isIncomingRequest = isIncomingRequestFor(chat, currentUser.uid);
  const isOutgoingRequest = isOutgoingRequestFrom(chat, currentUser.uid);

  useEffect(() => {
    setLivePeerUser(null);
    if (isGroup || !peerUid || isPendingRequest) return;
    const unsub = observeUser(peerUid, (u) => {
      if (u) {
        setLivePeerUser(u);
        setNowMs(Date.now());
        onPeerUpdated?.(u);
      }
    });
    return () => unsub();
  }, [isGroup, peerUid, isPendingRequest]);

  useEffect(() => {
    setNowMs(Date.now());
    const id = window.setInterval(() => setNowMs(Date.now()), 30_000);
    return () => clearInterval(id);
  }, [chatId]);

  const activeTheme = useMemo(() => getChatTheme(chat?.themeId), [chat?.themeId]);
  const quickEmojiVal = chat?.quickEmoji?.trim() || '👍';
  const isPinned = Boolean(chatMember?.pinned);
  const isMuted = Boolean(chatMember?.muted);
  const outgoingBubbleStyle = useMemo<React.CSSProperties>(
    () => ({
      background: `linear-gradient(135deg, ${activeTheme.outgoingStart} 0%, ${activeTheme.outgoingEnd} 100%)`
    }),
    [activeTheme.outgoingStart, activeTheme.outgoingEnd]
  );

  const peerStories = useMemo(() => {
    if (!peerUid || !allStories || isPendingRequest) return [];
    const now = Date.now();
    return allStories.filter((s) => s.userId === peerUid && tsToMillis(s.expiresAt) > now);
  }, [allStories, peerUid, isPendingRequest]);
  const hasActiveStory = !isGroup && peerStories.length > 0;
  const rawHeaderName = isGroup
    ? chat?.title || 'Group Chat'
    : peerUser?.displayName || (peerUser?.username ? `@${peerUser.username}` : '');
  const headerTitle = isGroup
    ? rawHeaderName
    : peerUid
    ? resolveChatDisplayName(chat, peerUid, rawHeaderName)
    : rawHeaderName;
  const typingOthers = (chat?.typingUids || []).filter((u) => u !== currentUser.uid);
  const peerOnline = !isGroup && !isPendingRequest && isActuallyOnline(peerUser, nowMs);
  const peerChatActivityFallbackMs =
    !isGroup && chat?.lastMessageSenderId === peerUid ? tsToMillis(chat?.lastMessageAt) : 0;
  const resolvedPeerLastSeenMs = resolveLastSeenMs(peerUser, peerChatActivityFallbackMs);
  const statusLabel = isIncomingRequest
    ? 'Message Request'
    : isOutgoingRequest
    ? 'Request Pending'
    : typingOthers.length > 0
    ? 'typing...'
    : isGroup
    ? `${chat?.memberUids.length || 0} members`
    : peerOnline
    ? 'Online'
    : resolvedPeerLastSeenMs > 0
    ? `Last seen ${formatLastSeenMs(resolvedPeerLastSeenMs, nowMs)}`
    : peerUser
    ? 'Offline'
    : '';

  useEffect(() => {
    if (typingOthers.length > 0) {
      scrollToLatest(true);
    }
  }, [typingOthers.length]);

  const lastSeenOutgoingMsgId = useMemo(() => {
    const seenMine = filteredMessages.filter(
      (m) =>
        m.senderId === currentUser.uid &&
        !m.deleted &&
        !m.isPendingSync &&
        (m.seenBy || []).some((u) => u !== currentUser.uid)
    );
    if (seenMine.length === 0) return null;
    return seenMine.reduce((best, cur) => {
      const tBest = tsToMillis(best.createdAt);
      const tCur = tsToMillis(cur.createdAt);
      if (tCur !== tBest) return tCur > tBest ? cur : best;
      return cur.id > best.id ? cur : best;
    }).id;
  }, [filteredMessages, currentUser.uid]);

  const handleTyping = (val: string) => {
    setInputText(val);
    const active = val.trim().length > 0;
    const now = Date.now();
    if (active) {
      if (!typingSentRef.current.sent || now - typingSentRef.current.lastMs >= 4500) {
        typingSentRef.current = { sent: true, lastMs: now };
        setTyping(chatId, true);
      }
    } else if (typingSentRef.current.sent) {
      typingSentRef.current = { sent: false, lastMs: 0 };
      setTyping(chatId, false);
    }
    if (typingTimeoutRef.current) clearTimeout(typingTimeoutRef.current);
    if (active) {
      typingTimeoutRef.current = window.setTimeout(() => {
        typingSentRef.current = { sent: false, lastMs: 0 };
        setTyping(chatId, false);
      }, 4000);
    }
  };

  const handleSendText = async (e?: React.FormEvent) => {
    e?.preventDefault();
    if (!chat || !inputText.trim()) return;
    const text = inputText;
    const reply = replyTo;
    setInputText('');
    setReplyTo(null);
    if (typingTimeoutRef.current) {
      clearTimeout(typingTimeoutRef.current);
      typingTimeoutRef.current = null;
    }
    if (typingSentRef.current.sent) {
      typingSentRef.current = { sent: false, lastMs: 0 };
      setTyping(chatId, false);
    }
    setError(null);
    playSendPop();
    scrollToLatest(true);
    try {
      await sendMessage({ chat, sender: currentUser, type: 'TEXT', text, replyTo: reply });
      void touchPresenceIfStale(sessionId || currentUser.activeSessionId || 'web', currentUser.banned);
      scrollToLatest(true);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to send message');
    }
  };

  const handleSendQuickEmoji = async () => {
    if (!chat) return;
    playSendPop();
    scrollToLatest(true);
    try {
      await sendMessage({
        chat,
        sender: currentUser,
        type: 'TEXT',
        text: quickEmojiVal,
        replyTo
      });
      setReplyTo(null);
      void touchPresenceIfStale(sessionId || currentUser.activeSessionId || 'web', currentUser.banned);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to send reaction');
    }
  };

  const handleTogglePinChat = async () => {
    if (!chat) return;
    try {
      await setChatPinned(chat.id, chat.memberUids, !isPinned);
      showToast(!isPinned ? 'Chat pinned to top' : 'Chat unpinned');
    } catch {
      showToast('Could not update pin');
    }
  };

  const handleToggleMuteChat = async () => {
    if (!chat) return;
    try {
      await setChatMuted(chat.id, chat.memberUids, !isMuted);
      showToast(!isMuted ? 'Notifications muted' : 'Notifications unmuted');
    } catch {
      showToast('Could not update mute');
    }
  };

  const handlePickImage = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file || !chat) return;
    setError(null);
    try {
      const encoded = await compressImageToDataUri(
        file,
        lowDataMode ? 960 : 1440,
        lowDataMode ? 120_000 : 500_000
      );
      await sendMessage({
        chat,
        sender: currentUser,
        type: 'IMAGE',
        text: '',
        mediaData: encoded.dataUri,
        mediaMimeType: encoded.mimeType,
        fileName: encoded.fileName,
        mediaSizeBytes: encoded.sizeBytes,
        replyTo
      });
      playSendPop();
      setReplyTo(null);
      scrollToLatest(true);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to send photo');
    }
  };

  const startRecorder = async (mode: 'HOLD' | 'TAP') => {
    setError(null);
    if (!recorderRef.current) recorderRef.current = new WebVoiceRecorder();
    setRecMode(mode);
    setRecDuration(0);
    setRecBars(Array(28).fill(14));
    try {
      await recorderRef.current.start(
        (dur, bars, lvl) => {
          setRecDuration(dur);
          setRecBars(bars);
          setRecLevel(lvl);
        },
        () => finishAndSendVoice()
      );
    } catch (err) {
      setRecMode('IDLE');
      setError(
        err instanceof Error
          ? err.message
          : 'Microphone permission is required to record voice messages.'
      );
    }
  };

  const cancelVoice = () => {
    setRecMode('IDLE');
    setHoldDragX(0);
    recorderRef.current?.cancel();
  };

  const finishAndSendVoice = async () => {
    if (!chat || !recorderRef.current) {
      setRecMode('IDLE');
      return;
    }
    setRecMode('IDLE');
    setHoldDragX(0);
    try {
      const voice = await recorderRef.current.stop();
      await sendMessage({
        chat,
        sender: currentUser,
        type: 'VOICE',
        text: '',
        mediaData: voice.dataUri,
        mediaMimeType: voice.mimeType,
        mediaSizeBytes: voice.sizeBytes,
        audioDurationMs: voice.durationMs,
        waveform: voice.waveform,
        replyTo
      });
      playSendPop();
      setReplyTo(null);
      scrollToLatest(true);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Voice upload failed');
    }
  };

  const onMicPointerDown = (e: React.PointerEvent) => {
    e.preventDefault();
    (e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
    pointerActiveRef.current = true;
    holdStartedRef.current = false;
    holdStartXRef.current = e.clientX;
    setHoldDragX(0);

    holdTimerRef.current = window.setTimeout(() => {
      if (!pointerActiveRef.current) return;
      holdStartedRef.current = true;
      startRecorder('HOLD');
    }, 210);
  };

  const onMicPointerMove = (e: React.PointerEvent) => {
    if (!pointerActiveRef.current || !holdStartedRef.current) return;
    setHoldDragX(Math.min(0, e.clientX - holdStartXRef.current));
  };

  const onMicPointerUp = () => {
    if (!pointerActiveRef.current) return;
    pointerActiveRef.current = false;
    if (holdTimerRef.current) {
      clearTimeout(holdTimerRef.current);
      holdTimerRef.current = null;
    }
    if (holdStartedRef.current) {
      const canceled = holdDragX < -90;
      if (canceled) cancelVoice();
      else finishAndSendVoice();
    } else {
      // Single tap opens animated hands-free voice studio
      startRecorder('TAP');
    }
  };

  const handleLoadOlder = async () => {
    const oldest = combinedMessages[combinedMessages.length - 1];
    if (!oldest || loadingOlder) return;
    setLoadingOlder(true);
    try {
      const more = await loadOlderMessages(chatId, currentUser.uid, oldest.id);
      if (more.length < 30) setHasMoreOlder(false);
      setOlderMessages((prev) => [...prev, ...more]);
    } finally {
      setLoadingOlder(false);
    }
  };

  const resolveImageSrc = (msg: Message): string => {
    const raw = msg.mediaData || '';
    if (!raw) return '';
    if (raw.startsWith('http://') || raw.startsWith('https://') || raw.startsWith('data:')) {
      return raw;
    }
    return `data:${msg.mediaMimeType || 'image/jpeg'};base64,${raw}`;
  };

  const downloadImageMsg = async (msg: Message) => {
    const src = resolveImageSrc(msg);
    if (!src || downloadingPhoto) return;
    const ext =
      src.includes('image/png') || src.toLowerCase().includes('.png')
        ? 'png'
        : src.includes('image/webp') || src.toLowerCase().includes('.webp')
        ? 'webp'
        : 'jpg';
    const rawName = (msg.fileName || '').replace(/[^a-zA-Z0-9._-]/g, '_');
    const filename = rawName
      ? rawName.includes('.')
        ? rawName
        : `${rawName}.${ext}`
      : `connectro_photo_${Date.now()}.${ext}`;

    setDownloadingPhoto(true);
    try {
      if (src.startsWith('data:')) {
        const a = document.createElement('a');
        a.href = src;
        a.download = filename;
        document.body.appendChild(a);
        a.click();
        a.remove();
        showToast('Photo saved');
        return;
      }
      const res = await fetch(src, { mode: 'cors' });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const blob = await res.blob();
      const blobUrl = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = blobUrl;
      a.download = filename;
      document.body.appendChild(a);
      a.click();
      a.remove();
      window.setTimeout(() => URL.revokeObjectURL(blobUrl), 2500);
      showToast('Photo downloaded');
    } catch {
      const a = document.createElement('a');
      a.href = src;
      a.target = '_blank';
      a.rel = 'noopener noreferrer';
      a.download = filename;
      document.body.appendChild(a);
      a.click();
      a.remove();
      showToast('Opened photo for saving');
    } finally {
      setDownloadingPhoto(false);
    }
  };

  const downloadFileMsg = (msg: Message) => {
    const a = document.createElement('a');
    a.href = msg.mediaData.startsWith('data:')
      ? msg.mediaData
      : `data:${msg.mediaMimeType || 'application/octet-stream'};base64,${msg.mediaData}`;
    a.download = msg.fileName || 'attachment';
    a.click();
  };

  const willCancelHold = recMode === 'HOLD' && holdDragX < -90;

  return (
    <div
      className="flex flex-col h-full liquid-backdrop overflow-hidden animate-liquid-slide relative"
      style={{
        backgroundImage: `radial-gradient(circle at 12% 8%, ${activeTheme.outgoingStart}1E, transparent 42%), radial-gradient(circle at 88% 90%, ${activeTheme.outgoingEnd}1A, transparent 44%)`
      }}
    >
      {/* 1. Top Liquid Glass Header & Banners (Messages scroll strictly below this!) */}
      <div className="shrink-0 p-2 sm:px-4 space-y-2 z-20">
        <header className="px-2.5 sm:px-3.5 py-1.5 min-h-[54px] rounded-3xl liquid-glass-strong flex items-center gap-2">
          {onBack && (
            <button
              type="button"
              onClick={onBack}
              className="md:hidden w-8 h-8 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer shrink-0"
              aria-label="Back to chats"
            >
              <ArrowLeft size={17} />
            </button>
          )}

          <div
            onClick={() => {
              if (chat) setShowCustomize(true);
            }}
            className="flex items-center gap-2 flex-1 min-w-0 text-left cursor-pointer group"
            title="Chat Info & Customize"
          >
            <div className="relative shrink-0">
              <AvatarView
                avatarData={isGroup ? '' : peerUser?.avatarData || ''}
                displayName={headerTitle || 'C'}
                size="sm"
                isOnline={!isGroup && !isPendingRequest && isActuallyOnline(peerUser)}
                hasStoryRing={hasActiveStory}
              />
            </div>
            <div className="min-w-0 flex-1 leading-tight">
              {headerTitle ? (
                <NameWithBadge
                  name={headerTitle}
                  verified={!isGroup && peerUser?.verified}
                  singleLine={false}
                  className="font-bold text-[12.5px] sm:text-[13.5px] leading-[1.18] line-clamp-2 group-hover:text-[#1E6FFF] transition block"
                  badgeSize={13}
                />
              ) : (
                <span className="inline-block w-28 h-3.5 rounded bg-[var(--bg-surface-variant)]" />
              )}
              <div className="flex flex-wrap items-center gap-x-1.5 gap-y-0.5 mt-0.5 min-w-0">
                <span
                  className={`text-[10px] sm:text-[10.5px] leading-[1.18] break-words ${
                    typingOthers.length > 0 || peerOnline
                      ? 'text-[#22C55E] font-medium'
                      : 'text-[var(--text-secondary)]'
                  }`}
                >
                  {statusLabel}
                </span>
                {isPinned && <Pin size={10} className="text-[#1E6FFF] shrink-0" />}
                {isMuted && <BellOff size={10} className="text-amber-500 shrink-0" />}
              </div>
            </div>
          </div>

          <div className="flex items-center gap-1 relative shrink-0">
            {!isGroup && peerUser && !isPendingRequest && (
              <>
                <button
                  type="button"
                  onClick={() => onStartCall(peerUser, chatId, false)}
                  title="Voice Call"
                  className="w-8 h-8 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
                  style={{ color: activeTheme.accent }}
                >
                  <Phone size={15} />
                </button>
                <button
                  type="button"
                  onClick={() => onStartCall(peerUser, chatId, true)}
                  title="Video Call"
                  className="w-8 h-8 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
                  style={{ color: activeTheme.accent }}
                >
                  <Video size={15} />
                </button>
              </>
            )}
            <button
              type="button"
              onClick={() => setShowMenu(!showMenu)}
              title="Chat options"
              className="w-8 h-8 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
            >
              <MoreVertical size={15} />
            </button>

            {showMenu && (
              <div className="absolute right-0 top-10 w-52 rounded-2xl liquid-glass-strong shadow-xl py-1.5 z-30">
                <button
                  type="button"
                  onClick={() => {
                    setShowMenu(false);
                    setShowCustomize(true);
                  }}
                  className="w-full px-4 py-2 text-left text-sm font-semibold flex items-center gap-2.5 hover:bg-[var(--bg-surface-variant)] cursor-pointer"
                  style={{ color: activeTheme.accent }}
                >
                  <Palette size={15} />
                  <span>Customize Chat</span>
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setShowMenu(false);
                    void handleTogglePinChat();
                  }}
                  className="w-full px-4 py-2 text-left text-sm flex items-center gap-2.5 hover:bg-[var(--bg-surface-variant)] cursor-pointer"
                >
                  {isPinned ? <PinOff size={15} /> : <Pin size={15} />}
                  <span>{isPinned ? 'Unpin Chat' : 'Pin Chat'}</span>
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setShowMenu(false);
                    void handleToggleMuteChat();
                  }}
                  className="w-full px-4 py-2 text-left text-sm flex items-center gap-2.5 hover:bg-[var(--bg-surface-variant)] cursor-pointer"
                >
                  {isMuted ? <Bell size={15} /> : <BellOff size={15} />}
                  <span>{isMuted ? 'Unmute Notifications' : 'Mute Notifications'}</span>
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setShowMenu(false);
                    setShowSearch(!showSearch);
                    if (showSearch) setSearchQuery('');
                  }}
                  className="w-full px-4 py-2 text-left text-sm flex items-center gap-2.5 hover:bg-[var(--bg-surface-variant)] cursor-pointer"
                >
                  <Search size={15} />
                  <span>{showSearch ? 'Hide Search' : 'Search Messages'}</span>
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setShowMenu(false);
                    setShowCallHistory(true);
                  }}
                  className="w-full px-4 py-2 text-left text-sm flex items-center gap-2.5 hover:bg-[var(--bg-surface-variant)] cursor-pointer"
                >
                  <History size={15} />
                  <span>Call History</span>
                </button>
                {isGroup ? (
                  <button
                    type="button"
                    onClick={() => {
                      setShowMenu(false);
                      setShowMembers(true);
                    }}
                    className="w-full px-4 py-2 text-left text-sm flex items-center gap-2.5 hover:bg-[var(--bg-surface-variant)] cursor-pointer"
                  >
                    <Users size={15} />
                    <span>Group Members</span>
                  </button>
                ) : (
                  peerUid && (
                    <>
                      {hasActiveStory && onOpenStoryGroup && (
                        <button
                          type="button"
                          onClick={() => {
                            setShowMenu(false);
                            onOpenStoryGroup(peerUid);
                          }}
                          className="w-full px-4 py-2 text-left text-sm flex items-center gap-2.5 text-[#1E6FFF] font-semibold hover:bg-[#1E6FFF]/10 cursor-pointer"
                        >
                          <BookOpen size={15} />
                          <span>View Story</span>
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => {
                          setShowMenu(false);
                          onOpenUserProfile(peerUid);
                        }}
                        className="w-full px-4 py-2 text-left text-sm flex items-center gap-2.5 hover:bg-[var(--bg-surface-variant)] cursor-pointer"
                      >
                        <User size={15} />
                        <span>View Profile</span>
                      </button>
                      {peerUser && (
                        <button
                          type="button"
                          onClick={async () => {
                            setShowMenu(false);
                            await blockUser(peerUser);
                            onBack?.();
                          }}
                          className="w-full px-4 py-2 text-left text-sm flex items-center gap-2.5 text-red-500 hover:bg-red-500/10 cursor-pointer"
                        >
                          <Ban size={15} />
                          <span>Block User</span>
                        </button>
                      )}
                    </>
                  )
                )}
                <button
                  type="button"
                  onClick={() => {
                    setShowMenu(false);
                    setReportTarget({
                      id: '',
                      chatId,
                      senderId: peerUid,
                      senderName: headerTitle,
                      memberUids: [],
                      type: 'TEXT',
                      text: '',
                      mediaData: '',
                      mediaMimeType: '',
                      fileName: '',
                      mediaSizeBytes: 0,
                      audioDurationMs: 0,
                      waveform: [],
                      replyToMessageId: '',
                      replyToPreview: '',
                      deliveredTo: [],
                      seenBy: [],
                      deleted: false
                    });
                  }}
                  className="w-full px-4 py-2 text-left text-sm flex items-center gap-2.5 hover:bg-[var(--bg-surface-variant)] cursor-pointer"
                >
                  <Flag size={15} />
                  <span>Report</span>
                </button>
              </div>
            )}
          </div>
        </header>

        {/* Message Request Banner */}
        {isIncomingRequest && chat && (
          <div className="p-3.5 rounded-2xl liquid-glass-strong space-y-2.5 animate-liquid-fade">
            <div>
              <div className="text-xs font-bold">Message Request</div>
              <div className="text-[11px] text-[var(--text-secondary)]">
                Accept to allow voice/video calls and keep this conversation in your inbox, or decline to remove it.
              </div>
            </div>
            <div className="flex gap-2">
              <button
                type="button"
                onClick={async () => {
                  await declineMessageRequest(chat.id);
                  onBack?.();
                }}
                className="flex-1 py-2 rounded-xl border border-[var(--border-subtle)] text-xs font-semibold hover:bg-red-500/10 hover:text-red-500 cursor-pointer"
              >
                Decline
              </button>
              <button
                type="button"
                onClick={() => acceptMessageRequest(chat)}
                className="flex-1 py-2 rounded-xl bg-[#1E6FFF] text-white text-xs font-semibold hover:bg-[#1558D6] cursor-pointer"
              >
                Accept
              </button>
            </div>
          </div>
        )}
        {isOutgoingRequest && (
          <div className="px-3.5 py-2 rounded-2xl liquid-glass text-[#1E6FFF] text-xs font-medium flex items-center gap-2">
            <Lock size={13} />
            <span>Message request sent &mdash; calls stay disabled until accepted.</span>
          </div>
        )}

        {/* Network / Low-Data Banner */}
        {(!isOnlineNet || lowDataMode) && (
          <div className="px-4 py-1.5 rounded-2xl liquid-glass text-xs font-medium flex items-center gap-2 text-[#1E6FFF]">
            {!isOnlineNet ? <CloudOff size={14} /> : <Zap size={14} />}
            <span>
              {!isOnlineNet
                ? 'Offline — messages are saved locally & auto-sync when internet connects'
                : 'Ultra-Lite Mode active — reduced media bandwidth'}
            </span>
          </div>
        )}

        {showSearch && (
          <div className="p-2 rounded-2xl liquid-glass-strong flex items-center gap-2 animate-liquid-fade">
            <Search size={15} className="ml-2 text-[var(--text-secondary)] shrink-0" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search in conversation..."
              autoFocus
              className="flex-1 px-2 py-1 rounded-xl bg-transparent text-sm focus:outline-none"
            />
            <button
              type="button"
              onClick={() => {
                setShowSearch(false);
                setSearchQuery('');
              }}
              className="w-7 h-7 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
              aria-label="Close search"
            >
              <X size={14} />
            </button>
          </div>
        )}

        {error && (
          <div>
            <ErrorAlert message={error} onDismiss={() => setError(null)} />
          </div>
        )}
      </div>

      {/* 2. Bounded Scrollable Messages Feed (strictly between header bottom & composer top) */}
      <div
        ref={messagesContainerRef}
        className="flex-1 min-h-0 overflow-y-auto px-3 sm:px-5 py-3 flex flex-col-reverse gap-2.5"
      >
        {loading ? (
          <LoadingSpinner label="Loading messages..." />
        ) : (
          <>
            {typingOthers.length > 0 && (() => {
              const firstTypingUid = typingOthers[0];
              const typingPeer = usersCache[firstTypingUid] || peerUser;
              const typingLabel =
                isGroup && typingOthers.length > 1
                  ? `${typingOthers.length} typing`
                  : isGroup && typingPeer?.displayName
                  ? typingPeer.displayName.split(' ')[0]
                  : null;
              return (
                <div className="flex items-end gap-2 self-start animate-messenger-pop">
                  <AvatarView
                    avatarData={typingPeer?.avatarData || ''}
                    displayName={typingPeer?.displayName || headerTitle || 'U'}
                    size="xs"
                  />
                  <div className="liquid-glass px-3.5 py-2.5 rounded-2xl rounded-bl-xs flex items-center gap-2 border border-white/40 dark:border-white/15 shadow-sm">
                    {typingLabel && (
                      <span className="text-[11px] font-semibold text-[#1E6FFF] mr-0.5">
                        {typingLabel}
                      </span>
                    )}
                    <div className="flex items-center gap-1.5 h-3" aria-label="Typing indicator">
                      <span
                        className="w-2 h-2 rounded-full bg-[#1E6FFF] animate-typing-dot"
                        style={{ animationDelay: '0ms' }}
                      />
                      <span
                        className="w-2 h-2 rounded-full bg-[#00C2A8] animate-typing-dot"
                        style={{ animationDelay: '160ms' }}
                      />
                      <span
                        className="w-2 h-2 rounded-full bg-[#6C4DFF] animate-typing-dot"
                        style={{ animationDelay: '320ms' }}
                      />
                    </div>
                  </div>
                </div>
              );
            })()}

            {filteredMessages.map((msg) => {
              const isMine = msg.senderId === currentUser.uid;
              const senderProf = usersCache[msg.senderId];
              const isSeen = (msg.seenBy || []).some((u) => u !== msg.senderId);
              const isDelivered = (msg.deliveredTo || []).some((u) => u !== msg.senderId);
              const msgCreatedMs = tsToMillis(msg.createdAt);
              const isFreshMsg =
                Boolean(msg.isPendingSync) || (msgCreatedMs > 0 && Date.now() - msgCreatedMs < 4500);

              return (
                <div
                  key={msg.id}
                  className={`flex flex-col ${isMine ? 'items-end' : 'items-start'} group`}
                >
                  {isGroup && !isMine && (
                    <button
                      type="button"
                      onClick={() => onOpenUserProfile(msg.senderId)}
                      className="text-[11px] font-semibold text-[#1E6FFF] mb-0.5 px-2 text-left hover:underline cursor-pointer max-w-[85%]"
                    >
                      <NameWithBadge
                        name={msg.senderName}
                        verified={senderProf?.verified}
                        badgeSize={11}
                      />
                    </button>
                  )}

                  <div
                    className="relative flex items-end gap-1.5 max-w-[85%] sm:max-w-[70%] touch-pan-y"
                    style={{
                      transform: swipingMsgId === msg.id ? `translateX(${swipeOffset}px)` : 'none',
                      transition: swipingMsgId === msg.id ? 'none' : 'transform 0.2s ease-out'
                    }}
                    onPointerDown={(e) => {
                      if (msg.deleted || e.button > 0) return;
                      pointerSwipeRef.current = {
                        msgId: msg.id,
                        startX: e.clientX,
                        startY: e.clientY,
                        offset: 0
                      };
                      didSwipeRef.current = false;
                    }}
                    onPointerMove={(e) => {
                      const state = pointerSwipeRef.current;
                      if (!state || state.msgId !== msg.id) return;
                      const dx = e.clientX - state.startX;
                      const dy = e.clientY - state.startY;
                      if (dx > 10 && dx > Math.abs(dy)) {
                        const clamped = Math.min(72, dx);
                        state.offset = clamped;
                        didSwipeRef.current = true;
                        setSwipingMsgId(msg.id);
                        setSwipeOffset(clamped);
                      }
                    }}
                    onPointerUp={() => {
                      const state = pointerSwipeRef.current;
                      if (state && state.msgId === msg.id && state.offset >= 46) {
                        setReplyTo(msg);
                      }
                      pointerSwipeRef.current = null;
                      setSwipingMsgId(null);
                      setSwipeOffset(0);
                      window.setTimeout(() => {
                        didSwipeRef.current = false;
                      }, 60);
                    }}
                    onPointerCancel={() => {
                      pointerSwipeRef.current = null;
                      setSwipingMsgId(null);
                      setSwipeOffset(0);
                      didSwipeRef.current = false;
                    }}
                  >
                    {swipingMsgId === msg.id && swipeOffset > 10 && (
                      <div className="absolute -left-10 top-1/2 -translate-y-1/2 w-8 h-8 rounded-full bg-[#1E6FFF] text-white flex items-center justify-center shadow-md pointer-events-none">
                        <Reply size={16} />
                      </div>
                    )}

                    {/* Quick action buttons */}
                    <div
                      className={`flex items-center gap-0.5 transition ${
                        reactionPickerMsgId === msg.id
                          ? 'opacity-100'
                          : 'opacity-80 sm:opacity-0 sm:group-hover:opacity-100'
                      }`}
                    >
                      {!msg.deleted && (
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            setReactionPickerMsgId((cur) => (cur === msg.id ? null : msg.id));
                          }}
                          className="p-1 rounded-full hover:bg-[var(--bg-surface-variant)] text-[var(--text-secondary)] cursor-pointer"
                          title="React"
                        >
                          <SmilePlus size={14} />
                        </button>
                      )}
                      {!msg.deleted && (
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            setReplyTo(msg);
                          }}
                          className="p-1 rounded-full hover:bg-[var(--bg-surface-variant)] text-[var(--text-secondary)] cursor-pointer"
                          title="Reply"
                        >
                          <Reply size={14} />
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          setReactionPickerMsgId(null);
                          setSelectedMsgActions(msg);
                        }}
                        className="p-1 rounded-full hover:bg-[var(--bg-surface-variant)] text-[var(--text-secondary)] cursor-pointer"
                        title="Options"
                      >
                        <MoreVertical size={14} />
                      </button>
                    </div>

                    {msg.type === 'IMAGE' && !msg.deleted ? (
                      <div
                        className={`max-w-[270px] sm:max-w-[310px] ${
                          isFreshMsg ? 'animate-messenger-pop' : ''
                        }`}
                      >
                        {msg.replyToPreview && (
                          <div className="text-[11px] px-2.5 py-1 rounded-xl mb-1 line-clamp-2 bg-black/15 dark:bg-white/10 text-[var(--text-secondary)]">
                            {msg.replyToPreview}
                          </div>
                        )}
                        <div className="relative rounded-2xl overflow-hidden shadow-md border border-white/15 bg-black/10 group/photo">
                          <img
                            src={resolveImageSrc(msg)}
                            alt="Photo message"
                            onClick={(e) => {
                              e.stopPropagation();
                              setLightboxMsg(msg);
                            }}
                            onContextMenu={(e) => {
                              e.preventDefault();
                              e.stopPropagation();
                              setSelectedMsgActions(msg);
                            }}
                            className="w-full max-h-72 object-cover cursor-pointer transition duration-200 hover:brightness-95 block"
                          />
                          <div className="pointer-events-none absolute bottom-2 right-2 px-2 py-0.5 rounded-full bg-black/60 backdrop-blur-sm text-white text-[10px] flex items-center gap-1 shadow">
                            <span>{formatTimestamp(msg.createdAt)}</span>
                            {isMine &&
                              (msg.isPendingSync ? (
                                <Clock size={11} />
                              ) : !isSeen ? (
                                isDelivered ? (
                                  <CheckCheck size={12} />
                                ) : (
                                  <Check size={12} />
                                )
                              ) : null)}
                          </div>
                        </div>
                      </div>
                    ) : (
                      <div
                        onClick={() => {
                          if (didSwipeRef.current) {
                            didSwipeRef.current = false;
                            return;
                          }
                          setSelectedMsgActions(msg);
                        }}
                        style={isMine ? outgoingBubbleStyle : undefined}
                        className={`px-3 py-2 shadow-sm cursor-pointer select-text transition-transform duration-150 active:scale-[0.98] ${
                          isFreshMsg ? 'animate-messenger-pop' : ''
                        } ${
                          isMine
                            ? 'text-white rounded-2xl rounded-br-sm border border-white/25 shadow-[0_3px_12px_rgba(15,23,42,0.16)]'
                            : 'liquid-glass-bubble text-[var(--text-primary)] rounded-2xl rounded-bl-sm'
                        } ${
                          msg.type === 'TEXT' || msg.deleted ? 'max-w-[260px]' : ''
                        }`}
                      >
                        {msg.replyToPreview && !msg.deleted && (
                          <div
                            className={`text-[10.5px] px-2 py-1 rounded-lg mb-1 line-clamp-2 ${
                              isMine ? 'bg-black/20 text-white/85' : 'bg-black/5 dark:bg-white/10 text-[var(--text-secondary)]'
                            }`}
                          >
                            {msg.replyToPreview}
                          </div>
                        )}

                        {msg.deleted ? (
                          <span className="text-[13px] italic opacity-75">Message deleted</span>
                        ) : msg.type === 'VOICE' ? (
                          <AudioWaveformPlayer
                            mediaData={msg.mediaData}
                            durationMs={msg.audioDurationMs}
                            waveform={msg.waveform}
                            isMine={isMine}
                          />
                        ) : msg.type === 'FILE' ? (
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              if (!didSwipeRef.current) downloadFileMsg(msg);
                            }}
                            className="flex items-center gap-2 text-left cursor-pointer max-w-[216px]"
                          >
                            <FileText size={18} className="shrink-0" />
                            <div className="min-w-0">
                              <div className="text-[12.5px] font-semibold truncate max-w-[168px]">
                                {msg.fileName || 'Attachment'}
                              </div>
                              <div className="text-[10px] opacity-75">
                                {Math.max(1, Math.round((msg.mediaSizeBytes || 1024) / 1024))} KB &bull; Save
                              </div>
                            </div>
                          </button>
                        ) : msg.type === 'CALL' ? (
                          (() => {
                            const isVideoCall = Boolean(msg.isVideo);
                            const cStatus = msg.callStatus || 'ENDED';
                            const talkSec = msg.callDurationSec ?? 0;
                            const ringSec = msg.ringDurationSec ?? 0;
                            const isMissedOrDeclined = cStatus === 'MISSED' || cStatus === 'DECLINED';
                            const isCanceled = cStatus === 'ENDED' && talkSec === 0;
                            const callTitle =
                              cStatus === 'MISSED'
                                ? `Missed ${isVideoCall ? 'video' : 'voice'} call`
                                : cStatus === 'DECLINED'
                                ? `${isVideoCall ? 'Video' : 'Voice'} call declined`
                                : talkSec > 0
                                ? `${isVideoCall ? 'Video' : 'Voice'} call`
                                : `${isVideoCall ? 'Video' : 'Voice'} call canceled`;
                            const callDetail =
                              cStatus === 'MISSED'
                                ? ringSec > 0
                                  ? `No answer • ${formatCallDurationShort(ringSec)}`
                                  : 'No answer'
                                : cStatus === 'DECLINED'
                                ? ringSec > 0
                                  ? `Declined after ${formatCallDurationShort(ringSec)}`
                                  : 'Call declined'
                                : talkSec > 0
                                ? `Talked ${formatCallDurationShort(talkSec)}`
                                : ringSec > 0
                                ? `Cut after ${formatCallDurationShort(ringSec)}`
                                : 'Canceled';

                            return (
                              <div className="flex items-center gap-2 min-w-[168px] max-w-[224px]">
                                <div
                                  className={`w-7 h-7 rounded-full flex items-center justify-center shrink-0 ${
                                    isMine
                                      ? isMissedOrDeclined
                                        ? 'bg-red-500/30 text-white'
                                        : 'bg-white/20 text-white'
                                      : isMissedOrDeclined
                                      ? 'bg-red-500/15 text-red-500'
                                      : 'bg-[#1E6FFF]/12 text-[#1E6FFF]'
                                  }`}
                                >
                                  {isMissedOrDeclined ? (
                                    <PhoneMissed size={14} />
                                  ) : isCanceled ? (
                                    <PhoneOff size={14} />
                                  ) : isVideoCall ? (
                                    <Video size={14} />
                                  ) : (
                                    <Phone size={14} />
                                  )}
                                </div>
                                <div className="flex-1 min-w-0">
                                  <div className="text-[11.5px] font-bold leading-tight">{callTitle}</div>
                                  <div
                                    className={`text-[10px] leading-tight mt-0.5 ${
                                      isMine
                                        ? 'text-white/85'
                                        : isMissedOrDeclined
                                        ? 'text-red-500 font-medium'
                                        : 'text-[var(--text-secondary)]'
                                    }`}
                                  >
                                    {callDetail}
                                  </div>
                                </div>
                                {!isGroup && peerUser && !isPendingRequest && (
                                  <button
                                    type="button"
                                    onClick={(e) => {
                                      e.stopPropagation();
                                      onStartCall(peerUser, chatId, isVideoCall);
                                    }}
                                    className={`px-2 py-0.5 rounded-full text-[10px] font-bold shrink-0 cursor-pointer transition active:scale-95 ${
                                      isMine
                                        ? 'bg-white/22 hover:bg-white/32 text-white'
                                        : 'bg-[#1E6FFF] hover:bg-[#1558D6] text-white'
                                    }`}
                                  >
                                    Call
                                  </button>
                                )}
                              </div>
                            );
                          })()
                        ) : (
                          <p className="text-[13.5px] whitespace-pre-wrap break-words leading-snug">
                            {msg.text}
                          </p>
                        )}

                        <div
                          className={`mt-0.5 flex items-center justify-end gap-1 text-[9.5px] ${
                            isMine ? 'text-white/75' : 'text-[var(--text-secondary)]'
                          }`}
                        >
                          <span>{formatTimestamp(msg.createdAt)}</span>
                          {isMine &&
                            (msg.isPendingSync ? (
                              <Clock size={12} />
                            ) : !isSeen ? (
                              isDelivered ? (
                                <CheckCheck size={13} />
                              ) : (
                                <Check size={13} />
                              )
                            ) : null)}
                        </div>
                      </div>
                    )}

                    {!isMine && !msg.deleted && (
                      <div
                        className={`flex items-center gap-0.5 transition ${
                          reactionPickerMsgId === msg.id
                            ? 'opacity-100'
                            : 'opacity-80 sm:opacity-0 sm:group-hover:opacity-100'
                        }`}
                      >
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            setReactionPickerMsgId((cur) => (cur === msg.id ? null : msg.id));
                          }}
                          className="p-1 rounded-full hover:bg-[var(--bg-surface-variant)] text-[var(--text-secondary)] cursor-pointer"
                          title="React"
                        >
                          <SmilePlus size={14} />
                        </button>
                        <button
                          type="button"
                          onClick={() => setReplyTo(msg)}
                          className="p-1 rounded-full hover:bg-[var(--bg-surface-variant)] text-[var(--text-secondary)] cursor-pointer"
                          title="Reply"
                        >
                          <Reply size={14} />
                        </button>
                        <button
                          type="button"
                          onClick={() => setReportTarget(msg)}
                          className="p-1 rounded-full hover:bg-red-500/15 text-red-500 cursor-pointer"
                          title="Report"
                        >
                          <Flag size={14} />
                        </button>
                      </div>
                    )}
                  </div>

                  {/* Inline Floating Messenger 7-Emoji Picker */}
                  {reactionPickerMsgId === msg.id && !msg.deleted && (
                    <div
                      onClick={(e) => e.stopPropagation()}
                      className={`mt-1 px-1.5 py-1 rounded-full bg-[var(--bg-surface)] border border-[var(--border-subtle)] shadow-lg flex items-center gap-0.5 ${
                        isMine ? 'self-end' : 'self-start'
                      }`}
                    >
                      {MESSENGER_REACTIONS.map((rx) => {
                        const isMineRx = msg.reactions?.[currentUser.uid] === rx.emoji;
                        return (
                          <button
                            key={rx.label}
                            type="button"
                            title={rx.label}
                            onClick={() => {
                              setReactionPickerMsgId(null);
                              playReactionPop();
                              void toggleMessageReaction(chatId, msg.id, msg.reactions, rx.emoji);
                            }}
                            className={`w-8 h-8 rounded-full flex items-center justify-center text-base transition cursor-pointer hover:scale-125 ${
                              isMineRx ? 'bg-[#1E6FFF]/18 ring-1 ring-[#1E6FFF]' : 'hover:bg-[var(--bg-surface-variant)]'
                            }`}
                          >
                            {rx.emoji}
                          </button>
                        );
                      })}
                    </div>
                  )}

                  {/* Grouped Reaction Pills */}
                  {!msg.deleted &&
                    msg.reactions &&
                    Object.keys(msg.reactions).length > 0 &&
                    (() => {
                      const counts = new Map<string, number>();
                      Object.values(msg.reactions!).forEach((emoji) => {
                        if (emoji) counts.set(emoji, (counts.get(emoji) || 0) + 1);
                      });
                      const entries = Array.from(counts.entries());
                      if (entries.length === 0) return null;
                      const myEmoji = msg.reactions?.[currentUser.uid];
                      return (
                        <div className={`mt-1 flex flex-wrap gap-1 ${isMine ? 'justify-end' : 'justify-start'}`}>
                          {entries.map(([emoji, count]) => {
                            const active = myEmoji === emoji;
                            return (
                              <button
                                key={emoji}
                                type="button"
                                onClick={(e) => {
                                  e.stopPropagation();
                                  void toggleMessageReaction(chatId, msg.id, msg.reactions, emoji);
                                }}
                                className={`px-2 py-0.5 rounded-full text-[11px] font-semibold flex items-center gap-1 border shadow-xs cursor-pointer transition ${
                                  active
                                    ? 'bg-[#1E6FFF]/15 border-[#1E6FFF]/50 text-[#1E6FFF]'
                                    : 'bg-[var(--bg-surface)] border-[var(--border-subtle)] text-[var(--text-primary)]'
                                }`}
                              >
                                <span>{emoji}</span>
                                {count > 1 && <span>{count}</span>}
                              </button>
                            );
                          })}
                        </div>
                      );
                    })()}
                  {isMine && msg.id === lastSeenOutgoingMsgId && (() => {
                    const seenUid = (msg.seenBy || []).find((u) => u !== currentUser.uid) || peerUid;
                    const seenProf = (seenUid && usersCache[seenUid]) || peerUser;
                    const sName = seenProf?.displayName || 'Seen';
                    const sData = seenProf?.avatarData || '';
                    const sSrc =
                      sData && (sData.startsWith('http') || sData.startsWith('data:'))
                        ? sData
                        : sData
                        ? `data:image/jpeg;base64,${sData}`
                        : '';
                    return (
                      <div className="mt-1 mr-0.5 flex items-center justify-end" title={`Seen by ${sName}`}>
                        {sSrc ? (
                          <img
                            src={sSrc}
                            alt={`Seen by ${sName}`}
                            className="w-4 h-4 rounded-full object-cover ring-1 ring-white/50 dark:ring-slate-900"
                          />
                        ) : (
                          <span className="w-4 h-4 rounded-full connectro-gradient text-white text-[8px] font-bold flex items-center justify-center">
                            {sName[0]?.toUpperCase() || 'S'}
                          </span>
                        )}
                      </div>
                    );
                  })()}
                </div>
              );
            })}

            {hasMoreOlder && messages.length >= 30 && (
              <div className="flex justify-center py-2">
                <button
                  type="button"
                  disabled={loadingOlder}
                  onClick={handleLoadOlder}
                  className="px-4 py-1.5 rounded-full border border-[var(--border-subtle)] text-xs font-semibold hover:bg-[var(--bg-surface-variant)] cursor-pointer"
                >
                  {loadingOlder ? 'Loading...' : 'Load older messages'}
                </button>
              </div>
            )}
          </>
        )}
      </div>

      {/* 3. Bottom Compact Liquid Glass Composer */}
      <footer className="shrink-0 px-3 sm:px-5 pb-2.5 pt-1.5 z-20">
        <div>
          {replyTo && (
          <div className="mb-1.5 px-4 py-2 rounded-2xl liquid-glass flex items-center gap-3 animate-liquid-fade">
            <Reply size={16} className="text-[#1E6FFF] shrink-0" />
            <div className="flex-1 min-w-0">
              <div className="text-xs font-semibold">Replying to {replyTo.senderName}</div>
              <div className="text-xs text-[var(--text-secondary)] truncate">
                {replyTo.text || replyTo.type}
              </div>
            </div>
            <button
              type="button"
              onClick={() => setReplyTo(null)}
              className="w-7 h-7 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
            >
              <X size={14} />
            </button>
          </div>
        )}

        {recMode === 'TAP' ? (
          /* Single-Tap Hands-Free Animated Voice Studio */
          <div className="p-4 rounded-3xl liquid-glass-strong space-y-3">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <span className="w-2.5 h-2.5 rounded-full bg-[#22C55E] animate-pulse" />
                <span className="text-xs font-bold text-[#1E6FFF]">Recording Voice</span>
              </div>
              <span className="px-3 py-1 rounded-xl bg-[#1E6FFF]/15 text-[#1E6FFF] font-bold text-sm">
                {formatDurationMs(recDuration)}
              </span>
            </div>

            <div className="h-11 flex items-center gap-1 px-2">
              {recBars.map((amp, i) => (
                <div
                  key={i}
                  style={{ height: `${Math.max(18, amp)}%` }}
                  className="flex-1 rounded-full bg-gradient-to-t from-[#1E6FFF] to-[#00C2A8] transition-all duration-75"
                />
              ))}
            </div>

            <div className="flex items-center justify-between pt-1">
              <button
                type="button"
                onClick={cancelVoice}
                className="w-11 h-11 rounded-full bg-red-500/15 text-red-500 hover:bg-red-500/25 flex items-center justify-center cursor-pointer"
                aria-label="Cancel voice recording"
              >
                <Trash2 size={18} />
              </button>

              <div className="relative flex items-center justify-center">
                <span
                  style={{ transform: `scale(${1.1 + recLevel * 0.4})` }}
                  className="absolute w-12 h-12 rounded-full bg-[#1E6FFF]/25 transition-transform duration-75"
                />
                <div className="w-11 h-11 rounded-full connectro-gradient text-white flex items-center justify-center shadow-md">
                  <Mic size={20} />
                </div>
              </div>

              <button
                type="button"
                onClick={finishAndSendVoice}
                className="px-5 h-11 rounded-full bg-[#1E6FFF] hover:bg-[#1558D6] text-white font-semibold text-sm flex items-center gap-2 shadow-md cursor-pointer"
              >
                <Send size={16} />
                <span>Send Voice</span>
              </button>
            </div>
          </div>
        ) : (
          <form onSubmit={handleSendText} className="px-2 py-1.5 rounded-full liquid-glass-strong flex items-center gap-1.5">
            {recMode === 'HOLD' ? (
              <div
                className={`flex-1 h-10 rounded-full px-3.5 flex items-center gap-2.5 ${
                  willCancelHold ? 'bg-red-500/15 text-red-600' : 'bg-[#1E6FFF]/12 text-[#1E6FFF]'
                }`}
              >
                <span
                  className={`w-2.5 h-2.5 rounded-full animate-pulse ${
                    willCancelHold ? 'bg-red-500' : 'bg-[#22C55E]'
                  }`}
                />
                <span className="font-bold text-xs">{formatDurationMs(recDuration)}</span>
                <div className="flex-1 h-6 flex items-center gap-[2px]">
                  {recBars.slice(-18).map((amp, i) => (
                    <div
                      key={i}
                      style={{ height: `${Math.max(20, amp)}%` }}
                      className={`flex-1 rounded-full ${willCancelHold ? 'bg-red-500/75' : 'bg-[#1E6FFF]/80'}`}
                    />
                  ))}
                </div>
                <span className="text-[11px] font-medium whitespace-nowrap">
                  {willCancelHold ? 'Release to cancel' : '< Slide to cancel'}
                </span>
              </div>
            ) : (
              <>
                {/* 1. Camera */}
                <label
                  title="Take photo"
                  className="w-[34px] h-[34px] rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer shrink-0"
                  style={{ color: activeTheme.accent }}
                >
                  <Camera size={16} />
                  <input
                    type="file"
                    accept="image/*"
                    capture="environment"
                    className="hidden"
                    onChange={handlePickImage}
                  />
                </label>
                {/* 2. Gallery */}
                <label
                  title="Send photo from gallery"
                  className="w-[34px] h-[34px] rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer shrink-0"
                  style={{ color: activeTheme.accent }}
                >
                  <ImageIcon size={16} />
                  <input type="file" accept="image/*" className="hidden" onChange={handlePickImage} />
                </label>
                {/* 3. Voice */}
                <button
                  type="button"
                  onPointerDown={onMicPointerDown}
                  onPointerMove={onMicPointerMove}
                  onPointerUp={onMicPointerUp}
                  onPointerCancel={cancelVoice}
                  title="Tap or hold to record voice message"
                  className="w-[34px] h-[34px] rounded-full liquid-glass-icon flex items-center justify-center shrink-0 transition-colors touch-none select-none cursor-pointer"
                  style={{ color: activeTheme.accent }}
                >
                  <Mic size={16} />
                </button>
                {/* 4. Message */}
                <input
                  type="text"
                  value={inputText}
                  onChange={(e) => handleTyping(e.target.value)}
                  placeholder="Message..."
                  className="flex-1 min-w-0 px-2.5 py-1.5 rounded-full bg-transparent text-[13.5px] focus:outline-none"
                />
              </>
            )}

            {/* 5. Reaction (or Hold-rec cancel / Send button when typing) */}
            {recMode === 'HOLD' ? (
              <button
                type="button"
                onPointerDown={onMicPointerDown}
                onPointerMove={onMicPointerMove}
                onPointerUp={onMicPointerUp}
                onPointerCancel={cancelVoice}
                style={{
                  transform: `translateX(${Math.max(-110, holdDragX)}px) scale(${1.12 + recLevel * 0.22})`
                }}
                className={`w-[34px] h-[34px] rounded-full text-white flex items-center justify-center shrink-0 shadow-md transition-colors touch-none select-none cursor-pointer ${
                  willCancelHold ? 'bg-red-500' : 'bg-[#22C55E]'
                }`}
              >
                {willCancelHold ? <Trash2 size={16} /> : <Mic size={16} />}
              </button>
            ) : inputText.trim() ? (
              <button
                type="submit"
                style={outgoingBubbleStyle}
                className="w-[34px] h-[34px] rounded-full text-white flex items-center justify-center shrink-0 shadow-md border border-white/30 cursor-pointer active:scale-95 transition"
                aria-label="Send message"
              >
                <Send size={15} />
              </button>
            ) : (
              <button
                type="button"
                onClick={handleSendQuickEmoji}
                title={`Send ${quickEmojiVal}`}
                aria-label={`Send quick reaction ${quickEmojiVal}`}
                className="w-[34px] h-[34px] rounded-full liquid-glass-icon flex items-center justify-center text-[17px] shrink-0 cursor-pointer active:scale-90 transition"
              >
                {quickEmojiVal}
              </button>
            )}
          </form>
        )}
        </div>
      </footer>

      {/* Full-Screen Black Photo Viewer (Floating Liquid Glass Bars) */}
      {lightboxMsg && (
        <div
          onClick={() => setLightboxMsg(null)}
          className="fixed inset-0 z-50 bg-black flex flex-col select-none animate-liquid-fade"
        >
          {/* Floating Liquid Glass Top Bar */}
          <div
            onClick={(e) => e.stopPropagation()}
            className="shrink-0 px-3 sm:px-6 pt-3 pb-1 z-20"
          >
            <div className="max-w-5xl mx-auto flex items-center justify-between gap-3 px-3.5 py-2.5 rounded-2xl bg-slate-900/60 backdrop-blur-xl border border-white/20 text-white shadow-2xl">
              <div className="flex items-center gap-3 min-w-0">
                <button
                  type="button"
                  onClick={() => setLightboxMsg(null)}
                  className="w-9 h-9 rounded-full bg-white/15 hover:bg-white/25 border border-white/25 text-white flex items-center justify-center cursor-pointer transition shrink-0"
                  title="Close (Esc)"
                  aria-label="Close viewer"
                >
                  <ArrowLeft size={17} />
                </button>
                <AvatarView
                  avatarData={
                    lightboxMsg.senderId === currentUser.uid
                      ? currentUser.avatarData
                      : usersCache[lightboxMsg.senderId]?.avatarData || peerUser?.avatarData || ''
                  }
                  displayName={
                    lightboxMsg.senderId === currentUser.uid
                      ? currentUser.displayName
                      : lightboxMsg.senderName || headerTitle || 'Photo'
                  }
                  size="sm"
                />
                <div className="min-w-0">
                  <div className="text-sm font-bold truncate">
                    {lightboxMsg.senderId === currentUser.uid
                      ? 'You'
                      : lightboxMsg.senderName || headerTitle || 'Photo'}
                  </div>
                  <div className="text-[11px] text-white/70">
                    {formatTimestamp(lightboxMsg.createdAt)}
                  </div>
                </div>
              </div>

              <div className="flex items-center gap-2 relative shrink-0">
                <button
                  type="button"
                  onClick={() => setLightboxZoom((z) => (z > 1 ? 1 : 2))}
                  className="w-9 h-9 rounded-full bg-white/15 hover:bg-white/25 border border-white/20 text-white flex items-center justify-center cursor-pointer transition"
                  title={lightboxZoom > 1 ? 'Reset zoom' : 'Zoom in'}
                  aria-label="Toggle zoom"
                >
                  {lightboxZoom > 1 ? <ZoomOut size={17} /> : <ZoomIn size={17} />}
                </button>

                <button
                  type="button"
                  disabled={downloadingPhoto}
                  onClick={() => downloadImageMsg(lightboxMsg)}
                  className="px-3 sm:px-4 h-9 rounded-full bg-[#1E6FFF]/85 hover:bg-[#1E6FFF] border border-white/30 disabled:opacity-60 text-white text-xs font-bold shadow-lg flex items-center gap-1.5 cursor-pointer transition"
                  title="Download / Save"
                >
                  <Download size={15} />
                  <span className="hidden sm:inline">{downloadingPhoto ? 'Saving...' : 'Download / Save'}</span>
                </button>

                <button
                  type="button"
                  onClick={() => {
                    const target = lightboxMsg;
                    setLightboxMsg(null);
                    setSelectedForwardIds([]);
                    setForwardSearch('');
                    setForwardNote('');
                    setForwardTarget(target);
                  }}
                  className="hidden sm:flex px-3 h-9 rounded-full bg-white/15 hover:bg-white/25 border border-white/20 text-white text-xs font-semibold items-center gap-1.5 cursor-pointer transition"
                  title="Forward photo"
                >
                  <Forward size={15} />
                  <span>Forward</span>
                </button>

                <button
                  type="button"
                  onClick={() => {
                    const target = lightboxMsg;
                    setLightboxMsg(null);
                    setReplyTo(target);
                  }}
                  className="hidden sm:flex px-3 h-9 rounded-full bg-white/15 hover:bg-white/25 border border-white/20 text-white text-xs font-semibold items-center gap-1.5 cursor-pointer transition"
                  title="Reply to photo"
                >
                  <Reply size={15} />
                  <span>Reply</span>
                </button>

                <div className="relative">
                  <button
                    type="button"
                    onClick={() => setLightboxMenuOpen((v) => !v)}
                    className="w-9 h-9 rounded-full bg-white/15 hover:bg-white/25 border border-white/20 text-white flex items-center justify-center cursor-pointer transition"
                    title="More options"
                    aria-label="Photo options"
                  >
                    <MoreVertical size={17} />
                  </button>

                  {lightboxMenuOpen && (
                    <div className="absolute right-0 top-11 w-48 rounded-2xl bg-slate-900/95 backdrop-blur-xl border border-white/20 text-white shadow-2xl py-1.5 z-50">
                      <button
                        type="button"
                        onClick={() => {
                          setLightboxMenuOpen(false);
                          downloadImageMsg(lightboxMsg);
                        }}
                        className="w-full px-3.5 py-2 text-left text-xs font-semibold hover:bg-white/10 flex items-center gap-2.5 cursor-pointer"
                      >
                        <Download size={15} />
                        <span>Save / Download</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          const target = lightboxMsg;
                          setLightboxMenuOpen(false);
                          setLightboxMsg(null);
                          setSelectedForwardIds([]);
                          setForwardSearch('');
                          setForwardNote('');
                          setForwardTarget(target);
                        }}
                        className="w-full px-3.5 py-2 text-left text-xs font-semibold hover:bg-white/10 flex items-center gap-2.5 cursor-pointer"
                      >
                        <Forward size={15} />
                        <span>Forward</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          const target = lightboxMsg;
                          setLightboxMenuOpen(false);
                          setLightboxMsg(null);
                          setReplyTo(target);
                        }}
                        className="w-full px-3.5 py-2 text-left text-xs font-semibold hover:bg-white/10 flex items-center gap-2.5 cursor-pointer"
                      >
                        <Reply size={15} />
                        <span>Reply</span>
                      </button>
                      {lightboxMsg.senderId === currentUser.uid && !lightboxMsg.deleted && (
                        <button
                          type="button"
                          onClick={() => {
                            const targetId = lightboxMsg.id;
                            setLightboxMenuOpen(false);
                            setLightboxMsg(null);
                            deleteMessage(chatId, targetId);
                          }}
                          className="w-full px-3.5 py-2 text-left text-xs font-semibold text-red-400 hover:bg-red-500/15 flex items-center gap-2.5 cursor-pointer"
                        >
                          <Trash2 size={15} />
                          <span>Delete for everyone</span>
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => {
                          const targetId = lightboxMsg.id;
                          setLightboxMenuOpen(false);
                          setLightboxMsg(null);
                          handleDeleteForMe(targetId);
                        }}
                        className="w-full px-3.5 py-2 text-left text-xs font-semibold text-red-400 hover:bg-red-500/15 flex items-center gap-2.5 cursor-pointer"
                      >
                        <Trash2 size={15} />
                        <span>Delete for me</span>
                      </button>
                    </div>
                  )}
                </div>
              </div>
            </div>
          </div>

          {/* Full-page centered photo stage */}
          <div className="flex-1 min-h-0 flex items-center justify-center overflow-auto p-2 sm:p-8">
            <img
              src={resolveImageSrc(lightboxMsg)}
              alt="Full resolution photo"
              onClick={(e) => {
                e.stopPropagation();
                setLightboxMenuOpen(false);
                setLightboxZoom((z) => (z > 1 ? 1 : 1.75));
              }}
              style={{
                transform: `scale(${lightboxZoom})`,
                transformOrigin: 'center center'
              }}
              className="max-w-full max-h-full object-contain rounded-lg shadow-2xl transition-transform duration-200 cursor-zoom-in"
            />
          </div>

          {/* Floating Liquid Glass Mobile Action Bar (Safely above system nav bar) */}
          <div
            onClick={(e) => e.stopPropagation()}
            className="sm:hidden shrink-0 px-3.5 pt-2 pb-[max(1.25rem,env(safe-area-inset-bottom))]"
          >
            <div className="flex items-center gap-2 p-2 rounded-3xl bg-slate-900/65 backdrop-blur-xl border border-white/20 text-white shadow-2xl">
              <button
                type="button"
                disabled={downloadingPhoto}
                onClick={() => downloadImageMsg(lightboxMsg)}
                className="flex-[1.2] h-11 flex items-center justify-center gap-1.5 px-4 rounded-2xl bg-gradient-to-r from-[#1E6FFF] to-[#00C2A8] border border-white/30 text-xs font-bold cursor-pointer"
              >
                <Download size={15} />
                <span>{downloadingPhoto ? 'Saving...' : 'Save'}</span>
              </button>
              <button
                type="button"
                onClick={() => {
                  const target = lightboxMsg;
                  setLightboxMsg(null);
                  setSelectedForwardIds([]);
                  setForwardSearch('');
                  setForwardNote('');
                  setForwardTarget(target);
                }}
                className="flex-1 h-11 flex items-center justify-center gap-1.5 px-3 rounded-2xl bg-white/15 border border-white/20 text-xs font-semibold cursor-pointer"
              >
                <Forward size={15} />
                <span>Forward</span>
              </button>
              <button
                type="button"
                onClick={() => {
                  const target = lightboxMsg;
                  setLightboxMsg(null);
                  setReplyTo(target);
                }}
                className="flex-1 h-11 flex items-center justify-center gap-1.5 px-3 rounded-2xl bg-white/15 border border-white/20 text-xs font-semibold cursor-pointer"
              >
                <Reply size={15} />
                <span>Reply</span>
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Group Members Modal */}
      {showMembers && chat && (
        <div className="fixed inset-0 z-50 bg-black/55 flex items-center justify-center p-4">
          <div className="w-full max-w-sm bg-[var(--bg-surface)] rounded-3xl p-5 border border-[var(--border-subtle)] space-y-3">
            <div className="flex items-center justify-between">
              <h3 className="font-bold">{chat.title} ({chat.memberUids.length})</h3>
              <button type="button" onClick={() => setShowMembers(false)} className="cursor-pointer">
                <X size={18} />
              </button>
            </div>
            <div className="max-h-64 overflow-y-auto space-y-2">
              {chat.memberUids.map((uid) => {
                const m = usersCache[uid];
                return (
                  <button
                    key={uid}
                    type="button"
                    onClick={() => {
                      setShowMembers(false);
                      onOpenUserProfile(uid);
                    }}
                    className="w-full flex items-center gap-3 p-2 rounded-xl hover:bg-[var(--bg-surface-variant)] text-left cursor-pointer"
                  >
                    <AvatarView avatarData={m?.avatarData} displayName={m?.displayName || uid} size="sm" isOnline={isActuallyOnline(m)} />
                    <div className="min-w-0 flex-1">
                      <NameWithBadge
                        name={m?.displayName || 'User'}
                        verified={m?.verified}
                        className="text-sm font-semibold block"
                        badgeSize={13}
                      />
                      <div className="text-xs text-[var(--text-secondary)]">@{m?.username || uid.slice(0, 8)}</div>
                    </div>
                  </button>
                );
              })}
            </div>
          </div>
        </div>
      )}

      {/* In-Chat Call History Modal */}
      {showCallHistory && (
        <div
          className="fixed inset-0 z-50 bg-black/45 backdrop-blur-sm flex items-center justify-center p-4 animate-liquid-fade"
          onClick={() => setShowCallHistory(false)}
        >
          <div
            className="w-full max-w-md max-h-[82vh] flex flex-col liquid-glass-strong rounded-3xl p-5 shadow-2xl space-y-3 animate-liquid-pop"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2 min-w-0">
                <History size={18} className="text-[#1E6FFF] shrink-0" />
                <div className="min-w-0">
                  <h3 className="font-bold text-base truncate">
                    {headerTitle ? `Calls with ${headerTitle}` : 'Call History'}
                  </h3>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setShowCallHistory(false)}
                className="w-8 h-8 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer shrink-0"
                aria-label="Close"
              >
                <X size={16} />
              </button>
            </div>

            <div className="overflow-y-auto pr-1">
              <CallHistoryList
                calls={callHistory.filter(
                  (c) =>
                    c.chatId === chatId ||
                    (!isGroup && Boolean(peerUid) && c.memberUids.includes(peerUid))
                )}
                currentUid={currentUser.uid}
                usersCache={usersCache}
                filter={chatCallFilter}
                onChangeFilter={setChatCallFilter}
                onStartCall={
                  !isPendingRequest
                    ? (target, cId, isVideo) => {
                        setShowCallHistory(false);
                        onStartCall(target, cId || chatId, isVideo);
                      }
                    : undefined
                }
                emptyHint="No audio or video calls recorded in this conversation yet."
              />
            </div>
          </div>
        </div>
      )}

      {/* Report Modal */}
      {reportTarget && (
        <div className="fixed inset-0 z-50 bg-black/55 flex items-center justify-center p-4">
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              const target = usersCache[reportTarget.senderId] || peerUser;
              if (target) {
                await reportUser({
                  reportedUid: target.uid,
                  reportedUsername: target.username,
                  reason: reportReason,
                  details: reportDetails,
                  chatId,
                  messageId: reportTarget.id
                });
              }
              setReportTarget(null);
              setReportDetails('');
            }}
            className="w-full max-w-sm bg-[var(--bg-surface)] rounded-3xl p-5 border border-[var(--border-subtle)] space-y-3"
          >
            <h3 className="font-bold">Report Account / Message</h3>
            <input
              type="text"
              value={reportReason}
              onChange={(e) => setReportReason(e.target.value)}
              className="w-full px-3 py-2 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm"
              required
            />
            <textarea
              rows={3}
              value={reportDetails}
              onChange={(e) => setReportDetails(e.target.value)}
              placeholder="Additional details..."
              className="w-full px-3 py-2 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm"
            />
            <div className="flex gap-2 justify-end">
              <button type="button" onClick={() => setReportTarget(null)} className="px-4 py-2 text-sm cursor-pointer">
                Cancel
              </button>
              <button type="submit" className="px-4 py-2 rounded-xl bg-red-500 text-white text-sm font-semibold cursor-pointer">
                Submit Report
              </button>
            </div>
          </form>
        </div>
      )}
      {/* Compact Messenger-style Solid Bottom Sheet for Message Actions */}
      {selectedMsgActions && (
        <div
          className="fixed inset-0 z-50 bg-black/55 flex items-end sm:items-center justify-center sm:p-4"
          onClick={() => setSelectedMsgActions(null)}
        >
          <div
            className="w-full sm:max-w-sm bg-[var(--bg-surface)] border-t sm:border border-[var(--border-subtle)] rounded-t-3xl sm:rounded-3xl p-3.5 pb-[max(0.9rem,env(safe-area-inset-bottom))] shadow-2xl space-y-2"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="w-9 h-1 rounded-full bg-[var(--border-subtle)] mx-auto sm:hidden" />

            {/* Compact snippet */}
            <div className="px-2.5 py-2 rounded-xl bg-[var(--bg-surface-variant)] border border-[var(--border-subtle)] flex items-center justify-between gap-2">
              <div className="min-w-0">
                <div className="text-[11px] font-bold text-[#1E6FFF] truncate">
                  {selectedMsgActions.senderId === currentUser.uid
                    ? 'You'
                    : selectedMsgActions.senderName || 'Connectro User'}
                </div>
                <div className="text-xs text-[var(--text-secondary)] truncate">
                  {selectedMsgActions.deleted
                    ? 'Message deleted'
                    : selectedMsgActions.type === 'IMAGE'
                    ? 'Photo message'
                    : selectedMsgActions.type === 'VOICE'
                    ? 'Voice note'
                    : selectedMsgActions.type === 'FILE'
                    ? selectedMsgActions.fileName || 'Attachment'
                    : selectedMsgActions.text}
                </div>
              </div>
              <button
                type="button"
                onClick={() => setSelectedMsgActions(null)}
                className="w-6 h-6 rounded-full bg-[var(--bg-surface)] flex items-center justify-center cursor-pointer shrink-0"
                aria-label="Close"
              >
                <X size={14} />
              </button>
            </div>

            {/* Messenger 7-Emoji Reactions Strip */}
            {!selectedMsgActions.deleted && (
              <div className="flex items-center justify-between px-1.5 py-1.5 rounded-2xl bg-[var(--bg-surface-variant)] border border-[var(--border-subtle)]">
                {MESSENGER_REACTIONS.map((rx) => {
                  const active = selectedMsgActions.reactions?.[currentUser.uid] === rx.emoji;
                  return (
                    <button
                      key={rx.label}
                      type="button"
                      title={rx.label}
                      onClick={() => {
                        const target = selectedMsgActions;
                        setSelectedMsgActions(null);
                        void toggleMessageReaction(chatId, target.id, target.reactions, rx.emoji);
                      }}
                      className={`w-9 h-9 rounded-full flex items-center justify-center text-lg transition cursor-pointer hover:scale-115 ${
                        active ? 'bg-[#1E6FFF]/18 ring-1 ring-[#1E6FFF]' : 'hover:bg-[var(--bg-surface)]'
                      }`}
                    >
                      {rx.emoji}
                    </button>
                  );
                })}
              </div>
            )}

            {/* Compact horizontal quick actions */}
            {!selectedMsgActions.deleted && (
              <div className="flex items-center justify-around py-1">
                <button
                  type="button"
                  onClick={() => {
                    setReplyTo(selectedMsgActions);
                    setSelectedMsgActions(null);
                  }}
                  className="flex flex-col items-center gap-1 text-[11px] font-semibold cursor-pointer group"
                >
                  <span className="w-9 h-9 rounded-full bg-[#1E6FFF]/15 text-[#1E6FFF] group-hover:bg-[#1E6FFF]/25 flex items-center justify-center transition">
                    <Reply size={16} />
                  </span>
                  <span>Reply</span>
                </button>

                <button
                  type="button"
                  onClick={() => {
                    const target = selectedMsgActions;
                    setSelectedMsgActions(null);
                    setSelectedForwardIds([]);
                    setForwardSearch('');
                    setForwardNote('');
                    setForwardTarget(target);
                  }}
                  className="flex flex-col items-center gap-1 text-[11px] font-semibold cursor-pointer group"
                >
                  <span className="w-9 h-9 rounded-full bg-cyan-500/15 text-cyan-600 dark:text-cyan-400 group-hover:bg-cyan-500/25 flex items-center justify-center transition">
                    <Forward size={16} />
                  </span>
                  <span>Forward</span>
                </button>

                {selectedMsgActions.type === 'IMAGE' && (
                  <button
                    type="button"
                    onClick={() => {
                      const target = selectedMsgActions;
                      setSelectedMsgActions(null);
                      downloadImageMsg(target);
                    }}
                    className="flex flex-col items-center gap-1 text-[11px] font-semibold cursor-pointer group"
                  >
                    <span className="w-9 h-9 rounded-full bg-emerald-500/15 text-emerald-600 dark:text-emerald-400 group-hover:bg-emerald-500/25 flex items-center justify-center transition">
                      <Download size={16} />
                    </span>
                    <span>Save</span>
                  </button>
                )}

                {(selectedMsgActions.text || selectedMsgActions.fileName) && (
                  <button
                    type="button"
                    onClick={() => {
                      navigator.clipboard.writeText(
                        selectedMsgActions.text || selectedMsgActions.fileName || ''
                      );
                      showToast('Message text copied');
                      setSelectedMsgActions(null);
                    }}
                    className="flex flex-col items-center gap-1 text-[11px] font-semibold cursor-pointer group"
                  >
                    <span className="w-9 h-9 rounded-full bg-[var(--bg-surface-variant)] text-[var(--text-primary)] flex items-center justify-center transition">
                      <Copy size={16} />
                    </span>
                    <span>Copy</span>
                  </button>
                )}
              </div>
            )}

            <div className="h-px bg-[var(--border-subtle)]" />

            {/* Compact bottom action rows */}
            <div className="space-y-1.5">
              {selectedMsgActions.senderId === currentUser.uid && !selectedMsgActions.deleted && (
                <button
                  type="button"
                  onClick={() => {
                    deleteMessage(chatId, selectedMsgActions.id);
                    setSelectedMsgActions(null);
                  }}
                  className="w-full flex items-center gap-2.5 px-3 py-2 rounded-xl bg-red-500/12 hover:bg-red-500/20 text-left transition text-red-500 cursor-pointer"
                >
                  <Trash2 size={16} className="shrink-0" />
                  <span className="text-xs font-semibold">Delete for everyone</span>
                </button>
              )}

              <button
                type="button"
                onClick={() => handleDeleteForMe(selectedMsgActions.id)}
                className="w-full flex items-center gap-2.5 px-3 py-2 rounded-xl bg-[var(--bg-surface-variant)] hover:opacity-90 text-left transition text-red-500 cursor-pointer"
              >
                <Trash2 size={16} className="shrink-0" />
                <span className="text-xs font-semibold">Delete for me</span>
              </button>

              {selectedMsgActions.senderId !== currentUser.uid && (
                <button
                  type="button"
                  onClick={() => {
                    setReportTarget(selectedMsgActions);
                    setSelectedMsgActions(null);
                  }}
                  className="w-full flex items-center gap-2.5 px-3 py-2 rounded-xl bg-[var(--bg-surface-variant)] hover:opacity-90 text-left transition cursor-pointer"
                >
                  <Flag size={16} className="shrink-0 text-red-500" />
                  <span className="text-xs font-semibold text-red-500">Report message</span>
                </button>
              )}
            </div>
          </div>
        </div>
      )}

      {/* Dedicated Full-Page Forward Screen */}
      {forwardTarget && (
        <div className="fixed inset-0 z-50 bg-[var(--bg-primary)] flex flex-col">
          {/* Header */}
          <div className="shrink-0 border-b border-[var(--border-subtle)] bg-[var(--bg-surface)] px-4 py-3">
            <div className="max-w-2xl mx-auto flex items-center justify-between gap-3">
              <div className="flex items-center gap-3 min-w-0">
                <button
                  type="button"
                  onClick={() => setForwardTarget(null)}
                  className="w-9 h-9 rounded-full bg-[var(--bg-surface-variant)] flex items-center justify-center cursor-pointer shrink-0"
                  aria-label="Back"
                >
                  <ArrowLeft size={18} />
                </button>
                <div className="min-w-0">
                  <h3 className="font-bold text-base truncate">Forward Message</h3>
                  <p className="text-xs text-[var(--text-secondary)]">
                    {selectedForwardIds.length === 0
                      ? 'Select one or more recipients'
                      : `${selectedForwardIds.length} selected`}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => {
                  const shareText = forwardTarget.text || forwardTarget.fileName || '';
                  if (navigator.share && shareText) {
                    navigator.share({ text: shareText }).catch(() => {});
                  } else if (shareText) {
                    navigator.clipboard.writeText(shareText);
                    showToast('Copied for sharing');
                  }
                  setForwardTarget(null);
                }}
                className="px-3 py-1.5 rounded-full bg-[var(--bg-surface-variant)] text-xs font-semibold flex items-center gap-1.5 cursor-pointer shrink-0"
              >
                <Share2 size={14} />
                <span>Share</span>
              </button>
            </div>
          </div>

          {/* Body: Preview, Search, Recipient List */}
          <div className="flex-1 min-h-0 overflow-y-auto px-4 py-3">
            <div className="max-w-2xl mx-auto space-y-3">
              {/* Preview card */}
              <div className="p-3 rounded-2xl bg-[var(--bg-surface)] border border-[var(--border-subtle)] flex items-center gap-3">
                {forwardTarget.type === 'IMAGE' ? (
                  <img
                    src={resolveImageSrc(forwardTarget)}
                    alt="Forward preview"
                    className="w-11 h-11 rounded-xl object-cover shrink-0"
                  />
                ) : (
                  <div className="w-10 h-10 rounded-xl bg-[#1E6FFF]/15 text-[#1E6FFF] flex items-center justify-center shrink-0">
                    <Forward size={18} />
                  </div>
                )}
                <div className="min-w-0 flex-1">
                  <div className="text-[11px] font-bold text-[#1E6FFF]">
                    Forwarding {forwardTarget.type === 'IMAGE' ? 'Photo' : forwardTarget.type === 'VOICE' ? 'Voice note' : forwardTarget.type === 'FILE' ? 'File' : 'Message'}
                  </div>
                  <div className="text-xs text-[var(--text-secondary)] truncate">
                    {forwardTarget.type === 'IMAGE'
                      ? 'Photo attachment'
                      : forwardTarget.type === 'FILE'
                      ? forwardTarget.fileName || 'Attachment'
                      : forwardTarget.text}
                  </div>
                </div>
              </div>

              {/* Search */}
              <div className="relative">
                <Search size={16} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-[var(--text-secondary)]" />
                <input
                  type="text"
                  value={forwardSearch}
                  onChange={(e) => setForwardSearch(e.target.value)}
                  placeholder="Search people or groups..."
                  className="w-full pl-10 pr-4 py-2.5 rounded-2xl bg-[var(--bg-surface)] border border-[var(--border-subtle)] text-sm outline-none focus:border-[#1E6FFF]"
                />
              </div>

              {/* Multi-select recipients */}
              {(() => {
                const q = forwardSearch.trim().toLowerCase();
                const visibleChats = q
                  ? chats.filter((c) => {
                      const isGrp = c.type === 'GROUP';
                      const pUid = c.memberUids.find((u) => u !== currentUser.uid) || '';
                      const pUser = pUid ? usersCache[pUid] : undefined;
                      const label = isGrp ? c.title : pUser?.displayName || '';
                      const handle = pUser?.username || '';
                      return label.toLowerCase().includes(q) || handle.toLowerCase().includes(q);
                    })
                  : chats;

                if (visibleChats.length === 0) {
                  return (
                    <p className="text-sm text-[var(--text-secondary)] py-8 text-center">
                      No conversations found.
                    </p>
                  );
                }

                return (
                  <div className="space-y-2">
                    {visibleChats.map((targetChat) => {
                      const isGrp = targetChat.type === 'GROUP';
                      const pUid = targetChat.memberUids.find((u) => u !== currentUser.uid) || '';
                      const pUser = pUid ? usersCache[pUid] : undefined;
                      const cTitle = isGrp
                        ? targetChat.title || 'Group Chat'
                        : pUser?.displayName || (pUser?.username ? `@${pUser.username}` : 'User');
                      const selected = selectedForwardIds.includes(targetChat.id);

                      return (
                        <button
                          key={targetChat.id}
                          type="button"
                          disabled={isForwardSending}
                          onClick={() => {
                            setSelectedForwardIds((prev) =>
                              prev.includes(targetChat.id)
                                ? prev.filter((id) => id !== targetChat.id)
                                : [...prev, targetChat.id]
                            );
                          }}
                          className={`w-full flex items-center gap-3 p-3 rounded-2xl border text-left transition cursor-pointer ${
                            selected
                              ? 'bg-[#1E6FFF]/10 border-[#1E6FFF]'
                              : 'bg-[var(--bg-surface)] border-[var(--border-subtle)] hover:bg-[var(--bg-surface-variant)]'
                          }`}
                        >
                          <AvatarView
                            avatarData={isGrp ? '' : pUser?.avatarData}
                            displayName={cTitle}
                            size="sm"
                            isOnline={!isGrp && isActuallyOnline(pUser)}
                          />
                          <div className="min-w-0 flex-1">
                            <NameWithBadge
                              name={cTitle}
                              verified={!isGrp && pUser?.verified}
                              className="text-sm font-semibold block"
                              badgeSize={13}
                            />
                            <div className="text-xs text-[var(--text-secondary)]">
                              {isGrp ? `${targetChat.memberUids.length} members` : `@${pUser?.username || 'user'}`}
                            </div>
                          </div>
                          {selected ? (
                            <CheckCircle2 size={21} className="text-[#1E6FFF] shrink-0" />
                          ) : (
                            <Circle size={21} className="text-[var(--text-secondary)] shrink-0" />
                          )}
                        </button>
                      );
                    })}
                  </div>
                );
              })()}
            </div>
          </div>

          {/* Footer: Optional custom message + Send */}
          <div className="shrink-0 border-t border-[var(--border-subtle)] bg-[var(--bg-surface)] px-4 py-3 pb-[max(0.9rem,env(safe-area-inset-bottom))]">
            <div className="max-w-2xl mx-auto space-y-2.5">
              <textarea
                rows={2}
                value={forwardNote}
                onChange={(e) => setForwardNote(e.target.value)}
                placeholder="Write a message to include (optional)..."
                className="w-full px-3.5 py-2.5 rounded-2xl bg-[var(--bg-primary)] border border-[var(--border-subtle)] text-sm outline-none focus:border-[#1E6FFF] resize-none"
              />
              <button
                type="button"
                disabled={selectedForwardIds.length === 0 || isForwardSending}
                onClick={async () => {
                  const targets = chats.filter((c) => selectedForwardIds.includes(c.id));
                  if (targets.length === 0) return;
                  setIsForwardSending(true);
                  const trimmedNote = forwardNote.trim();
                  try {
                    for (const targetChat of targets) {
                      await sendMessage({
                        chat: targetChat,
                        sender: currentUser,
                        type: forwardTarget.type,
                        text: forwardTarget.text,
                        mediaData: forwardTarget.mediaData,
                        mediaMimeType: forwardTarget.mediaMimeType,
                        fileName: forwardTarget.fileName,
                        mediaSizeBytes: forwardTarget.mediaSizeBytes,
                        audioDurationMs: forwardTarget.audioDurationMs,
                        waveform: forwardTarget.waveform
                      });
                      if (trimmedNote) {
                        await sendMessage({
                          chat: targetChat,
                          sender: currentUser,
                          type: 'TEXT',
                          text: trimmedNote
                        });
                      }
                    }
                    const suffix = targets.length === 1 ? '1 chat' : `${targets.length} chats`;
                    setForwardTarget(null);
                    setSelectedForwardIds([]);
                    setForwardNote('');
                    showToast(`Forwarded to ${suffix}`);
                  } catch (err) {
                    setError(err instanceof Error ? err.message : 'Failed to forward message');
                  } finally {
                    setIsForwardSending(false);
                  }
                }}
                className="w-full py-3 rounded-2xl bg-[#1E6FFF] hover:bg-[#1558D6] disabled:opacity-50 text-white text-sm font-bold flex items-center justify-center gap-2 cursor-pointer transition"
              >
                <Send size={16} />
                <span>
                  {isForwardSending
                    ? 'Forwarding...'
                    : selectedForwardIds.length === 0
                    ? 'Select recipients to forward'
                    : `Forward to ${selectedForwardIds.length}`}
                </span>
              </button>
            </div>
          </div>
        </div>
      )}

      {showCustomize && chat && (
        <ChatCustomizeModal
          chat={chat}
          currentUser={currentUser}
          peerUser={peerUser}
          usersCache={usersCache}
          messages={combinedMessages}
          isPinned={isPinned}
          isMuted={isMuted}
          statusLabel={statusLabel}
          onClose={() => setShowCustomize(false)}
          onOpenProfile={() => {
            if (isGroup) setShowMembers(true);
            else if (peerUid) onOpenUserProfile(peerUid);
          }}
          onToggleMute={() => void handleToggleMuteChat()}
          onTogglePin={() => void handleTogglePinChat()}
          onSearchInChat={() => setShowSearch(true)}
          onSelectTheme={async (themeId) => {
            setChat((cur) => (cur ? { ...cur, themeId } : cur));
            try {
              await updateChatTheme(chat.id, themeId);
              showToast('Chat theme updated');
            } catch {
              showToast('Could not update theme');
            }
          }}
          onSelectQuickEmoji={async (emoji) => {
            setChat((cur) => (cur ? { ...cur, quickEmoji: emoji } : cur));
            try {
              await updateChatQuickEmoji(chat.id, emoji);
              showToast('Quick reaction updated');
            } catch {
              showToast('Could not update reaction');
            }
          }}
          onSaveNickname={async (targetUid, nickname) => {
            const clean = nickname.trim();
            setChat((cur) => {
              if (!cur) return cur;
              const nextNicks = { ...(cur.nicknames || {}) };
              if (clean) nextNicks[targetUid] = clean;
              else delete nextNicks[targetUid];
              return { ...cur, nicknames: nextNicks };
            });
            await updateChatNickname(chat.id, targetUid, clean);
          }}
          onOpenImage={(msg) => setLightboxMsg(msg)}
          onDownloadFile={downloadFileMsg}
          onShowToast={showToast}
        />
      )}

      {toastText && (
        <div className="fixed bottom-6 left-1/2 -translate-x-1/2 z-50 px-4 py-2 rounded-full bg-slate-900 text-white text-xs font-semibold shadow-xl">
          {toastText}
        </div>
      )}
    </div>
  );
};
