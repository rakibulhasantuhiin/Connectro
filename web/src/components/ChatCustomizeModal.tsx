import React, { useEffect, useMemo, useState } from 'react';
import {
  Bell,
  BellOff,
  Check,
  Copy,
  Download,
  FileText,
  Image as ImageIcon,
  Palette,
  Pencil,
  Pin,
  PinOff,
  Search,
  SmilePlus,
  User,
  Users,
  X
} from 'lucide-react';
import {
  CHAT_THEMES,
  QUICK_EMOJIS,
  type Chat,
  type Message,
  type UserProfile,
  getChatTheme,
  resolveChatDisplayName
} from '../types/models';
import { AvatarView, NameWithBadge } from './CommonUi';

interface ChatCustomizeModalProps {
  chat: Chat;
  currentUser: UserProfile;
  peerUser?: UserProfile;
  usersCache: Record<string, UserProfile>;
  messages: Message[];
  isPinned: boolean;
  isMuted: boolean;
  statusLabel: string;
  onClose: () => void;
  onOpenProfile: () => void;
  onToggleMute: () => void;
  onTogglePin: () => void;
  onSearchInChat: () => void;
  onSelectTheme: (themeId: string) => void;
  onSelectQuickEmoji: (emoji: string) => void;
  onSaveNickname: (targetUid: string, nickname: string) => Promise<void>;
  onOpenImage: (msg: Message) => void;
  onDownloadFile: (msg: Message) => void;
  onShowToast: (msg: string) => void;
}

