import React, { useEffect, useRef, useState } from 'react';
import {
  ChevronLeft,
  ChevronRight,
  Eye,
  ImagePlus,
  Maximize2,
  Pause,
  Play,
  Plus,
  Send,
  Smile,
  Trash2,
  Type,
  X
} from 'lucide-react';
import {
  createStory,
  deleteStory,
  getMyStoryReaction,
  getStoryReactions,
  getStoryViewers,
  reactToStory,
  recordStoryView,
  sendStoryReply
} from '../services/connectroService';
import { playReactionPop, playSendPop } from '../services/soundEffects';
import {
  type StoryStickerOverlay,
  type StoryTextOverlay,
  type StoryTextStyle,
  encodeAttachmentFile,
  renderFullHdStoryWithOverlays
} from '../services/mediaUtils';
import {
  type Story,
  type StoryMediaType,
  type StoryReaction,
  type StoryReactionType,
  type StoryView,
  STORY_REACTION_ITEMS,
  type UserProfile,
  formatStoryTimestamp,
  formatTimestamp
} from '../types/models';
import { AvatarView, ErrorAlert, NameWithBadge } from './CommonUi';

const TEXT_COLORS = [
  '#ffffff',
  '#0f172a',
  '#38bdf8',
  '#2563eb',
  '#f43f5e',
  '#f59e0b',
  '#10b981',
  '#a855f7'
];

const BADGE_STICKERS = [
  { label: 'VIBES ✨', color: '#2563eb' },
  { label: 'LOVE ❤️', color: '#e11d48' },
  { label: 'MOOD 🔥', color: '#ea580c' },
  { label: 'TODAY 📍', color: '#0d9488' },
  { label: 'NEW 🌟', color: '#7c3aed' },
  { label: 'CHILL ☕', color: '#475569' }
];

const EMOJI_STICKERS = [
  '❤️', '🔥', '😂', '😍', '✨', '🎉', '💯', '🥰',
  '😎', '🙌', '👏', '🌟', '⚡', '🌈', '💫', '🎵',
  '☕', '🌸', '🦋', '🚀', '🏆', '📸', '🫶', '💎'
];

export const StoriesTray: React.FC<{
  currentUser: UserProfile;
  stories: Story[];
  onCreateStory: () => void;
  onOpenStoryGroup: (ownerUid: string) => void;
}> = ({ currentUser, stories, onCreateStory, onOpenStoryGroup }) => {
  const grouped = React.useMemo(() => {
    const map = new Map<string, Story[]>();
    stories.forEach((s) => {
      const list = map.get(s.userId) || [];
      list.push(s);
      map.set(s.userId, list);
    });
    return Array.from(map.entries());
  }, [stories]);

  const myStories = stories.filter((s) => s.userId === currentUser.uid);

  return (
    <div className="flex items-center gap-3 overflow-x-auto px-4 py-3 border-b border-[var(--border-subtle)] bg-transparent">
      <div className="flex flex-col items-center gap-1 shrink-0">
        <div className="relative">
          <AvatarView
            avatarData={currentUser.avatarData}
            displayName={currentUser.displayName}
            size="md"
            hasStoryRing={myStories.length > 0}
            onClick={() => (myStories.length > 0 ? onOpenStoryGroup(currentUser.uid) : onCreateStory())}
          />
          <button
            type="button"
            onClick={onCreateStory}
            aria-label="Add story"
            className="absolute -bottom-0.5 -right-0.5 w-5 h-5 rounded-full bg-[#1E6FFF] text-white border-2 border-white dark:border-[#121A2B] flex items-center justify-center cursor-pointer"
          >
            <Plus size={12} />
          </button>
        </div>
        <span className="text-[11px] font-medium max-w-[60px] truncate">Your Story</span>
      </div>

      {grouped
        .filter(([uid]) => uid !== currentUser.uid)
        .map(([uid, items]) => {
          const first = items[0];
          return (
            <div key={uid} className="flex flex-col items-center gap-1 shrink-0">
              <AvatarView
                avatarData={first.authorAvatar}
                displayName={first.authorName}
                size="md"
                hasStoryRing
                onClick={() => onOpenStoryGroup(uid)}
              />
              <span className="text-[11px] font-medium max-w-[64px] truncate">
                {(first.authorName || 'User').split(' ')[0]}
              </span>
            </div>
          );
        })}
    </div>
  );
};

