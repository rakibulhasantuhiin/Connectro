import React, { useEffect, useRef, useState } from 'react';
import {
  ChevronLeft,
  ChevronRight,
  Eye,
  ImagePlus,
  Maximize2,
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
  getStoryViewers,
  recordStoryView
} from '../services/connectroService';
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
  type StoryView,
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

export const StoryViewerModal: React.FC<{
  stories: Story[];
  currentUser: UserProfile;
  onClose: () => void;
}> = ({ stories, currentUser, onClose }) => {
  const [index, setIndex] = useState(0);
  const [progressPct, setProgressPct] = useState(0);
  const [holdingPause, setHoldingPause] = useState(false);
  const [viewers, setViewers] = useState<StoryView[] | null>(null);
  const story = stories[index];
  const elapsedRef = useRef(0);

  useEffect(() => {
    if (!story) return;
    recordStoryView(story, currentUser);
  }, [story, currentUser]);

  useEffect(() => {
    elapsedRef.current = 0;
    setProgressPct(0);
  }, [story?.id]);

  useEffect(() => {
    if (!story) return;
    let rafId = 0;
    let lastTs = performance.now();
    const totalMs = 15_000;

    const tick = (now: number) => {
      const dt = Math.min(100, Math.max(0, now - lastTs));
      lastTs = now;
      if (!viewers && !holdingPause) {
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
  }, [index, stories.length, story, viewers, holdingPause, onClose]);

  if (!story) return null;
  const isMine = story.userId === currentUser.uid;

  return (
    <div className="fixed inset-0 z-50 bg-black text-white flex flex-col">
      {/* Clean Top Bar ABOVE the story media frame (no name overlay over photo) */}
      <div className="p-3 space-y-2.5 bg-black z-10 shrink-0">
        <div className="flex gap-1">
          {stories.map((s, idx) => (
            <div key={s.id} className="flex-1 h-1 rounded-full bg-white/30 overflow-hidden">
              <div
                style={{
                  width: idx < index ? '100%' : idx === index ? `${progressPct}%` : '0%'
                }}
                className="h-full bg-white"
              />
            </div>
          ))}
        </div>

        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <AvatarView avatarData={story.authorAvatar} displayName={story.authorName} size="sm" />
            <div className="text-xs font-medium text-white/85">
              {formatStoryTimestamp(story.createdAt)}
            </div>
          </div>

          <div className="flex items-center gap-2">
            {isMine && (
              <>
                <button
                  type="button"
                  onClick={async () => {
                    const list = await getStoryViewers(story.id);
                    setViewers(list);
                  }}
                  className="px-3 py-1.5 rounded-full bg-white/15 backdrop-blur-md border border-white/25 text-xs font-semibold flex items-center gap-1.5 cursor-pointer transition"
                >
                  <Eye size={14} />
                  <span>Viewers</span>
                </button>
                <button
                  type="button"
                  onClick={async () => {
                    await deleteStory(story.id);
                    onClose();
                  }}
                  className="w-9 h-9 rounded-full bg-red-500/25 backdrop-blur-md border border-red-400/35 text-red-300 flex items-center justify-center cursor-pointer transition"
                >
                  <Trash2 size={16} />
                </button>
              </>
            )}
            <button
              type="button"
              onClick={onClose}
              className="w-9 h-9 rounded-full bg-white/15 backdrop-blur-md border border-white/25 flex items-center justify-center cursor-pointer transition"
            >
              <X size={18} />
            </button>
          </div>
        </div>
      </div>

      <div
        onPointerDown={() => setHoldingPause(true)}
        onPointerUp={() => setHoldingPause(false)}
        onPointerCancel={() => setHoldingPause(false)}
        className="flex-1 relative flex items-center justify-center overflow-hidden select-none"
      >
        {story.mediaType === 'VIDEO' ? (
          <video src={story.mediaData} controls autoPlay className="max-h-full max-w-full" />
        ) : (
          <img
            src={
              story.mediaData.startsWith('http') || story.mediaData.startsWith('data:')
                ? story.mediaData
                : `data:image/jpeg;base64,${story.mediaData}`
            }
            alt="Story"
            className="max-h-full max-w-full object-contain"
          />
        )}

        {index > 0 && (
          <button
            type="button"
            onClick={() => setIndex((i) => i - 1)}
            className="absolute left-3 w-10 h-10 rounded-full bg-black/45 flex items-center justify-center cursor-pointer"
          >
            <ChevronLeft size={22} />
          </button>
        )}
        {index < stories.length - 1 && (
          <button
            type="button"
            onClick={() => setIndex((i) => i + 1)}
            className="absolute right-3 w-10 h-10 rounded-full bg-black/45 flex items-center justify-center cursor-pointer"
          >
            <ChevronRight size={22} />
          </button>
        )}
      </div>

      {story.caption && (
        <div className="p-4 text-center bg-gradient-to-t from-black/85 to-transparent text-sm">
          {story.caption}
        </div>
      )}

      {viewers && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-end sm:items-center justify-center p-4">
          <div className="w-full max-w-sm bg-[#121A2B] border border-white/15 rounded-3xl p-5 space-y-3">
            <div className="flex items-center justify-between">
              <h4 className="font-bold">Story Viewers ({viewers.length})</h4>
              <button type="button" onClick={() => setViewers(null)} className="cursor-pointer">
                <X size={18} />
              </button>
            </div>
            {viewers.length === 0 ? (
              <p className="text-xs text-white/60">No views yet.</p>
            ) : (
              <div className="max-h-60 overflow-y-auto space-y-2">
                {viewers.map((v) => (
                  <div key={v.id} className="flex items-center gap-2.5 p-2 rounded-xl bg-white/5">
                    <AvatarView avatarData={v.viewerAvatar} displayName={v.viewerName} size="sm" />
                    <div className="min-w-0">
                      <div className="text-xs font-semibold">{v.viewerName}</div>
                      <div className="text-[11px] text-white/60">@{v.viewerUsername}</div>
                    </div>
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