export const ChatCustomizeModal: React.FC<ChatCustomizeModalProps> = ({
  chat,
  currentUser,
  peerUser,
  usersCache,
  messages,
  isPinned,
  isMuted,
  statusLabel,
  onClose,
  onOpenProfile,
  onToggleMute,
  onTogglePin,
  onSearchInChat,
  onSelectTheme,
  onSelectQuickEmoji,
  onSaveNickname,
  onOpenImage,
  onDownloadFile,
  onShowToast
}) => {
  const isGroup = chat.type === 'GROUP';
  const activeTheme = getChatTheme(chat.themeId);
  const currentQuickEmoji = chat.quickEmoji?.trim() || '👍';
  const [customEmoji, setCustomEmoji] = useState(currentQuickEmoji);
  const [editingNickUid, setEditingNickUid] = useState<string | null>(null);
  const [nickInput, setNickInput] = useState('');
  const [savingNick, setSavingNick] = useState(false);
  const [mediaTab, setMediaTab] = useState<'PHOTOS' | 'FILES'>('PHOTOS');

  useEffect(() => {
    setCustomEmoji(currentQuickEmoji);
  }, [currentQuickEmoji]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  const headerName = isGroup
    ? chat.title || 'Group Chat'
    : peerUser
    ? resolveChatDisplayName(chat, peerUser.uid, peerUser.displayName || `@${peerUser.username}`)
    : 'Connectro User';

  const copyIdValue = isGroup ? chat.id : peerUser?.uid || '';

  const sharedPhotos = useMemo(
    () => messages.filter((m) => m.type === 'IMAGE' && !m.deleted && Boolean(m.mediaData)),
    [messages]
  );

  const sharedFiles = useMemo(
    () => messages.filter((m) => m.type === 'FILE' && !m.deleted && Boolean(m.mediaData)),
    [messages]
  );

  const resolveImgSrc = (msg: Message): string => {
    const raw = msg.mediaData || '';
    if (!raw) return '';
    if (raw.startsWith('http://') || raw.startsWith('https://') || raw.startsWith('data:')) {
      return raw;
    }
    return `data:${msg.mediaMimeType || 'image/jpeg'};base64,${raw}`;
  };

  const handleCopyId = () => {
    if (!copyIdValue) return;
    navigator.clipboard?.writeText(copyIdValue).catch(() => {});
    onShowToast(isGroup ? 'Group ID copied' : 'User ID copied');
  };

  const commitNickname = async (uid: string) => {
    setSavingNick(true);
    try {
      await onSaveNickname(uid, nickInput);
      setEditingNickUid(null);
      setNickInput('');
      onShowToast('Nickname updated');
    } catch {
      onShowToast('Could not update nickname');
    } finally {
      setSavingNick(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 bg-black/50 backdrop-blur-sm flex items-end sm:items-center justify-center sm:p-4 animate-liquid-fade"
      onClick={onClose}
    >
      <div
        onClick={(e) => e.stopPropagation()}
        className="w-full sm:max-w-md max-h-[88vh] flex flex-col liquid-glass-strong rounded-t-3xl sm:rounded-3xl shadow-2xl border border-white/25 overflow-hidden animate-liquid-pop"
      >
        {/* Top bar */}
        <div className="shrink-0 flex items-center justify-between px-4 py-3 border-b border-[var(--border-subtle)]/60">
          <span className="text-xs font-bold uppercase tracking-wider text-[var(--text-secondary)]">
            {isGroup ? 'Group Info & Customize' : 'Chat Info & Customize'}
          </span>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close"
            className="w-8 h-8 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
          >
            <X size={16} />
          </button>
        </div>

        <div className="flex-1 overflow-y-auto px-5 py-5 space-y-6">
          {/* Centered identity: Name + Verified badge -> Avatar -> @username & status -> copyable ID */}
          <div className="flex flex-col items-center text-center space-y-2.5">
            <NameWithBadge
              name={headerName}
              verified={!isGroup && peerUser?.verified}
              className="text-lg font-extrabold text-[var(--text-primary)] px-2"
              badgeSize={17}
            />

            <div className="py-1">
              <AvatarView
                avatarData={isGroup ? '' : peerUser?.avatarData || ''}
                displayName={headerName}
                size="lg"
                isOnline={!isGroup && statusLabel === 'Online'}
              />
            </div>

            {!isGroup && peerUser?.username && (
              <div className="text-xs font-semibold text-[var(--text-secondary)]">
                @{peerUser.username}
              </div>
            )}

            {statusLabel && (
              <div
                className={`text-xs font-medium ${
                  statusLabel === 'Online' || statusLabel === 'typing...'
                    ? 'text-[#22C55E]'
                    : 'text-[var(--text-secondary)]'
                }`}
              >
                {statusLabel}
              </div>
            )}

            {copyIdValue && (
              <button
                type="button"
                onClick={handleCopyId}
                className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-[var(--bg-surface-variant)]/80 hover:bg-[var(--bg-surface-variant)] border border-[var(--border-subtle)] text-[11px] font-mono text-[var(--text-secondary)] cursor-pointer transition active:scale-95 max-w-full"
                title="Copy ID"
              >
                <span className="truncate max-w-[230px]">ID: {copyIdValue}</span>
                <Copy size={12} className="shrink-0" />
              </button>
            )}
          </div>

          {/* Serial Quick Actions Row: Profile -> Mute -> Pin -> Search */}
          <div className="grid grid-cols-4 gap-2">
            <button
              type="button"
              onClick={() => {
                onClose();
                onOpenProfile();
              }}
              className="flex flex-col items-center gap-1.5 py-2.5 rounded-2xl hover:bg-[var(--bg-surface-variant)]/70 transition cursor-pointer"
            >
              <span className="w-10 h-10 rounded-full liquid-glass-icon flex items-center justify-center text-[var(--text-primary)]">
                {isGroup ? <Users size={18} /> : <User size={18} />}
              </span>
              <span className="text-[11px] font-semibold">{isGroup ? 'Members' : 'Profile'}</span>
            </button>

            <button
              type="button"
              onClick={onToggleMute}
              className="flex flex-col items-center gap-1.5 py-2.5 rounded-2xl hover:bg-[var(--bg-surface-variant)]/70 transition cursor-pointer"
            >
              <span
                className={`w-10 h-10 rounded-full flex items-center justify-center transition ${
                  isMuted
                    ? 'bg-amber-500/20 text-amber-500 border border-amber-500/40'
                    : 'liquid-glass-icon text-[var(--text-primary)]'
                }`}
              >
                {isMuted ? <BellOff size={18} /> : <Bell size={18} />}
              </span>
              <span className="text-[11px] font-semibold">{isMuted ? 'Unmute' : 'Mute'}</span>
            </button>

            <button
              type="button"
              onClick={onTogglePin}
              className="flex flex-col items-center gap-1.5 py-2.5 rounded-2xl hover:bg-[var(--bg-surface-variant)]/70 transition cursor-pointer"
            >
              <span
                className={`w-10 h-10 rounded-full flex items-center justify-center transition ${
                  isPinned
                    ? 'bg-[#1E6FFF]/20 text-[#1E6FFF] border border-[#1E6FFF]/40'
                    : 'liquid-glass-icon text-[var(--text-primary)]'
                }`}
              >
                {isPinned ? <PinOff size={18} /> : <Pin size={18} />}
              </span>
              <span className="text-[11px] font-semibold">{isPinned ? 'Unpin' : 'Pin'}</span>
            </button>

            <button
              type="button"
              onClick={() => {
                onClose();
                onSearchInChat();
              }}
              className="flex flex-col items-center gap-1.5 py-2.5 rounded-2xl hover:bg-[var(--bg-surface-variant)]/70 transition cursor-pointer"
            >
              <span className="w-10 h-10 rounded-full liquid-glass-icon flex items-center justify-center text-[var(--text-primary)]">
                <Search size={18} />
              </span>
              <span className="text-[11px] font-semibold">Search</span>
            </button>
          </div>

          {/* Chat Theme Section */}
          <section className="space-y-2.5">
            <div className="flex items-center gap-2 text-xs font-bold text-[var(--text-primary)]">
              <Palette size={15} style={{ color: activeTheme.accent }} />
              <span>Chat Theme</span>
            </div>
            <div className="grid grid-cols-4 gap-2">
              {CHAT_THEMES.map((theme) => {
                const selected = activeTheme.id === theme.id;
                return (
                  <button
                    key={theme.id}
                    type="button"
                    onClick={() => onSelectTheme(theme.id)}
                    className={`flex flex-col items-center gap-1.5 p-2 rounded-2xl border transition cursor-pointer ${
                      selected
                        ? 'bg-[var(--bg-surface-variant)] border-[#1E6FFF]'
                        : 'border-[var(--border-subtle)]/60 hover:bg-[var(--bg-surface-variant)]/50'
                    }`}
                  >
                    <span
                      className="w-9 h-9 rounded-full flex items-center justify-center shadow-sm"
                      style={{
                        background: `linear-gradient(135deg, ${theme.outgoingStart}, ${theme.outgoingEnd})`
                      }}
                    >
                      {selected && <Check size={15} className="text-white" strokeWidth={3} />}
                    </span>
                    <span className="text-[10.5px] font-semibold truncate max-w-full">
                      {theme.label}
                    </span>
                  </button>
                );
              })}
            </div>
          </section>

          {/* Quick Reaction Section */}
          <section className="space-y-2.5">
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2 text-xs font-bold text-[var(--text-primary)]">
                <SmilePlus size={15} style={{ color: activeTheme.accent }} />
                <span>Quick Reaction</span>
              </div>
              <span className="text-base">{currentQuickEmoji}</span>
            </div>
            <div className="flex flex-wrap gap-1.5">
              {QUICK_EMOJIS.map((emoji) => {
                const selected = currentQuickEmoji === emoji;
                return (
                  <button
                    key={emoji}
                    type="button"
                    onClick={() => onSelectQuickEmoji(emoji)}
                    className={`w-9 h-9 rounded-full flex items-center justify-center text-lg transition active:scale-90 cursor-pointer ${
                      selected
                        ? 'bg-[#1E6FFF]/20 ring-2 ring-[#1E6FFF]'
                        : 'bg-[var(--bg-surface-variant)]/60 hover:bg-[var(--bg-surface-variant)]'
                    }`}
                  >
                    {emoji}
                  </button>
                );
              })}
            </div>
            <form
              onSubmit={(e) => {
                e.preventDefault();
                const clean = customEmoji.trim();
                if (clean) onSelectQuickEmoji(clean);
              }}
              className="flex items-center gap-2"
            >
              <input
                type="text"
                value={customEmoji}
                onChange={(e) => setCustomEmoji(e.target.value)}
                maxLength={8}
                placeholder="Custom emoji..."
                className="flex-1 h-9 px-3 rounded-xl bg-[var(--bg-surface-variant)]/60 border border-[var(--border-subtle)] text-sm focus:outline-none focus:ring-2 focus:ring-[#1E6FFF]"
              />
              <button
                type="submit"
                className="h-9 px-3.5 rounded-xl text-white text-xs font-bold cursor-pointer transition active:scale-95"
                style={{
                  background: `linear-gradient(135deg, ${activeTheme.outgoingStart}, ${activeTheme.outgoingEnd})`
                }}
              >
                Save
              </button>
            </form>
          </section>

          {/* Nicknames Section */}
          <section className="space-y-2">
            <div className="flex items-center gap-2 text-xs font-bold text-[var(--text-primary)]">
              <Pencil size={15} style={{ color: activeTheme.accent }} />
              <span>Nicknames</span>
            </div>
            <div className="space-y-1.5">
              {chat.memberUids.map((uid) => {
                const prof = uid === currentUser.uid ? currentUser : usersCache[uid] || peerUser;
                const realName = prof?.displayName || (prof?.username ? `@${prof.username}` : 'User');
                const currentNick = chat.nicknames?.[uid] || '';
                const isEditing = editingNickUid === uid;

                return (
                  <div
                    key={uid}
                    className="p-2.5 rounded-2xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)]/60 flex items-center gap-2.5"
                  >
                    <AvatarView avatarData={prof?.avatarData} displayName={realName} size="xs" />
                    <div className="flex-1 min-w-0">
                      {isEditing ? (
                        <form
                          onSubmit={(e) => {
                            e.preventDefault();
                            void commitNickname(uid);
                          }}
                          className="flex items-center gap-1.5"
                        >
                          <input
                            type="text"
                            value={nickInput}
                            onChange={(e) => setNickInput(e.target.value)}
                            maxLength={40}
                            autoFocus
                            placeholder={realName}
                            className="flex-1 min-w-0 h-8 px-2.5 rounded-lg bg-[var(--bg-surface)] border border-[var(--border-subtle)] text-xs focus:outline-none focus:ring-2 focus:ring-[#1E6FFF]"
                          />
                          <button
                            type="submit"
                            disabled={savingNick}
                            className="px-2.5 h-8 rounded-lg bg-[#1E6FFF] text-white text-[11px] font-bold cursor-pointer"
                          >
                            Save
                          </button>
                          <button
                            type="button"
                            onClick={() => setEditingNickUid(null)}
                            className="w-7 h-7 rounded-lg flex items-center justify-center hover:bg-[var(--bg-surface)] cursor-pointer"
                          >
                            <X size={13} />
                          </button>
                        </form>
                      ) : (
                        <>
                          <div className="text-xs font-bold truncate">
                            {currentNick || realName}
                            {uid === currentUser.uid && (
                              <span className="ml-1 text-[10px] font-normal text-[var(--text-secondary)]">
                                (You)
                              </span>
                            )}
                          </div>
                          <div className="text-[10.5px] text-[var(--text-secondary)] truncate">
                            {currentNick ? `Set nickname • ${realName}` : 'Tap to set nickname'}
                          </div>
                        </>
                      )}
                    </div>
                    {!isEditing && (
                      <button
                        type="button"
                        onClick={() => {
                          setEditingNickUid(uid);
                          setNickInput(currentNick);
                        }}
                        className="w-8 h-8 rounded-full hover:bg-[var(--bg-surface)] flex items-center justify-center text-[var(--text-secondary)] cursor-pointer shrink-0"
                        aria-label={`Edit nickname for ${realName}`}
                      >
                        <Pencil size={14} />
                      </button>
                    )}
                  </div>
                );
              })}
            </div>
          </section>

          {/* Shared Media & Files Section */}
          <section className="space-y-2.5">
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2 text-xs font-bold text-[var(--text-primary)]">
                <ImageIcon size={15} style={{ color: activeTheme.accent }} />
                <span>Shared Media &amp; Files</span>
              </div>
              <div className="flex items-center gap-1 p-0.5 rounded-full bg-[var(--bg-surface-variant)]">
                <button
                  type="button"
                  onClick={() => setMediaTab('PHOTOS')}
                  className={`px-2.5 py-1 rounded-full text-[10.5px] font-bold cursor-pointer transition ${
                    mediaTab === 'PHOTOS'
                      ? 'bg-[var(--bg-surface)] text-[var(--text-primary)] shadow-xs'
                      : 'text-[var(--text-secondary)]'
                  }`}
                >
                  Photos ({sharedPhotos.length})
                </button>
                <button
                  type="button"
                  onClick={() => setMediaTab('FILES')}
                  className={`px-2.5 py-1 rounded-full text-[10.5px] font-bold cursor-pointer transition ${
                    mediaTab === 'FILES'
                      ? 'bg-[var(--bg-surface)] text-[var(--text-primary)] shadow-xs'
                      : 'text-[var(--text-secondary)]'
                  }`}
                >
                  Files ({sharedFiles.length})
                </button>
              </div>
            </div>

            {mediaTab === 'PHOTOS' ? (
              sharedPhotos.length === 0 ? (
                <p className="text-xs text-[var(--text-secondary)] py-4 text-center rounded-2xl bg-[var(--bg-surface-variant)]/40">
                  No shared photos yet.
                </p>
              ) : (
                <div className="grid grid-cols-3 gap-1.5">
                  {sharedPhotos.slice(0, 18).map((msg) => (
                    <button
                      key={msg.id}
                      type="button"
                      onClick={() => {
                        onClose();
                        onOpenImage(msg);
                      }}
                      className="aspect-square rounded-xl overflow-hidden bg-black/15 cursor-pointer group"
                    >
                      <img
                        src={resolveImgSrc(msg)}
                        alt="Shared media"
                        className="w-full h-full object-cover group-hover:scale-105 transition"
                        loading="lazy"
                      />
                    </button>
                  ))}
                </div>
              )
            ) : sharedFiles.length === 0 ? (
              <p className="text-xs text-[var(--text-secondary)] py-4 text-center rounded-2xl bg-[var(--bg-surface-variant)]/40">
                No shared files yet.
              </p>
            ) : (
              <div className="space-y-1.5">
                {sharedFiles.slice(0, 15).map((msg) => (
                  <button
                    key={msg.id}
                    type="button"
                    onClick={() => onDownloadFile(msg)}
                    className="w-full p-2.5 rounded-2xl bg-[var(--bg-surface-variant)]/50 hover:bg-[var(--bg-surface-variant)] flex items-center gap-2.5 text-left cursor-pointer transition"
                  >
                    <FileText size={18} className="text-[#1E6FFF] shrink-0" />
                    <div className="flex-1 min-w-0">
                      <div className="text-xs font-semibold truncate">{msg.fileName || 'Attachment'}</div>
                      <div className="text-[10.5px] text-[var(--text-secondary)]">
                        {Math.max(1, Math.round((msg.mediaSizeBytes || 1024) / 1024))} KB
                      </div>
                    </div>
                    <Download size={15} className="text-[var(--text-secondary)] shrink-0" />
                  </button>
                ))}
              </div>
            )}
          </section>
        </div>
      </div>
    </div>
  );
};