export const CreateStoryStudioModal: React.FC<{
  currentUser: UserProfile;
  onClose: () => void;
}> = ({ currentUser, onClose }) => {
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const stageRef = useRef<HTMLDivElement | null>(null);

  const [mediaFile, setMediaFile] = useState<File | null>(null);
  const [previewUrl, setPreviewUrl] = useState('');
  const [mediaType, setMediaType] = useState<StoryMediaType>('IMAGE');
  const [videoData, setVideoData] = useState('');
  const [cropFill, setCropFill] = useState(false);
  const [caption, setCaption] = useState('');
  const [publishing, setPublishing] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [textOverlays, setTextOverlays] = useState<StoryTextOverlay[]>([]);
  const [stickers, setStickers] = useState<StoryStickerOverlay[]>([]);
  const [showTextModal, setShowTextModal] = useState(false);
  const [showStickerPicker, setShowStickerPicker] = useState(false);

  const [draftText, setDraftText] = useState('');
  const [draftColor, setDraftColor] = useState('#ffffff');
  const [draftStyle, setDraftStyle] = useState<StoryTextStyle>('PILL');
  const [draftScale, setDraftScale] = useState(1);

  const dragTargetRef = useRef<{ kind: 'text' | 'sticker'; id: string } | null>(null);

  useEffect(() => {
    // Auto-open picker on launch if nothing selected yet
    const timer = setTimeout(() => fileInputRef.current?.click(), 180);
    return () => clearTimeout(timer);
  }, []);

  const handleFileChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setError(null);
    if (file.type.startsWith('video/')) {
      setMediaType('VIDEO');
      setMediaFile(file);
      try {
        const enc = await encodeAttachmentFile(file, 560_000);
        setVideoData(enc.dataUri);
        setPreviewUrl(enc.dataUri);
        setTextOverlays([]);
        setStickers([]);
      } catch {
        setError('Short video must be under 560 KB to publish.');
      }
    } else {
      setMediaType('IMAGE');
      setMediaFile(file);
      setVideoData('');
      setPreviewUrl(URL.createObjectURL(file));
    }
  };

  const handleStagePointerMove = (e: React.PointerEvent) => {
    const target = dragTargetRef.current;
    const stage = stageRef.current;
    if (!target || !stage) return;
    const rect = stage.getBoundingClientRect();
    const xFrac = Math.min(0.92, Math.max(0.08, (e.clientX - rect.left) / rect.width));
    const yFrac = Math.min(0.92, Math.max(0.08, (e.clientY - rect.top) / rect.height));
    if (target.kind === 'text') {
      setTextOverlays((prev) =>
        prev.map((t) => (t.id === target.id ? { ...t, xFraction: xFrac, yFraction: yFrac } : t))
      );
    } else {
      setStickers((prev) =>
        prev.map((s) => (s.id === target.id ? { ...s, xFraction: xFrac, yFraction: yFrac } : s))
      );
    }
  };

  const handlePublish = async () => {
    setError(null);
    setPublishing(true);
    try {
      let finalData = videoData;
      if (mediaType === 'IMAGE') {
        if (!mediaFile) throw new Error('Please choose a photo first.');
        finalData = await renderFullHdStoryWithOverlays(mediaFile, textOverlays, stickers);
      }
      await createStory({
        author: currentUser,
        mediaType,
        mediaData: finalData,
        caption
      });
      onClose();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to publish story');
    } finally {
      setPublishing(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-black text-white flex flex-col">
      <input
        ref={fileInputRef}
        type="file"
        accept="image/*,video/*"
        className="hidden"
        onChange={handleFileChange}
      />

      {/* Top Studio Controls */}
      <div className="px-4 py-3 flex items-center justify-between bg-gradient-to-b from-black/80 to-transparent z-20">
        <button
          type="button"
          onClick={onClose}
          className="w-10 h-10 rounded-full bg-white/15 backdrop-blur-md border border-white/25 hover:bg-white/25 flex items-center justify-center cursor-pointer transition"
        >
          <X size={20} />
        </button>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => fileInputRef.current?.click()}
            className="px-3 py-2 rounded-full bg-white/15 backdrop-blur-md border border-white/25 hover:bg-white/25 text-xs font-semibold flex items-center gap-1.5 cursor-pointer transition"
          >
            <ImagePlus size={16} />
            <span>Media</span>
          </button>
          {mediaType === 'IMAGE' && previewUrl && (
            <>
              <button
                type="button"
                onClick={() => setCropFill(!cropFill)}
                className="w-10 h-10 rounded-full bg-white/15 backdrop-blur-md border border-white/25 hover:bg-white/25 flex items-center justify-center cursor-pointer transition"
                title="Fit / Fill"
              >
                <Maximize2 size={17} />
              </button>
              <button
                type="button"
                onClick={() => {
                  setDraftText('');
                  setShowTextModal(true);
                }}
                className="w-10 h-10 rounded-full bg-white/15 backdrop-blur-md border border-white/25 hover:bg-white/25 flex items-center justify-center cursor-pointer transition"
                title="Add Text"
              >
                <Type size={18} />
              </button>
              <button
                type="button"
                onClick={() => setShowStickerPicker(true)}
                className="w-10 h-10 rounded-full bg-white/15 backdrop-blur-md border border-white/25 hover:bg-white/25 flex items-center justify-center cursor-pointer transition"
                title="Add Stickers"
              >
                <Smile size={18} />
              </button>
            </>
          )}
        </div>
      </div>

      {/* Full-Screen Canvas Stage */}
      <div
        ref={stageRef}
        onPointerMove={handleStagePointerMove}
        onPointerUp={() => {
          dragTargetRef.current = null;
        }}
        className="flex-1 relative flex items-center justify-center overflow-hidden select-none touch-none"
      >
        {!previewUrl ? (
          <button
            type="button"
            onClick={() => fileInputRef.current?.click()}
            className="flex flex-col items-center gap-3 p-8 rounded-3xl border border-dashed border-white/30 bg-white/5 hover:bg-white/10 cursor-pointer"
          >
            <ImagePlus size={44} className="text-[#00C2A8]" />
            <span className="font-semibold">Select Full HD Photo or Video</span>
            <span className="text-xs text-white/60">Add draggable text, emojis &amp; badges</span>
          </button>
        ) : mediaType === 'VIDEO' ? (
          <video src={previewUrl} controls className="max-h-full max-w-full rounded-xl" />
        ) : (
          <div className="relative w-full h-full flex items-center justify-center">
            <img
              src={previewUrl}
              alt="Story preview"
              className={`max-h-full max-w-full ${
                cropFill ? 'w-full h-full object-cover' : 'object-contain'
              }`}
            />

            {stickers.map((s) => (
              <div
                key={s.id}
                onPointerDown={() => {
                  dragTargetRef.current = { kind: 'sticker', id: s.id };
                }}
                onDoubleClick={() => setStickers((prev) => prev.filter((x) => x.id !== s.id))}
                style={{
                  left: `${s.xFraction * 100}%`,
                  top: `${s.yFraction * 100}%`,
                  transform: `translate(-50%, -50%) scale(${s.scale})`
                }}
                className="absolute cursor-move select-none"
                title="Drag to move, double-click to remove"
              >
                {s.isBadge ? (
                  <span
                    style={{ backgroundColor: s.badgeColor }}
                    className="px-4 py-1.5 rounded-full text-sm font-bold text-white shadow-lg"
                  >
                    {s.content}
                  </span>
                ) : (
                  <span className="text-5xl drop-shadow-lg">{s.content}</span>
                )}
              </div>
            ))}

            {textOverlays.map((t) => (
              <div
                key={t.id}
                onPointerDown={() => {
                  dragTargetRef.current = { kind: 'text', id: t.id };
                }}
                onDoubleClick={() => setTextOverlays((prev) => prev.filter((x) => x.id !== t.id))}
                style={{
                  left: `${t.xFraction * 100}%`,
                  top: `${t.yFraction * 100}%`,
                  transform: `translate(-50%, -50%) scale(${t.scale})`,
                  color: t.color,
                  backgroundColor:
                    t.style === 'PILL'
                      ? t.color === '#ffffff'
                        ? 'rgba(18,22,34,0.92)'
                        : 'rgba(255,255,255,0.94)'
                      : t.style === 'TRANSLUCENT'
                      ? 'rgba(10,14,24,0.62)'
                      : 'transparent',
                  textShadow:
                    t.style === 'NEON'
                      ? `0 0 18px ${t.color}`
                      : t.style === 'CLASSIC'
                      ? '0 2px 8px rgba(0,0,0,0.85)'
                      : 'none'
                }}
                className="absolute px-4 py-1.5 rounded-2xl font-bold text-xl text-center whitespace-pre-wrap cursor-move select-none max-w-[80%]"
                title="Drag to move, double-click to remove"
              >
                {t.text}
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Bottom Publish Bar */}
      <div className="p-4 bg-gradient-to-t from-black/90 to-black/30 space-y-2.5">
        {error && <ErrorAlert message={error} onDismiss={() => setError(null)} />}
        <div className="flex items-center gap-2.5 max-w-xl mx-auto">
          <input
            type="text"
            value={caption}
            onChange={(e) => setCaption(e.target.value.slice(0, 300))}
            placeholder="Add caption..."
            className="flex-1 px-4 py-2.5 rounded-full bg-white/15 border border-white/20 text-sm text-white placeholder:text-white/60 focus:outline-none"
          />
          <button
            type="button"
            disabled={publishing || !previewUrl}
            onClick={handlePublish}
            className="px-5 py-2.5 rounded-full bg-[#1E6FFF] hover:bg-[#1558D6] disabled:opacity-50 font-semibold text-sm flex items-center gap-2 cursor-pointer"
          >
            <Send size={16} />
            <span>{publishing ? 'Publishing...' : 'Share Story'}</span>
          </button>
        </div>
      </div>

      {/* Text Overlay Editor Modal */}
      {showTextModal && (
        <div className="fixed inset-0 z-50 bg-black/80 flex items-center justify-center p-4">
          <div className="w-full max-w-sm bg-[#121A2B] border border-white/15 rounded-3xl p-5 space-y-4">
            <h3 className="font-bold">Add Story Text</h3>
            <textarea
              rows={3}
              value={draftText}
              onChange={(e) => setDraftText(e.target.value)}
              placeholder="Write something..."
              autoFocus
              className="w-full p-3 rounded-2xl bg-white/10 text-white text-base focus:outline-none"
            />
            <div className="flex gap-2 flex-wrap">
              {(['PILL', 'CLASSIC', 'TRANSLUCENT', 'NEON'] as StoryTextStyle[]).map((st) => (
                <button
                  key={st}
                  type="button"
                  onClick={() => setDraftStyle(st)}
                  className={`px-3 py-1 rounded-full text-xs font-semibold cursor-pointer ${
                    draftStyle === st ? 'bg-[#1E6FFF] text-white' : 'bg-white/10 text-white/75'
                  }`}
                >
                  {st}
                </button>
              ))}
            </div>
            <div className="flex gap-2 flex-wrap">
              {TEXT_COLORS.map((c) => (
                <button
                  key={c}
                  type="button"
                  onClick={() => setDraftColor(c)}
                  style={{ backgroundColor: c }}
                  className={`w-7 h-7 rounded-full border-2 cursor-pointer ${
                    draftColor === c ? 'border-white scale-110' : 'border-transparent'
                  }`}
                />
              ))}
            </div>
            <div>
              <label className="text-xs text-white/70">Size</label>
              <input
                type="range"
                min={0.7}
                max={1.8}
                step={0.1}
                value={draftScale}
                onChange={(e) => setDraftScale(Number(e.target.value))}
                className="w-full"
              />
            </div>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setShowTextModal(false)} className="px-4 py-2 text-sm cursor-pointer">
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  if (draftText.trim()) {
                    setTextOverlays((prev) => [
                      ...prev,
                      {
                        id: `${Date.now()}`,
                        text: draftText.trim(),
                        color: draftColor,
                        style: draftStyle,
                        scale: draftScale,
                        xFraction: 0.5,
                        yFraction: 0.45
                      }
                    ]);
                  }
                  setShowTextModal(false);
                }}
                className="px-4 py-2 rounded-xl bg-[#1E6FFF] text-sm font-semibold cursor-pointer"
              >
                Add
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Sticker Picker Modal */}
      {showStickerPicker && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-end sm:items-center justify-center p-4">
          <div className="w-full max-w-md bg-[#121A2B] border border-white/15 rounded-3xl p-5 space-y-4">
            <div className="flex justify-between items-center">
              <h3 className="font-bold">Add Sticker</h3>
              <button type="button" onClick={() => setShowStickerPicker(false)} className="cursor-pointer">
                <X size={18} />
              </button>
            </div>
            <div className="flex flex-wrap gap-2">
              {BADGE_STICKERS.map((b) => (
                <button
                  key={b.label}
                  type="button"
                  onClick={() => {
                    setStickers((prev) => [
                      ...prev,
                      {
                        id: `${Date.now()}`,
                        content: b.label,
                        isBadge: true,
                        badgeColor: b.color,
                        scale: 1,
                        xFraction: 0.5,
                        yFraction: 0.55
                      }
                    ]);
                    setShowStickerPicker(false);
                  }}
                  style={{ backgroundColor: b.color }}
                  className="px-3.5 py-1.5 rounded-full text-xs font-bold text-white cursor-pointer"
                >
                  {b.label}
                </button>
              ))}
            </div>
            <div className="grid grid-cols-8 gap-2">
              {EMOJI_STICKERS.map((em) => (
                <button
                  key={em}
                  type="button"
                  onClick={() => {
                    setStickers((prev) => [
                      ...prev,
                      {
                        id: `${Date.now()}`,
                        content: em,
                        isBadge: false,
                        badgeColor: '#2563eb',
                        scale: 1,
                        xFraction: 0.5,
                        yFraction: 0.55
                      }
                    ]);
                    setShowStickerPicker(false);
                  }}
                  className="text-2xl p-1 hover:bg-white/10 rounded-xl cursor-pointer"
                >
                  {em}
                </button>
              ))}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

interface FloatingWebReaction {
  id: string;
  emoji: string;
  leftPct: number;
  driftPx: number;
  tiltDeg: number;
  durationSec: number;
  delayMs: number;
  sizePx: number;
}

export const StoryViewerModal: React.FC<{
  stories: Story[];
  currentUser: UserProfile;
  onClose: () => void;
  onOpenChat?: (chatId: string) => void;
  onOpenUserProfile?: (uid: string) => void;
}> = ({ stories, currentUser, onClose, onOpenChat, onOpenUserProfile }) => {
  const [index, setIndex] = useState(0);
  const [progressPct, setProgressPct] = useState(0);
  const [holdingPause, setHoldingPause] = useState(false);
  const [manualPaused, setManualPaused] = useState(false);
  const [showActivityModal, setShowActivityModal] = useState(false);
  const [activityTab, setActivityTab] = useState<'REACTIONS' | 'VIEWERS'>('REACTIONS');
  const [viewers, setViewers] = useState<StoryView[]>([]);
  const [storyReactions, setStoryReactions] = useState<StoryReaction[]>([]);
  const [myReaction, setMyReaction] = useState<StoryReactionType | null>(null);
  const [floatingReactions, setFloatingReactions] = useState<FloatingWebReaction[]>([]);
  const [replyText, setReplyText] = useState('');
  const [replyFocused, setReplyFocused] = useState(false);
  const [sendingReply, setSendingReply] = useState(false);
  const [sentReplyChatId, setSentReplyChatId] = useState<string | null>(null);
  const story = stories[index];
  const elapsedRef = useRef(0);
  const isPaused = holdingPause || manualPaused || replyFocused || sendingReply || showActivityModal;

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  useEffect(() => {
    if (!story) return;
    recordStoryView(story, currentUser);
    if (story.userId === currentUser.uid) {
      Promise.all([getStoryReactions(story.id), getStoryViewers(story.id)])
        .then(([reacs, views]) => {
          setStoryReactions(reacs);
          setViewers(views);
        })
        .catch(() => {});
    } else {
      setMyReaction(null);
      getMyStoryReaction(story.id)
        .then((res) => setMyReaction(res))
        .catch(() => {});
    }
  }, [story, currentUser]);

  useEffect(() => {
    elapsedRef.current = 0;
    setProgressPct(0);
    setFloatingReactions([]);
    setReplyText('');
    setSentReplyChatId(null);
  }, [story?.id]);

  useEffect(() => {
    if (!story) return;
    let rafId = 0;
    let lastTs = performance.now();
    const totalMs = 15_000;

    const tick = (now: number) => {
      const dt = Math.min(100, Math.max(0, now - lastTs));
      lastTs = now;
      if (!isPaused) {
        elapsedRef.current += dt;
        const pct = Math.min(100, (elapsedRef.current / totalMs) * 100);
        setProgressPct(pct);
        if (elapsedRef.current >= totalMs) {
          if (index < stories.length - 1) setIndex((i) => i + 1);
          else onClose();
          return;
        }
      }
      rafId = requestAnimationFrame(tick);
    };

    rafId = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(rafId);
  }, [index, stories.length, story, isPaused, onClose]);

  const spawnFloatingEmojiBurst = (emoji: string, slotIdx: number) => {
    const baseLeft = 22 + ((slotIdx + 0.5) / STORY_REACTION_ITEMS.length) * 56;
    const spawned: FloatingWebReaction[] = [0, 1, 2, 3].map((idx) => ({
      id: `fr_${Date.now()}_${Math.random().toString(36).slice(2, 7)}_${idx}`,
      emoji,
      leftPct: Math.max(10, Math.min(90, baseLeft + (Math.random() * 10 - 5))),
      driftPx: Math.round(Math.random() * 44 - 22),
      tiltDeg: Math.round(Math.random() * 24 - 12),
      durationSec: 1.2 + Math.random() * 0.45,
      delayMs: idx * 75,
      sizePx: idx === 0 ? 30 : Math.round(21 + Math.random() * 10)
    }));
    setFloatingReactions((prev) => [...prev.slice(-28), ...spawned]);
    spawned.forEach((item) => {
      window.setTimeout(() => {
        setFloatingReactions((prev) => prev.filter((p) => p.id !== item.id));
      }, Math.round(item.durationSec * 1000) + item.delayMs + 150);
    });
  };

  const handleTapReaction = (reactionType: StoryReactionType, emoji: string, slotIdx: number) => {
    setMyReaction(reactionType);
    playReactionPop();
    spawnFloatingEmojiBurst(emoji, slotIdx);
    reactToStory(story, currentUser, reactionType).catch(() => {});
  };

  const handleSendReply = async (e: React.FormEvent) => {
    e.preventDefault();
    const clean = replyText.trim();
    if (!clean || !story || sendingReply) return;
    setSendingReply(true);
    try {
      const chatId = await sendStoryReply(story, currentUser, clean);
      playSendPop();
      setReplyText('');
      setSentReplyChatId(chatId);
      window.setTimeout(() => {
        setSentReplyChatId((cur) => (cur === chatId ? null : cur));
      }, 5000);
    } catch {
      // keep text so user can retry
    } finally {
      setSendingReply(false);
    }
  };

  if (!story) return null;
  const isMine = story.userId === currentUser.uid;
  const distinctReactionEmojis = Array.from(
    new Set(
      storyReactions.map(
        (r) => STORY_REACTION_ITEMS.find((it) => it.type === r.reactionType)?.emoji || '❤️'
      )
    )
  ).slice(0, 3);

  return (
    <div className="fixed inset-0 z-50 bg-black text-white flex flex-col items-center justify-center p-2 sm:p-4 gap-2.5 animate-liquid-fade">
      {/* Rounded Facebook Stories-style Media Frame */}
      <div
        onPointerDown={() => setHoldingPause(true)}
        onPointerUp={() => setHoldingPause(false)}
        onPointerCancel={() => setHoldingPause(false)}
        className="relative flex-1 min-h-0 w-full max-w-[460px] rounded-[22px] overflow-hidden bg-slate-950 flex items-center justify-center select-none shadow-2xl border border-white/10"
      >
        {story.mediaType === 'VIDEO' ? (
          <video src={story.mediaData} controls autoPlay className="w-full h-full object-contain bg-black" />
        ) : (
          <img
            src={
              story.mediaData.startsWith('http') || story.mediaData.startsWith('data:')
                ? story.mediaData
                : `data:image/jpeg;base64,${story.mediaData}`
            }
            alt="Story"
            className="w-full h-full object-cover"
          />
        )}

        {/* Overlaid top gradient + segmented progress bars + author header */}
        <div
          onPointerDown={(e) => e.stopPropagation()}
          className="absolute inset-x-0 top-0 z-20 bg-gradient-to-b from-black/75 via-black/35 to-transparent px-3 pt-3 pb-6 space-y-2.5"
        >
          <div className="flex gap-1">
            {stories.map((s, idx) => (
              <div key={s.id} className="flex-1 h-[2.5px] rounded-full bg-white/35 overflow-hidden">
                <div
                  style={{
                    width: idx < index ? '100%' : idx === index ? `${progressPct}%` : '0%'
                  }}
                  className="h-full bg-white rounded-full"
                />
              </div>
            ))}
          </div>

          <div className="flex items-center justify-between gap-2">
            <button
              type="button"
              onClick={() => {
                if (onOpenUserProfile) {
                  onClose();
                  onOpenUserProfile(story.userId);
                }
              }}
              className="flex items-center gap-2 min-w-0 text-left cursor-pointer"
            >
              <AvatarView avatarData={story.authorAvatar} displayName={story.authorName} size="sm" />
              <div className="min-w-0">
                <NameWithBadge
                  name={story.authorName}
                  verified={story.authorVerified}
                  singleLine
                  className="text-xs font-bold text-white block drop-shadow"
                  badgeSize={13}
                />
                <div className="text-[10.5px] font-medium text-white/80 drop-shadow">
                  {formatStoryTimestamp(story.createdAt)}
                </div>
              </div>
            </button>

            <div className="flex items-center gap-1.5 shrink-0">
              <button
                type="button"
                onClick={() => setManualPaused((p) => !p)}
                aria-label={manualPaused ? 'Play story' : 'Pause story'}
                className="w-8 h-8 rounded-full bg-black/40 hover:bg-black/60 backdrop-blur-md text-white flex items-center justify-center cursor-pointer transition"
              >
                {manualPaused ? <Play size={14} className="ml-0.5" /> : <Pause size={14} />}
              </button>
              {isMine && (
                <button
                  type="button"
                  onClick={async () => {
                    await deleteStory(story.id);
                    onClose();
                  }}
                  aria-label="Delete story"
                  className="w-8 h-8 rounded-full bg-red-500/35 hover:bg-red-500/55 backdrop-blur-md text-red-100 flex items-center justify-center cursor-pointer transition"
                >
                  <Trash2 size={14} />
                </button>
              )}
              <button
                type="button"
                onClick={onClose}
                aria-label="Close story"
                className="w-8 h-8 rounded-full bg-black/40 hover:bg-black/60 backdrop-blur-md text-white flex items-center justify-center cursor-pointer transition"
              >
                <X size={16} />
              </button>
            </div>
          </div>
        </div>

        {/* Prev / Next arrows */}
        {index > 0 && (
          <button
            type="button"
            onPointerDown={(e) => e.stopPropagation()}
            onClick={() => setIndex((i) => i - 1)}
            aria-label="Previous story"
            className="absolute left-2.5 top-1/2 -translate-y-1/2 w-9 h-9 rounded-full bg-black/40 hover:bg-black/60 backdrop-blur-sm flex items-center justify-center cursor-pointer z-20 transition"
          >
            <ChevronLeft size={20} />
          </button>
        )}
        {index < stories.length - 1 && (
          <button
            type="button"
            onPointerDown={(e) => e.stopPropagation()}
            onClick={() => setIndex((i) => i + 1)}
            aria-label="Next story"
            className="absolute right-2.5 top-1/2 -translate-y-1/2 w-9 h-9 rounded-full bg-black/40 hover:bg-black/60 backdrop-blur-sm flex items-center justify-center cursor-pointer z-20 transition"
          >
            <ChevronRight size={20} />
          </button>
        )}

        {/* Facebook-style floating upward emoji bursts */}
        <div className="pointer-events-none absolute inset-0 overflow-hidden z-30">
          {floatingReactions.map((item) => (
            <span
              key={item.id}
              className="absolute bottom-14 animate-story-reaction select-none drop-shadow-lg"
              style={
                {
                  left: `${item.leftPct}%`,
                  fontSize: `${item.sizePx}px`,
                  animationDelay: `${item.delayMs}ms`,
                  '--drift-x': `${item.driftPx}px`,
                  '--tilt-deg': `${item.tiltDeg}deg`,
                  '--float-dur': `${item.durationSec}s`
                } as React.CSSProperties
              }
            >
              {item.emoji}
            </span>
          ))}
        </div>

        {/* Overlaid bottom caption & Reply sent pill inside frame */}
        {(story.caption || sentReplyChatId) && (
          <div
            onPointerDown={(e) => e.stopPropagation()}
            className="absolute inset-x-0 bottom-0 z-20 bg-gradient-to-t from-black/80 via-black/35 to-transparent px-4 pt-8 pb-3.5 flex flex-col items-center gap-2"
          >
            {sentReplyChatId && (
              <button
                type="button"
                onClick={() => {
                  if (onOpenChat) {
                    onClose();
                    onOpenChat(sentReplyChatId);
                  }
                }}
                className="px-3.5 py-1.5 rounded-full bg-[#1E6FFF] hover:bg-[#1558D6] text-white text-xs font-bold shadow-lg flex items-center gap-1.5 cursor-pointer transition animate-liquid-pop"
              >
                <span>Reply sent</span>
                {onOpenChat && <span className="opacity-85">&bull; Open Chat</span>}
              </button>
            )}
            {story.caption && (
              <div className="text-center text-xs sm:text-sm text-white/95 drop-shadow leading-snug">
                {story.caption}
              </div>
            )}
          </div>
        )}
      </div>

      {/* Slim Single-Row Facebook Stories Bottom Dock BELOW the rounded media card */}
      <div className="shrink-0 w-full max-w-[460px] flex items-center gap-2 px-1 pb-[max(0.25rem,env(safe-area-inset-bottom))]">
        {isMine ? (
          <button
            type="button"
            onClick={async () => {
              setActivityTab(storyReactions.length > 0 ? 'REACTIONS' : 'VIEWERS');
              setShowActivityModal(true);
              const [reacs, views] = await Promise.all([
                getStoryReactions(story.id),
                getStoryViewers(story.id)
              ]);
              setStoryReactions(reacs);
              setViewers(views);
            }}
            className="w-full h-11 px-4 rounded-full bg-white/12 hover:bg-white/18 border border-white/15 backdrop-blur-md flex items-center justify-between gap-3 cursor-pointer transition"
          >
            <div className="flex items-center gap-2 text-xs font-semibold text-white">
              <Eye size={15} />
              <span>
                {viewers.length} {viewers.length === 1 ? 'viewer' : 'viewers'} &bull;{' '}
                {storyReactions.length} {storyReactions.length === 1 ? 'reaction' : 'reactions'}
              </span>
            </div>
            {distinctReactionEmojis.length > 0 && (
              <div className="flex items-center -space-x-1.5">
                {distinctReactionEmojis.map((em, i) => (
                  <span
                    key={i}
                    className="w-6 h-6 rounded-full bg-slate-900 border border-white/30 flex items-center justify-center text-xs"
                  >
                    {em}
                  </span>
                ))}
              </div>
            )}
          </button>
        ) : (
          <>
            <form
              onSubmit={handleSendReply}
              className="flex-1 min-w-0 h-10 px-3.5 rounded-full bg-white/12 border border-white/20 backdrop-blur-md flex items-center gap-2"
            >
              <input
                type="text"
                value={replyText}
                onChange={(e) => setReplyText(e.target.value)}
                onFocus={() => setReplyFocused(true)}
                onBlur={() => setReplyFocused(false)}
                placeholder="Send message..."
                className="flex-1 min-w-0 bg-transparent text-xs sm:text-sm text-white placeholder:text-white/60 focus:outline-none"
              />
              {replyText.trim() && (
                <button
                  type="submit"
                  disabled={sendingReply}
                  aria-label="Send story reply"
                  className="w-7 h-7 rounded-full bg-[#1E6FFF] hover:bg-[#1558D6] disabled:opacity-60 text-white flex items-center justify-center shrink-0 cursor-pointer transition active:scale-90"
                >
                  <Send size={13} />
                </button>
              )}
            </form>

            <div className="flex items-center gap-1.5 overflow-x-auto no-scrollbar shrink-0 max-w-[46%]">
              {STORY_REACTION_ITEMS.map((item, idx) => {
                const selected = myReaction === item.type;
                return (
                  <button
                    key={item.type}
                    type="button"
                    aria-label={`React ${item.label}`}
                    title={item.label}
                    onClick={() => handleTapReaction(item.type, item.emoji, idx)}
                    className={`w-9 h-9 rounded-full flex items-center justify-center text-[17px] shrink-0 cursor-pointer transition-transform duration-150 active:scale-90 hover:scale-110 ${
                      selected
                        ? 'bg-[#1E6FFF]/75 ring-2 ring-[#38BDF8] scale-105 shadow-md'
                        : 'bg-white/12 hover:bg-white/22 border border-white/15'
                    }`}
                  >
                    <span>{item.emoji}</span>
                  </button>
                );
              })}
            </div>
          </>
        )}
      </div>

      {showActivityModal && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-end sm:items-center justify-center p-4">
          <div className="w-full max-w-sm bg-[#121A2B] border border-white/15 rounded-3xl p-5 space-y-3">
            <div className="flex items-center justify-between">
              <h4 className="font-bold">Story Activity</h4>
              <button type="button" onClick={() => setShowActivityModal(false)} className="cursor-pointer">
                <X size={18} />
              </button>
            </div>

            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => setActivityTab('REACTIONS')}
                className={`px-3 py-1.5 rounded-full text-xs font-semibold cursor-pointer ${
                  activityTab === 'REACTIONS'
                    ? 'bg-[#1E6FFF] text-white'
                    : 'bg-white/10 text-white/75 hover:bg-white/15'
                }`}
              >
                Reactions ({storyReactions.length})
              </button>
              <button
                type="button"
                onClick={() => setActivityTab('VIEWERS')}
                className={`px-3 py-1.5 rounded-full text-xs font-semibold cursor-pointer ${
                  activityTab === 'VIEWERS'
                    ? 'bg-[#1E6FFF] text-white'
                    : 'bg-white/10 text-white/75 hover:bg-white/15'
                }`}
              >
                Viewers ({viewers.length})
              </button>
            </div>

            {activityTab === 'REACTIONS' ? (
              <>
                {storyReactions.length > 0 && (
                  <div className="flex flex-wrap gap-1.5">
                    {STORY_REACTION_ITEMS.map((item) => {
                      const cnt = storyReactions.filter((r) => r.reactionType === item.type).length;
                      if (cnt === 0) return null;
                      return (
                        <span
                          key={item.type}
                          className="px-2.5 py-1 rounded-full bg-[#1E6FFF]/25 border border-[#38BDF8]/35 text-xs font-bold"
                        >
                          {item.emoji} {cnt}
                        </span>
                      );
                    })}
                  </div>
                )}
                {storyReactions.length === 0 ? (
                  <p className="text-xs text-white/60 py-2">No reactions yet.</p>
                ) : (
                  <div className="max-h-60 overflow-y-auto space-y-2">
                    {storyReactions.map((r) => {
                      const emoji =
                        STORY_REACTION_ITEMS.find((it) => it.type === r.reactionType)?.emoji || '❤️';
                      return (
                        <div key={r.id} className="flex items-center gap-2.5 p-2 rounded-xl bg-white/5">
                          <AvatarView avatarData={r.reactorAvatar} displayName={r.reactorName} size="sm" />
                          <div className="min-w-0 flex-1">
                            <div className="text-xs font-semibold truncate">{r.reactorName}</div>
                            <div className="text-[11px] text-white/60 truncate">@{r.reactorUsername}</div>
                          </div>
                          <span className="w-8 h-8 rounded-full bg-white/10 flex items-center justify-center text-base">
                            {emoji}
                          </span>
                        </div>
                      );
                    })}
                  </div>
                )}
              </>
            ) : viewers.length === 0 ? (
              <p className="text-xs text-white/60 py-2">No views yet.</p>
            ) : (
              <div className="max-h-60 overflow-y-auto space-y-2">
                {viewers.map((v) => (
                  <div key={v.id} className="flex items-center gap-2.5 p-2 rounded-xl bg-white/5">
                    <AvatarView avatarData={v.viewerAvatar} displayName={v.viewerName} size="sm" />
                    <div className="min-w-0 flex-1">
                      <div className="text-xs font-semibold truncate">{v.viewerName}</div>
                      <div className="text-[11px] text-white/60 truncate">@{v.viewerUsername}</div>
                    </div>
                    <span className="text-[11px] text-white/50">{formatTimestamp(v.viewedAt)}</span>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
};
