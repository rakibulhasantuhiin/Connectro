import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  Ban,
  Check,
  CheckCheck,
  Clock,
  CloudOff,
  FileText,
  Flag,
  Image as ImageIcon,
  Mic,
  MoreVertical,
  Paperclip,
  Phone,
  Reply,
  Search,
  Send,
  Trash2,
  User,
  Users,
  X,
  Zap
} from 'lucide-react';
import {
  blockUser,
  deleteMessage,
  loadOlderMessages,
  markChatSeen,
  observeChat,
  observeLatestMessages,
  reportUser,
  sendMessage,
  setTyping
} from '../services/connectroService';
import {
  WebVoiceRecorder,
  compressImageToDataUri,
  encodeAttachmentFile
} from '../services/mediaUtils';
import {
  type Chat,
  type Message,
  type UserProfile,
  formatDurationMs,
  formatTimestamp,
  isActuallyOnline
} from '../types/models';
import {
  AudioWaveformPlayer,
  AvatarView,
  ErrorAlert,
  LoadingSpinner,
  VerifiedBadge
} from './CommonUi';

export const ChatDetailPane: React.FC<{
  chatId: string;
  currentUser: UserProfile;
  usersCache: Record<string, UserProfile>;
  lowDataMode: boolean;
  isOnlineNet: boolean;
  onBack?: () => void;
  onOpenUserProfile: (uid: string) => void;
  onStartCall: (targetUser: UserProfile, chatId: string) => void;
}> = ({
  chatId,
  currentUser,
  usersCache,
  lowDataMode,
  isOnlineNet,
  onBack,
  onOpenUserProfile,
  onStartCall
}) => {
  const [chat, setChat] = useState<Chat | null>(null);
  const [messages, setMessages] = useState<Message[]>([]);
  const [olderMessages, setOlderMessages] = useState<Message[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadingOlder, setLoadingOlder] = useState(false);
  const [hasMoreOlder, setHasMoreOlder] = useState(true);

  const [inputText, setInputText] = useState('');
  const [replyTo, setReplyTo] = useState<Message | null>(null);
  const [showSearch, setShowSearch] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');
  const [showMenu, setShowMenu] = useState(false);
  const [showMembers, setShowMembers] = useState(false);
  const [reportTarget, setReportTarget] = useState<Message | null>(null);
  const [reportReason, setReportReason] = useState('Spam or Harassment');
  const [reportDetails, setReportDetails] = useState('');
  const [lightboxImg, setLightboxImg] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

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

  useEffect(() => {
    setLoading(true);
    setOlderMessages([]);
    setHasMoreOlder(true);
    setReplyTo(null);
    setError(null);

    const unsubChat = observeChat(chatId, (c) => {
      setChat(c);
    });
    const unsubMsgs = observeLatestMessages(chatId, currentUser.uid, (msgs) => {
      setMessages(msgs);
      setLoading(false);
      markChatSeen(chatId, msgs);
    });

    return () => {
      unsubChat();
      unsubMsgs();
      setTyping(chatId, false);
      recorderRef.current?.cancel();
    };
  }, [chatId, currentUser.uid]);

  const combinedMessages = useMemo(() => {
    const map = new Map<string, Message>();
    messages.forEach((m) => map.set(m.id, m));
    olderMessages.forEach((m) => {
      if (!map.has(m.id)) map.set(m.id, m);
    });
    return Array.from(map.values()).sort((a, b) => a.id.localeCompare(b.id));
  }, [messages, olderMessages]);

  const filteredMessages = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return combinedMessages;
    return combinedMessages.filter(
      (m) =>
        m.text.toLowerCase().includes(q) ||
        (m.fileName || '').toLowerCase().includes(q)
    );
  }, [combinedMessages, searchQuery]);

  const isGroup = chat?.type === 'GROUP';
  const peerUid = chat?.memberUids.find((m) => m !== currentUser.uid) || '';
  const peerUser = peerUid ? usersCache[peerUid] : undefined;
  const headerTitle = isGroup
    ? chat?.title || 'Group Chat'
    : peerUser?.displayName || 'Chat';
  const typingOthers = (chat?.typingUids || []).filter((u) => u !== currentUser.uid);

  const handleTyping = (val: string) => {
    setInputText(val);
    setTyping(chatId, val.trim().length > 0);
    if (typingTimeoutRef.current) clearTimeout(typingTimeoutRef.current);
    if (val.trim().length > 0) {
      typingTimeoutRef.current = window.setTimeout(() => setTyping(chatId, false), 3500);
    }
  };

  const handleSendText = async (e?: React.FormEvent) => {
    e?.preventDefault();
    if (!chat || !inputText.trim()) return;
    const text = inputText;
    const reply = replyTo;
    setInputText('');
    setReplyTo(null);
    setTyping(chatId, false);
    setError(null);
    try {
      await sendMessage({ chat, sender: currentUser, type: 'TEXT', text, replyTo: reply });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to send message');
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
      setReplyTo(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to send photo');
    }
  };

  const handlePickFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file || !chat) return;
    setError(null);
    try {
      const encoded = await encodeAttachmentFile(file);
      await sendMessage({
        chat,
        sender: currentUser,
        type: 'FILE',
        text: '',
        mediaData: encoded.dataUri,
        mediaMimeType: encoded.mimeType,
        fileName: encoded.fileName,
        mediaSizeBytes: encoded.sizeBytes,
        replyTo
      });
      setReplyTo(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to attach file');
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
      setReplyTo(null);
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
    <div className="flex flex-col h-full bg-[var(--bg-app)]">
      {/* Chat Header */}
      <header className="px-3 sm:px-5 py-3 bg-[var(--bg-surface)] border-b border-[var(--border-subtle)] flex items-center gap-3 shrink-0">
        {onBack && (
          <button
            type="button"
            onClick={onBack}
            className="md:hidden w-9 h-9 rounded-full hover:bg-[var(--bg-surface-variant)] flex items-center justify-center cursor-pointer"
            aria-label="Back to chats"
          >
            <ArrowLeft size={20} />
          </button>
        )}

        <button
          type="button"
          onClick={() => {
            if (isGroup) setShowMembers(true);
            else if (peerUid) onOpenUserProfile(peerUid);
          }}
          className="flex items-center gap-3 flex-1 min-w-0 text-left cursor-pointer group"
        >
          <AvatarView
            avatarData={isGroup ? '' : peerUser?.avatarData || ''}
            displayName={headerTitle}
            size="sm"
            isOnline={!isGroup && isActuallyOnline(peerUser)}
          />
          <div className="min-w-0">
            <div className="font-bold text-sm sm:text-base truncate flex items-center gap-1 group-hover:text-[#1E6FFF] transition">
              <span className="truncate">{headerTitle}</span>
              {!isGroup && peerUser?.verified && <VerifiedBadge size={15} />}
            </div>
            <div
              className={`text-xs truncate ${
                typingOthers.length > 0 || (!isGroup && isActuallyOnline(peerUser))
                  ? 'text-[#22C55E] font-medium'
                  : 'text-[var(--text-secondary)]'
              }`}
            >
              {typingOthers.length > 0
                ? 'typing...'
                : isGroup
                ? `${chat?.memberUids.length || 0} members`
                : isActuallyOnline(peerUser)
                ? 'Online'
                : peerUser?.lastSeenAt
                ? `Last seen ${formatTimestamp(peerUser.lastSeenAt)}`
                : 'Offline'}
            </div>
          </div>
        </button>

        <div className="flex items-center gap-1 relative">
          {!isGroup && peerUser && (
            <button
              type="button"
              onClick={() => onStartCall(peerUser, chatId)}
              title="Voice Call"
              className="w-9 h-9 rounded-full hover:bg-[#1E6FFF]/10 text-[#1E6FFF] flex items-center justify-center cursor-pointer"
            >
              <Phone size={19} />
            </button>
          )}
          <button
            type="button"
            onClick={() => {
              setShowSearch(!showSearch);
              if (showSearch) setSearchQuery('');
            }}
            title="Search messages"
            className="w-9 h-9 rounded-full hover:bg-[var(--bg-surface-variant)] flex items-center justify-center cursor-pointer"
          >
            <Search size={19} />
          </button>
          <button
            type="button"
            onClick={() => setShowMenu(!showMenu)}
            title="Chat options"
            className="w-9 h-9 rounded-full hover:bg-[var(--bg-surface-variant)] flex items-center justify-center cursor-pointer"
          >
            <MoreVertical size={19} />
          </button>

          {showMenu && (
            <div className="absolute right-0 top-11 w-48 rounded-2xl bg-[var(--bg-surface)] border border-[var(--border-subtle)] shadow-xl py-1.5 z-30">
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

      {/* Network / Low-Data Banner */}
      {(!isOnlineNet || lowDataMode) && (
        <div className="px-4 py-1.5 text-xs font-medium flex items-center gap-2 bg-[#1E6FFF]/12 text-[#1E6FFF]">
          {!isOnlineNet ? <CloudOff size={14} /> : <Zap size={14} />}
          <span>
            {!isOnlineNet
              ? 'Offline — messages are saved locally & auto-sync when internet connects'
              : 'Ultra-Lite Mode active — reduced media bandwidth'}
          </span>
        </div>
      )}

      {showSearch && (
        <div className="px-4 py-2 bg-[var(--bg-surface)] border-b border-[var(--border-subtle)]">
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Search in conversation..."
            autoFocus
            className="w-full px-3.5 py-2 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm focus:outline-none focus:ring-2 focus:ring-[#1E6FFF]"
          />
        </div>
      )}

      {error && (
        <div className="px-4 pt-2">
          <ErrorAlert message={error} onDismiss={() => setError(null)} />
        </div>
      )}

      {/* Messages Feed (reversed flex-col-reverse just like LazyColumn reverseLayout=true) */}
      <div className="flex-1 overflow-y-auto px-3 sm:px-5 py-4 flex flex-col-reverse gap-2.5">
        {loading ? (
          <LoadingSpinner label="Loading messages..." />
        ) : (
          <>
            {filteredMessages.map((msg) => {
              const isMine = msg.senderId === currentUser.uid;
              const senderProf = usersCache[msg.senderId];
              const isSeen = (msg.seenBy || []).some((u) => u !== msg.senderId);
              const isDelivered = (msg.deliveredTo || []).some((u) => u !== msg.senderId);

              return (
                <div
                  key={msg.id}
                  className={`flex flex-col ${isMine ? 'items-end' : 'items-start'} group`}
                >
                  {isGroup && !isMine && (
                    <button
                      type="button"
                      onClick={() => onOpenUserProfile(msg.senderId)}
                      className="text-[11px] font-semibold text-[#1E6FFF] mb-0.5 px-2 flex items-center gap-1 hover:underline cursor-pointer"
                    >
                      <span>{msg.senderName}</span>
                      {senderProf?.verified && <VerifiedBadge size={11} />}
                    </button>
                  )}

                  <div className="flex items-end gap-1.5 max-w-[85%] sm:max-w-[70%]">
                    {isMine && !msg.deleted && (
                      <div className="opacity-0 group-hover:opacity-100 flex items-center gap-1 transition">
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
                          onClick={() => deleteMessage(chatId, msg.id)}
                          className="p-1 rounded-full hover:bg-red-500/15 text-red-500 cursor-pointer"
                          title="Delete"
                        >
                          <Trash2 size={14} />
                        </button>
                      </div>
                    )}

                    <div
                      className={`px-3.5 py-2.5 shadow-xs ${
                        isMine
                          ? 'connectro-gradient text-white rounded-2xl rounded-br-sm'
                          : 'bg-[#EEF2F8] dark:bg-[#1E293B] text-[var(--text-primary)] rounded-2xl rounded-bl-sm'
                      }`}
                    >
                      {msg.replyToPreview && !msg.deleted && (
                        <div
                          className={`text-[11px] px-2.5 py-1 rounded-lg mb-1.5 line-clamp-2 ${
                            isMine ? 'bg-black/20 text-white/85' : 'bg-black/5 dark:bg-white/10 text-[var(--text-secondary)]'
                          }`}
                        >
                          {msg.replyToPreview}
                        </div>
                      )}

                      {msg.deleted ? (
                        <span className="text-sm italic opacity-75">Message deleted</span>
                      ) : msg.type === 'IMAGE' ? (
                        <img
                          src={
                            msg.mediaData.startsWith('http') || msg.mediaData.startsWith('data:')
                              ? msg.mediaData
                              : `data:image/jpeg;base64,${msg.mediaData}`
                          }
                          alt="Photo message"
                          onClick={() => setLightboxImg(msg.mediaData)}
                          className="max-h-64 rounded-xl object-cover cursor-pointer hover:opacity-95"
                        />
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
                          onClick={() => downloadFileMsg(msg)}
                          className="flex items-center gap-2.5 text-left cursor-pointer"
                        >
                          <FileText size={20} className="shrink-0" />
                          <div className="min-w-0">
                            <div className="text-sm font-semibold truncate max-w-[190px]">
                              {msg.fileName || 'Attachment'}
                            </div>
                            <div className="text-[11px] opacity-75">
                              {Math.max(1, Math.round((msg.mediaSizeBytes || 1024) / 1024))} KB &bull; Click to save
                            </div>
                          </div>
                        </button>
                      ) : (
                        <p className="text-sm whitespace-pre-wrap break-words leading-relaxed">
                          {msg.text}
                        </p>
                      )}

                      <div
                        className={`mt-1 flex items-center justify-end gap-1 text-[10px] ${
                          isMine ? 'text-white/75' : 'text-[var(--text-secondary)]'
                        }`}
                      >
                        <span>{formatTimestamp(msg.createdAt)}</span>
                        {isMine &&
                          (msg.isPendingSync ? (
                            <Clock size={12} />
                          ) : isSeen ? (
                            <CheckCheck size={13} className="text-[#66E8D6]" />
                          ) : isDelivered ? (
                            <CheckCheck size={13} />
                          ) : (
                            <Check size={13} />
                          ))}
                      </div>
                    </div>

                    {!isMine && !msg.deleted && (
                      <div className="opacity-0 group-hover:opacity-100 flex items-center gap-1 transition">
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

      {/* Bottom Composer */}
      <footer className="bg-[var(--bg-surface)] border-t border-[var(--border-subtle)] shrink-0">
        {replyTo && (
          <div className="px-4 py-2 bg-[var(--bg-surface-variant)]/60 flex items-center gap-3 border-b border-[var(--border-subtle)]">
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
              className="p-1 rounded-full hover:bg-black/10 cursor-pointer"
            >
              <X size={16} />
            </button>
          </div>
        )}

        {recMode === 'TAP' ? (
          /* Single-Tap Hands-Free Animated Voice Studio */
          <div className="p-4 bg-[var(--bg-surface-variant)]/60 space-y-3">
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
          <form onSubmit={handleSendText} className="p-2.5 sm:px-4 flex items-center gap-2">
            {recMode === 'HOLD' ? (
              <div
                className={`flex-1 h-12 rounded-full px-4 flex items-center gap-3 ${
                  willCancelHold ? 'bg-red-500/15 text-red-600' : 'bg-[#1E6FFF]/12 text-[#1E6FFF]'
                }`}
              >
                <span
                  className={`w-2.5 h-2.5 rounded-full animate-pulse ${
                    willCancelHold ? 'bg-red-500' : 'bg-[#22C55E]'
                  }`}
                />
                <span className="font-bold text-sm">{formatDurationMs(recDuration)}</span>
                <div className="flex-1 h-7 flex items-center gap-[2px]">
                  {recBars.slice(-18).map((amp, i) => (
                    <div
                      key={i}
                      style={{ height: `${Math.max(20, amp)}%` }}
                      className={`flex-1 rounded-full ${willCancelHold ? 'bg-red-500/75' : 'bg-[#1E6FFF]/80'}`}
                    />
                  ))}
                </div>
                <span className="text-xs font-medium whitespace-nowrap">
                  {willCancelHold ? 'Release to cancel' : '< Slide to cancel'}
                </span>
              </div>
            ) : (
              <>
                <label
                  title="Send photo"
                  className="w-10 h-10 rounded-full hover:bg-[var(--bg-surface-variant)] flex items-center justify-center text-[var(--text-secondary)] cursor-pointer shrink-0"
                >
                  <ImageIcon size={20} />
                  <input type="file" accept="image/*" className="hidden" onChange={handlePickImage} />
                </label>
                <label
                  title="Attach file"
                  className="w-10 h-10 rounded-full hover:bg-[var(--bg-surface-variant)] flex items-center justify-center text-[var(--text-secondary)] cursor-pointer shrink-0"
                >
                  <Paperclip size={20} />
                  <input type="file" className="hidden" onChange={handlePickFile} />
                </label>
                <input
                  type="text"
                  value={inputText}
                  onChange={(e) => handleTyping(e.target.value)}
                  placeholder="Message..."
                  className="flex-1 px-4 py-2.5 rounded-full bg-[var(--bg-surface-variant)]/60 border border-[var(--border-subtle)] text-sm focus:outline-none focus:ring-2 focus:ring-[#1E6FFF]"
                />
              </>
            )}

            {!inputText.trim() ? (
              <button
                type="button"
                onPointerDown={onMicPointerDown}
                onPointerMove={onMicPointerMove}
                onPointerUp={onMicPointerUp}
                onPointerCancel={cancelVoice}
                style={{
                  transform:
                    recMode === 'HOLD'
                      ? `translateX(${Math.max(-110, holdDragX)}px) scale(${1.18 + recLevel * 0.25})`
                      : undefined
                }}
                title="Tap or hold to record voice message"
                className={`w-11 h-11 rounded-full text-white flex items-center justify-center shrink-0 shadow-md transition-colors touch-none select-none cursor-pointer ${
                  willCancelHold
                    ? 'bg-red-500'
                    : recMode === 'HOLD'
                    ? 'bg-[#22C55E]'
                    : 'bg-[#1E6FFF] hover:bg-[#1558D6]'
                }`}
              >
                {willCancelHold ? <Trash2 size={19} /> : <Mic size={19} />}
              </button>
            ) : (
              <button
                type="submit"
                className="w-11 h-11 rounded-full bg-[#1E6FFF] hover:bg-[#1558D6] text-white flex items-center justify-center shrink-0 shadow-md cursor-pointer"
                aria-label="Send message"
              >
                <Send size={18} />
              </button>
            )}
          </form>
        )}
      </footer>

      {/* Image Lightbox */}
      {lightboxImg && (
        <div
          onClick={() => setLightboxImg(null)}
          className="fixed inset-0 z-50 bg-black/90 flex items-center justify-center p-4"
        >
          <img
            src={
              lightboxImg.startsWith('http') || lightboxImg.startsWith('data:')
                ? lightboxImg
                : `data:image/jpeg;base64,${lightboxImg}`
            }
            alt="Full photo"
            className="max-w-full max-h-[90vh] rounded-2xl object-contain"
          />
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
                    <div className="min-w-0">
                      <div className="text-sm font-semibold truncate flex items-center gap-1">
                        <span>{m?.displayName || 'User'}</span>
                        {m?.verified && <VerifiedBadge size={13} />}
                      </div>
                      <div className="text-xs text-[var(--text-secondary)]">@{m?.username || uid.slice(0, 8)}</div>
                    </div>
                  </button>
                );
              })}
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
    </div>
  );
};
