import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  Bookmark,
  BookmarkCheck,
  Globe,
  ImagePlus,
  MapPin,
  MessageCircle,
  MoreHorizontal,
  Palette,
  Send,
  Share2,
  Smile,
  ThumbsUp,
  Trash2,
  X
} from 'lucide-react';
import {
  clearPostDraft,
  createFeedPost,
  deletePostComment,
  loadPostDraft,
  observePostById,
  observePostComments,
  observePostReactions,
  savePostDraft,
  upsertPostComment
} from '../services/feedService';
import { compressImageToDataUri } from '../services/mediaUtils';
import { playReactionPop, playSendPop } from '../services/soundEffects';
import {
  type ComposerInitialTab,
  type FeedPost,
  type PostComment,
  type PostReaction,
  type PostReactionType,
  POST_CARD_THEMES,
  POST_FEELING_OPTIONS,
  POST_LOCATION_SUGGESTIONS,
  POST_MOOD_TAGS,
  POST_REACTIONS,
  type UserProfile,
  formatFeedTimestamp,
  getPostCardGradient,
  getPostReactionMeta,
  resolvedReactionsTotal,
  topReactionTypes
} from '../types/models';
import { AvatarView, ErrorAlert, LoadingSpinner, NameWithBadge } from './CommonUi';

function resolveMediaSrc(raw?: string): string {
  if (!raw) return '';
  if (raw.startsWith('http://') || raw.startsWith('https://') || raw.startsWith('data:')) {
    return raw;
  }
  return `data:image/jpeg;base64,${raw}`;
}

export const FeedPostCard: React.FC<{
  post: FeedPost;
  currentUid: string;
  isAdmin: boolean;
  myReaction?: PostReactionType | null;
  isSaved?: boolean;
  hasActiveStory?: boolean;
  showFullMedia?: boolean;
  onOpenAuthorStory?: () => void;
  onReact: (type: PostReactionType, forceSetWithoutToggleOff: boolean) => void;
  onOpenComments: () => void;
  onOpenPostDetail?: () => void;
  onOpenReactors: () => void;
  onShare: () => void;
  onToggleSave?: () => void;
  onOpenAuthorProfile: () => void;
  onDeletePost: () => void;
}> = ({
  post,
  currentUid,
  isAdmin,
  myReaction = null,
  isSaved = false,
  hasActiveStory = false,
  showFullMedia = false,
  onOpenAuthorStory,
  onReact,
  onOpenComments,
  onOpenPostDetail,
  onOpenReactors,
  onShare,
  onToggleSave,
  onOpenAuthorProfile,
  onDeletePost
}) => {
  const [showDock, setShowDock] = useState(false);
  const [showMenu, setShowMenu] = useState(false);
  const [heartBurstKey, setHeartBurstKey] = useState(0);
  const [reactPulseKey, setReactPulseKey] = useState(0);
  const [bookmarkPulseKey, setBookmarkPulseKey] = useState(0);

  const hoverShowTimerRef = useRef<number | null>(null);
  const hoverHideTimerRef = useRef<number | null>(null);
  const longPressTimerRef = useRef<number | null>(null);
  const didLongPressRef = useRef(false);
  const dockWrapRef = useRef<HTMLDivElement | null>(null);

  const activeMeta = getPostReactionMeta(myReaction);
  const topReactions = useMemo(() => topReactionTypes(post.reactionCounts, 3), [post.reactionCounts]);
  const totalReactions = resolvedReactionsTotal(post);
  const cardGradient = useMemo(
    () => (!post.mediaData ? getPostCardGradient(post.cardTheme) : null),
    [post.cardTheme, post.mediaData]
  );
  const isQuotePost = !cardGradient && !post.mediaData && post.text.length > 0 && post.text.length <= 140;
  const mediaSrc = resolveMediaSrc(post.mediaData);
  const canDelete = post.authorUid === currentUid || isAdmin;
  const openDetail = onOpenPostDetail || onOpenComments;

  const clearTimers = () => {
    if (hoverShowTimerRef.current) window.clearTimeout(hoverShowTimerRef.current);
    if (hoverHideTimerRef.current) window.clearTimeout(hoverHideTimerRef.current);
    if (longPressTimerRef.current) window.clearTimeout(longPressTimerRef.current);
    hoverShowTimerRef.current = null;
    hoverHideTimerRef.current = null;
    longPressTimerRef.current = null;
  };

  useEffect(() => clearTimers, []);

  useEffect(() => {
    if (!showDock) return;
    const onOutside = (e: PointerEvent) => {
      if (dockWrapRef.current && !dockWrapRef.current.contains(e.target as Node)) {
        setShowDock(false);
      }
    };
    document.addEventListener('pointerdown', onOutside);
    return () => document.removeEventListener('pointerdown', onOutside);
  }, [showDock]);

  const handleTriggerReact = (type: PostReactionType, forceSet: boolean) => {
    playReactionPop();
    setReactPulseKey((k) => k + 1);
    onReact(type, forceSet);
    setShowDock(false);
  };

  const handleDoubleClickLove = (e: React.MouseEvent) => {
    e.stopPropagation();
    playReactionPop();
    setHeartBurstKey((k) => k + 1);
    setReactPulseKey((k) => k + 1);
    onReact('LOVE', true);
  };

  const handlePointerEnterLike = (e: React.PointerEvent) => {
    if (e.pointerType !== 'mouse') return;
    if (hoverHideTimerRef.current) window.clearTimeout(hoverHideTimerRef.current);
    hoverShowTimerRef.current = window.setTimeout(() => setShowDock(true), 220);
  };

  const handlePointerLeaveLike = (e: React.PointerEvent) => {
    if (e.pointerType !== 'mouse') return;
    if (hoverShowTimerRef.current) window.clearTimeout(hoverShowTimerRef.current);
    hoverHideTimerRef.current = window.setTimeout(() => setShowDock(false), 260);
  };

  const handleTouchDownLike = (e: React.PointerEvent) => {
    if (e.pointerType === 'mouse') return;
    didLongPressRef.current = false;
    if (longPressTimerRef.current) window.clearTimeout(longPressTimerRef.current);
    longPressTimerRef.current = window.setTimeout(() => {
      didLongPressRef.current = true;
      setShowDock(true);
    }, 340);
  };

  const handleTouchUpLike = () => {
    if (longPressTimerRef.current) {
      window.clearTimeout(longPressTimerRef.current);
      longPressTimerRef.current = null;
    }
  };

  return (
    <article className="rounded-3xl bg-white/95 dark:bg-[#11192B]/90 border border-slate-900/10 dark:border-white/10 shadow-sm pt-3.5 pb-1 transition-colors">
      {/* Header */}
      <div className="px-4 flex items-center gap-2.5">
        <div
          className={`shrink-0 rounded-full ${hasActiveStory ? 'p-[2px] connectro-ring cursor-pointer' : 'cursor-pointer'}`}
          onClick={() => (hasActiveStory && onOpenAuthorStory ? onOpenAuthorStory() : onOpenAuthorProfile())}
        >
          <AvatarView
            avatarData={post.authorAvatar}
            displayName={post.authorName}
            size="md"
          />
        </div>

        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-x-1.5 gap-y-0.5 leading-snug">
            <button
              type="button"
              onClick={onOpenAuthorProfile}
              className="font-bold text-sm hover:underline cursor-pointer truncate max-w-full"
            >
              <NameWithBadge name={post.authorName} verified={post.authorVerified} badgeSize={14} />
            </button>
            {post.feeling && (
              <span className="text-xs text-[var(--text-secondary)]">is {post.feeling}</span>
            )}
          </div>
          <div className="flex flex-wrap items-center gap-x-1.5 text-[11px] text-[var(--text-secondary)] mt-0.5">
            <span>{formatFeedTimestamp(post.createdAt)}</span>
            {post.location && (
              <>
                <span>&bull;</span>
                <span className="inline-flex items-center gap-0.5">
                  <MapPin size={11} className="text-[#1E6FFF]" />
                  {post.location}
                </span>
              </>
            )}
            <span>&bull;</span>
            <Globe size={11} />
            {post.moodTag && (
              <span className="ml-1 px-2 py-0.5 rounded-full bg-[#1E6FFF]/10 text-[#1E6FFF] font-semibold text-[10px]">
                {post.moodTag}
              </span>
            )}
          </div>
        </div>

        <div className="flex items-center gap-0.5 shrink-0 relative">
          {onToggleSave && (
            <button
              type="button"
              onClick={() => {
                setBookmarkPulseKey((k) => k + 1);
                onToggleSave();
              }}
              aria-label={isSaved ? 'Remove bookmark' : 'Save post'}
              title={isSaved ? 'Saved' : 'Save post'}
              className={`w-10 h-10 rounded-full flex items-center justify-center hover:bg-[var(--bg-surface-variant)] transition cursor-pointer ${
                isSaved ? 'text-[#1E6FFF]' : 'text-[var(--text-secondary)]'
              }`}
            >
              <span key={bookmarkPulseKey} className={bookmarkPulseKey > 0 ? 'animate-feed-pulse inline-flex' : 'inline-flex'}>
                {isSaved ? <BookmarkCheck size={19} /> : <Bookmark size={19} />}
              </span>
            </button>
          )}

          {canDelete && (
            <>
              <button
                type="button"
                onClick={() => setShowMenu((v) => !v)}
                aria-label="Post options"
                className="w-10 h-10 rounded-full flex items-center justify-center text-[var(--text-secondary)] hover:bg-[var(--bg-surface-variant)] transition cursor-pointer"
              >
                <MoreHorizontal size={19} />
              </button>
              {showMenu && (
                <div
                  className="absolute right-0 top-11 z-20 min-w-36 rounded-2xl liquid-glass-strong border border-[var(--border-subtle)] p-1.5 shadow-xl"
                  onMouseLeave={() => setShowMenu(false)}
                >
                  <button
                    type="button"
                    onClick={() => {
                      setShowMenu(false);
                      onDeletePost();
                    }}
                    className="w-full px-3 py-2 rounded-xl text-left text-xs font-semibold text-red-500 hover:bg-red-500/10 flex items-center gap-2 cursor-pointer"
                  >
                    <Trash2 size={14} />
                    <span>Delete Post</span>
                  </button>
                </div>
              )}
            </>
          )}
        </div>
      </div>

      {/* Caption / Body */}
      {cardGradient ? (
        <div
          onClick={openDetail}
          onDoubleClick={handleDoubleClickLove}
          style={{ background: cardGradient }}
          className="relative mx-3 mt-3 min-h-[210px] rounded-2xl p-6 flex items-center justify-center text-center cursor-pointer select-none overflow-hidden"
        >
          <p className="text-white text-xl sm:text-2xl font-bold leading-snug whitespace-pre-wrap break-words drop-shadow">
            {post.text}
          </p>
          {heartBurstKey > 0 && (
            <span
              key={heartBurstKey}
              className="pointer-events-none absolute left-1/2 top-1/2 text-6xl animate-feed-heart"
            >
              ❤️
            </span>
          )}
        </div>
      ) : isQuotePost ? (
        <div
          onClick={openDetail}
          onDoubleClick={handleDoubleClickLove}
          className="relative mx-3 mt-3 rounded-2xl bg-[var(--bg-surface-variant)]/55 px-5 py-4 cursor-pointer select-none"
        >
          <p className="text-base sm:text-lg font-medium leading-relaxed whitespace-pre-wrap break-words">
            {post.text}
          </p>
          {heartBurstKey > 0 && (
            <span
              key={heartBurstKey}
              className="pointer-events-none absolute left-1/2 top-1/2 text-6xl animate-feed-heart"
            >
              ❤️
            </span>
          )}
        </div>
      ) : (
        post.text && (
          <div
            onClick={openDetail}
            className="px-4 mt-2.5 cursor-pointer"
          >
            <p className="text-sm sm:text-[15px] leading-relaxed whitespace-pre-wrap break-words">
              {post.text}
            </p>
          </div>
        )
      )}

      {/* Photo */}
      {mediaSrc && (
        <div
          onClick={openDetail}
          onDoubleClick={handleDoubleClickLove}
          className="relative mt-3 mx-3 rounded-2xl overflow-hidden bg-slate-900/5 dark:bg-black/30 cursor-pointer select-none"
        >
          <img
            src={mediaSrc}
            alt={post.text || `Post by ${post.authorName}`}
            loading="lazy"
            className={`w-full block ${
              showFullMedia ? 'max-h-[680px] object-contain bg-black/90' : 'max-h-[480px] object-cover'
            }`}
          />
          {heartBurstKey > 0 && (
            <span
              key={heartBurstKey}
              className="pointer-events-none absolute left-1/2 top-1/2 text-6xl drop-shadow-lg animate-feed-heart"
            >
              ❤️
            </span>
          )}
        </div>
      )}

      {/* Counts Summary Row */}
      {(totalReactions > 0 || post.commentsCount > 0 || post.sharesCount > 0) && (
        <div className="px-4 pt-2.5 pb-1.5 flex items-center justify-between gap-2 text-xs text-[var(--text-secondary)]">
          <button
            type="button"
            onClick={totalReactions > 0 ? onOpenReactors : undefined}
            className={`inline-flex items-center gap-1.5 min-h-[24px] ${
              totalReactions > 0 ? 'hover:underline cursor-pointer' : 'cursor-default'
            }`}
          >
            {topReactions.length > 0 && (
              <span className="inline-flex -space-x-1">
                {topReactions.map((r) => (
                  <span
                    key={r.type}
                    className="w-5 h-5 rounded-full bg-white dark:bg-[#18243A] ring-1 ring-slate-900/10 dark:ring-white/15 flex items-center justify-center text-[11px]"
                  >
                    {r.emoji}
                  </span>
                ))}
              </span>
            )}
            {totalReactions > 0 && <span className="font-semibold">{totalReactions}</span>}
          </button>

          <div className="flex items-center gap-3">
            {post.commentsCount > 0 && (
              <button
                type="button"
                onClick={onOpenComments}
                className="hover:underline cursor-pointer"
              >
                {post.commentsCount} {post.commentsCount === 1 ? 'comment' : 'comments'}
              </button>
            )}
            {post.sharesCount > 0 && (
              <span>
                {post.sharesCount} {post.sharesCount === 1 ? 'share' : 'shares'}
              </span>
            )}
          </div>
        </div>
      )}

      <div className="mx-3 mt-1.5 border-t border-slate-900/10 dark:border-white/10" />

      {/* Balanced 3-button centered Action Bar (ZERO layout shift — floating reaction overlay!) */}
      <div className="relative px-2 py-1 grid grid-cols-3 items-center gap-1">
        {/* Like / Long-press or Hover Reaction Overlay */}
        <div
          ref={dockWrapRef}
          className="relative flex justify-center"
          onPointerEnter={handlePointerEnterLike}
          onPointerLeave={handlePointerLeaveLike}
        >
          {showDock && (
            <div
              role="menu"
              aria-label="Choose a reaction"
              className="absolute bottom-full left-1/2 mb-2 z-30 flex items-center gap-0.5 px-2.5 py-1.5 rounded-full liquid-glass-strong border border-white/40 dark:border-white/20 shadow-2xl animate-feed-dock whitespace-nowrap"
            >
              {POST_REACTIONS.map((item, idx) => {
                const isSelected = myReaction === item.type;
                return (
                  <button
                    key={item.type}
                    type="button"
                    title={item.label}
                    aria-label={item.label}
                    onClick={(e) => {
                      e.stopPropagation();
                      handleTriggerReact(item.type, false);
                    }}
                    style={{ animationDelay: `${idx * 22}ms` }}
                    className={`w-10 h-10 rounded-full flex items-center justify-center text-2xl transition-transform duration-150 hover:scale-135 hover:-translate-y-1.5 active:scale-95 cursor-pointer animate-feed-emoji ${
                      isSelected ? 'bg-[#1E6FFF]/18 ring-1 ring-[#1E6FFF]/40' : ''
                    }`}
                  >
                    {item.emoji}
                  </button>
                );
              })}
            </div>
          )}

          <button
            type="button"
            onPointerDown={handleTouchDownLike}
            onPointerUp={handleTouchUpLike}
            onPointerCancel={handleTouchUpLike}
            onContextMenu={(e) => {
              e.preventDefault();
              setShowDock(true);
            }}
            onClick={() => {
              if (didLongPressRef.current) {
                didLongPressRef.current = false;
                return;
              }
              handleTriggerReact(myReaction || 'LIKE', false);
            }}
            style={activeMeta ? { color: activeMeta.color } : undefined}
            className={`w-full min-h-[44px] rounded-2xl flex items-center justify-center gap-2 text-xs sm:text-sm font-semibold transition hover:bg-[var(--bg-surface-variant)]/75 active:scale-95 cursor-pointer select-none ${
              activeMeta ? '' : 'text-[var(--text-secondary)]'
            }`}
          >
            <span
              key={`${reactPulseKey}_${myReaction || 'none'}`}
              className={reactPulseKey > 0 ? 'animate-feed-pulse inline-flex' : 'inline-flex'}
            >
              {activeMeta ? (
                <span className="text-lg leading-none">{activeMeta.emoji}</span>
              ) : (
                <ThumbsUp size={18} />
              )}
            </span>
            <span>{activeMeta ? activeMeta.label : 'Like'}</span>
          </button>
        </div>

        {/* Comment */}
        <button
          type="button"
          onClick={onOpenComments}
          className="w-full min-h-[44px] rounded-2xl flex items-center justify-center gap-2 text-xs sm:text-sm font-semibold text-[var(--text-secondary)] hover:bg-[var(--bg-surface-variant)]/75 active:scale-95 transition cursor-pointer"
        >
          <MessageCircle size={18} />
          <span>Comment</span>
        </button>

        {/* Share */}
        <button
          type="button"
          onClick={onShare}
          className="w-full min-h-[44px] rounded-2xl flex items-center justify-center gap-2 text-xs sm:text-sm font-semibold text-[var(--text-secondary)] hover:bg-[var(--bg-surface-variant)]/75 active:scale-95 transition cursor-pointer"
        >
          <Share2 size={18} />
          <span>Share</span>
        </button>
      </div>
    </article>
  );
};

// ---------- Reactors Modal ----------

export const ReactorsModal: React.FC<{
  postId: string;
  onClose: () => void;
  onOpenUserProfile: (uid: string) => void;
}> = ({ postId, onClose, onOpenUserProfile }) => {
  const [reactors, setReactors] = useState<PostReaction[]>([]);
  const [loading, setLoading] = useState(true);
  const [filterType, setFilterType] = useState<PostReactionType | 'ALL'>('ALL');

  useEffect(() => {
    setLoading(true);
    const unsub = observePostReactions(postId, (list) => {
      setReactors(list);
      setLoading(false);
    });
    return () => unsub();
  }, [postId]);

  const countsByType = useMemo(() => {
    const map: Partial<Record<PostReactionType, number>> = {};
    for (const r of reactors) {
      map[r.type] = (map[r.type] || 0) + 1;
    }
    return map;
  }, [reactors]);

  const visible = useMemo(
    () => (filterType === 'ALL' ? reactors : reactors.filter((r) => r.type === filterType)),
    [reactors, filterType]
  );

  return (
    <div
      className="fixed inset-0 z-50 bg-black/50 backdrop-blur-sm flex items-center justify-center p-4 animate-liquid-fade"
      onClick={onClose}
    >
      <div
        className="w-full max-w-md max-h-[82vh] flex flex-col liquid-glass-strong rounded-3xl overflow-hidden shadow-2xl animate-liquid-pop"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="px-5 py-3.5 flex items-center justify-between border-b border-[var(--border-subtle)]">
          <h3 className="font-bold text-base">Reactions ({reactors.length})</h3>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close reactions"
            className="w-9 h-9 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
          >
            <X size={18} />
          </button>
        </div>

        <div className="px-4 py-2.5 flex items-center gap-1.5 overflow-x-auto no-scrollbar border-b border-[var(--border-subtle)]/60">
          <button
            type="button"
            onClick={() => setFilterType('ALL')}
            className={`px-3 py-1.5 rounded-full text-xs font-semibold shrink-0 cursor-pointer transition ${
              filterType === 'ALL'
                ? 'bg-[#1E6FFF] text-white'
                : 'bg-[var(--bg-surface-variant)] text-[var(--text-secondary)]'
            }`}
          >
            All {reactors.length}
          </button>
          {POST_REACTIONS.filter((r) => (countsByType[r.type] || 0) > 0).map((r) => (
            <button
              key={r.type}
              type="button"
              onClick={() => setFilterType(r.type)}
              className={`px-3 py-1.5 rounded-full text-xs font-semibold shrink-0 cursor-pointer transition inline-flex items-center gap-1 ${
                filterType === r.type
                  ? 'bg-[#1E6FFF] text-white'
                  : 'bg-[var(--bg-surface-variant)] text-[var(--text-primary)]'
              }`}
            >
              <span>{r.emoji}</span>
              <span>{countsByType[r.type]}</span>
            </button>
          ))}
        </div>

        <div className="flex-1 overflow-y-auto p-3 space-y-1.5">
          {loading ? (
            <LoadingSpinner label="Loading reactions..." />
          ) : visible.length === 0 ? (
            <div className="py-10 text-center text-sm text-[var(--text-secondary)]">
              No reactions yet.
            </div>
          ) : (
            visible.map((r) => {
              const meta = getPostReactionMeta(r.type);
              return (
                <button
                  key={r.id}
                  type="button"
                  onClick={() => {
                    onClose();
                    onOpenUserProfile(r.userId);
                  }}
                  className="w-full flex items-center gap-3 p-2.5 rounded-2xl hover:bg-[var(--bg-surface-variant)]/60 transition text-left cursor-pointer"
                >
                  <div className="relative shrink-0">
                    <AvatarView avatarData={r.userAvatar} displayName={r.userName} size="sm" />
                    <span className="absolute -bottom-1 -right-1 w-5 h-5 rounded-full bg-white dark:bg-[#11192B] ring-1 ring-black/10 flex items-center justify-center text-[11px]">
                      {meta?.emoji || '👍'}
                    </span>
                  </div>
                  <div className="min-w-0 flex-1">
                    <div className="text-sm font-semibold truncate">{r.userName}</div>
                    <div className="text-xs text-[var(--text-secondary)] truncate">@{r.userUsername}</div>
                  </div>
                </button>
              );
            })
          )}
        </div>
      </div>
    </div>
  );
};

// ---------- Full-Screen / Spacious Create Post Modal with Auto-Saved Drafts ----------

export const CreatePostModal: React.FC<{
  currentUser: UserProfile;
  initialTab?: ComposerInitialTab;
  onClose: (savedDraft: boolean) => void;
  onPublished: (postId: string) => void;
}> = ({ currentUser, initialTab = 'NONE', onClose, onPublished }) => {
  const initialDraft = useMemo(() => loadPostDraft(currentUser.uid), [currentUser.uid]);
  const [text, setText] = useState(initialDraft?.text || '');
  const [mediaData, setMediaData] = useState(initialDraft?.mediaData || '');
  const [moodTag, setMoodTag] = useState(initialDraft?.moodTag || '');
  const [feeling, setFeeling] = useState(initialDraft?.feeling || '');
  const [location, setLocation] = useState(initialDraft?.location || '');
  const [cardTheme, setCardTheme] = useState(initialDraft?.cardTheme || '');
  const [activePanel, setActivePanel] = useState<string>(() => {
    if (initialTab === 'FEELING') return 'FEELING';
    if (initialTab === 'LOCATION') return 'LOCATION';
    if (initialTab === 'THEME') return 'THEME';
    return '';
  });
  const [compressing, setCompressing] = useState(false);
  const [posting, setPosting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const publishedRef = useRef(false);

  const hasContent = Boolean(
    text.trim() || mediaData || moodTag || feeling || location.trim() || cardTheme
  );

  // Auto-save draft (300ms debounce)
  useEffect(() => {
    if (publishedRef.current) return;
    const t = window.setTimeout(() => {
      savePostDraft(currentUser.uid, { text, mediaData, moodTag, feeling, location, cardTheme });
    }, 300);
    return () => clearTimeout(t);
  }, [currentUser.uid, text, mediaData, moodTag, feeling, location, cardTheme]);

  // Auto-open file picker if launched via Photo shortcut (when no existing draft photo)
  useEffect(() => {
    if (initialTab === 'PHOTO' && !mediaData) {
      const t = window.setTimeout(() => fileInputRef.current?.click(), 180);
      return () => clearTimeout(t);
    }
  }, [initialTab]); // eslint-disable-line react-hooks/exhaustive-deps

  const handleClose = () => {
    if (!publishedRef.current) {
      savePostDraft(currentUser.uid, { text, mediaData, moodTag, feeling, location, cardTheme });
    }
    onClose(hasContent && !publishedRef.current);
  };

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') handleClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  });

  const handleFileSelected = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    setError(null);
    setCompressing(true);
    try {
      const encoded = await compressImageToDataUri(file, 1280, 620_000);
      setMediaData(encoded.dataUri);
      setCardTheme('');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not process selected photo.');
    } finally {
      setCompressing(false);
    }
  };

  const handleClearDraft = () => {
    setText('');
    setMediaData('');
    setMoodTag('');
    setFeeling('');
    setLocation('');
    setCardTheme('');
    setActivePanel('');
    clearPostDraft(currentUser.uid);
  };

  const handleSubmit = async () => {
    if (!text.trim() && !mediaData) {
      setError('Write something or attach a photo to post.');
      return;
    }
    setPosting(true);
    setError(null);
    try {
      const postId = await createFeedPost(currentUser, {
        text,
        mediaData,
        moodTag,
        feeling,
        location,
        cardTheme: mediaData ? '' : cardTheme
      });
      publishedRef.current = true;
      clearPostDraft(currentUser.uid);
      playSendPop();
      onPublished(postId);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not publish post.');
    } finally {
      setPosting(false);
    }
  };

  const activeGradient = !mediaData ? getPostCardGradient(cardTheme) : null;

  return (
    <div className="fixed inset-0 z-50 bg-black/55 backdrop-blur-sm flex items-stretch sm:items-center justify-center sm:p-5 animate-liquid-fade">
      <div className="w-full sm:max-w-xl sm:max-h-[90vh] flex flex-col bg-[var(--bg-app)] sm:bg-[var(--bg-surface)] sm:rounded-3xl sm:border border-[var(--border-subtle)] shadow-2xl overflow-hidden animate-liquid-pop">
        {/* Top Bar */}
        <div className="px-4 py-3 flex items-center gap-2 border-b border-[var(--border-subtle)] liquid-glass-strong shrink-0">
          <button
            type="button"
            onClick={handleClose}
            aria-label="Close composer"
            className="w-9 h-9 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
          >
            <X size={18} />
          </button>
          <div className="flex-1 min-w-0">
            <h2 className="font-bold text-base leading-tight">Create Post</h2>
            <p className="text-[11px] text-[var(--text-secondary)]">
              {hasContent ? 'Auto-saving draft locally' : 'Share with everyone on Connectro'}
            </p>
          </div>
          {hasContent && (
            <button
              type="button"
              onClick={handleClearDraft}
              className="px-2.5 py-1.5 rounded-xl text-xs font-semibold text-red-500 hover:bg-red-500/10 cursor-pointer"
            >
              Clear
            </button>
          )}
          <button
            type="button"
            disabled={posting || compressing || (!text.trim() && !mediaData)}
            onClick={handleSubmit}
            className="px-4 py-2 rounded-full bg-[#1E6FFF] hover:bg-[#1558D6] disabled:opacity-45 text-white text-xs font-bold cursor-pointer transition"
          >
            {posting ? 'Posting...' : 'Post'}
          </button>
        </div>

        {/* Scrollable Body */}
        <div className="flex-1 overflow-y-auto p-4 space-y-4">
          {error && <ErrorAlert message={error} onDismiss={() => setError(null)} />}

          {/* Author Strip */}
          <div className="flex items-center gap-3">
            <AvatarView avatarData={currentUser.avatarData} displayName={currentUser.displayName} size="md" />
            <div className="min-w-0 flex-1">
              <div className="flex flex-wrap items-center gap-1.5">
                <NameWithBadge name={currentUser.displayName} verified={currentUser.verified} className="font-bold text-sm" badgeSize={14} />
                {feeling && <span className="text-xs text-[var(--text-secondary)]">is {feeling}</span>}
              </div>
              <div className="flex flex-wrap items-center gap-2 mt-0.5 text-[11px] text-[var(--text-secondary)]">
                <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-[var(--bg-surface-variant)] font-semibold">
                  <Globe size={11} /> Public
                </span>
                {location.trim() && (
                  <span className="inline-flex items-center gap-0.5 text-[#1E6FFF] font-semibold">
                    <MapPin size={11} /> {location.trim()}
                  </span>
                )}
              </div>
            </div>
          </div>

          {/* Editor: Gradient Card OR Normal Text */}
          {activeGradient ? (
            <div
              style={{ background: activeGradient }}
              className="min-h-[210px] rounded-2xl p-6 flex items-center justify-center relative"
            >
              <textarea
                value={text}
                onChange={(e) => setText(e.target.value.slice(0, 1000))}
                placeholder="Write something bold..."
                rows={4}
                autoFocus
                className="w-full bg-transparent text-white placeholder-white/75 text-center text-xl sm:text-2xl font-bold resize-none focus:outline-none"
              />
            </div>
          ) : (
            <textarea
              value={text}
              onChange={(e) => setText(e.target.value.slice(0, 1000))}
              placeholder={`What's on your mind, ${currentUser.displayName.split(' ')[0]}?`}
              rows={mediaData ? 3 : 5}
              autoFocus
              className="w-full bg-transparent text-base sm:text-lg leading-relaxed resize-none focus:outline-none placeholder:text-[var(--text-secondary)]"
            />
          )}

          {/* Photo Preview */}
          {compressing && (
            <div className="py-6 flex justify-center">
              <LoadingSpinner label="Optimizing photo..." />
            </div>
          )}
          {mediaData && !compressing && (
            <div className="relative rounded-2xl overflow-hidden border border-[var(--border-subtle)] bg-black/5">
              <img src={mediaData} alt="Selected preview" className="w-full max-h-[420px] object-contain" />
              <button
                type="button"
                onClick={() => setMediaData('')}
                aria-label="Remove photo"
                className="absolute top-2.5 right-2.5 w-9 h-9 rounded-full bg-black/65 text-white flex items-center justify-center cursor-pointer hover:bg-black/85"
              >
                <X size={18} />
              </button>
            </div>
          )}

          {/* Expandable Option Panels */}
          {activePanel === 'FEELING' && (
            <div className="p-3 rounded-2xl bg-[var(--bg-surface-variant)]/55 space-y-2">
              <div className="flex items-center justify-between">
                <span className="text-xs font-bold">How are you feeling?</span>
                {feeling && (
                  <button type="button" onClick={() => setFeeling('')} className="text-[11px] text-[#1E6FFF] font-semibold cursor-pointer">
                    Remove
                  </button>
                )}
              </div>
              <div className="flex flex-wrap gap-1.5">
                {POST_FEELING_OPTIONS.map((opt) => (
                  <button
                    key={opt}
                    type="button"
                    onClick={() => setFeeling(feeling === opt ? '' : opt)}
                    className={`px-3 py-1.5 rounded-full text-xs font-semibold cursor-pointer transition ${
                      feeling === opt
                        ? 'bg-[#1E6FFF] text-white'
                        : 'bg-[var(--bg-surface)] border border-[var(--border-subtle)] hover:border-[#1E6FFF]/50'
                    }`}
                  >
                    {opt}
                  </button>
                ))}
              </div>
            </div>
          )}

          {activePanel === 'LOCATION' && (
            <div className="p-3 rounded-2xl bg-[var(--bg-surface-variant)]/55 space-y-2.5">
              <div className="flex items-center justify-between">
                <span className="text-xs font-bold">Add Location</span>
                {location && (
                  <button type="button" onClick={() => setLocation('')} className="text-[11px] text-[#1E6FFF] font-semibold cursor-pointer">
                    Remove
                  </button>
                )}
              </div>
              <input
                type="text"
                value={location}
                onChange={(e) => setLocation(e.target.value.slice(0, 80))}
                placeholder="Type a city or place..."
                className="w-full px-3.5 py-2 rounded-xl bg-[var(--bg-surface)] border border-[var(--border-subtle)] text-sm focus:outline-none focus:ring-2 focus:ring-[#1E6FFF]"
              />
              <div className="flex flex-wrap gap-1.5">
                {POST_LOCATION_SUGGESTIONS.map((loc) => (
                  <button
                    key={loc}
                    type="button"
                    onClick={() => setLocation(loc)}
                    className="px-2.5 py-1 rounded-full text-[11px] font-semibold bg-[var(--bg-surface)] border border-[var(--border-subtle)] hover:border-[#1E6FFF]/50 cursor-pointer"
                  >
                    {loc}
                  </button>
                ))}
              </div>
            </div>
          )}

          {activePanel === 'THEME' && !mediaData && (
            <div className="p-3 rounded-2xl bg-[var(--bg-surface-variant)]/55 space-y-2">
              <span className="text-xs font-bold block">Background Style</span>
              <div className="flex items-center gap-2 overflow-x-auto no-scrollbar pb-1">
                <button
                  type="button"
                  onClick={() => setCardTheme('')}
                  className={`w-10 h-10 rounded-xl shrink-0 bg-[var(--bg-surface)] border-2 text-[10px] font-bold cursor-pointer ${
                    !cardTheme ? 'border-[#1E6FFF]' : 'border-[var(--border-subtle)]'
                  }`}
                >
                  Aa
                </button>
                {POST_CARD_THEMES.map((t) => (
                  <button
                    key={t.id}
                    type="button"
                    title={t.label}
                    onClick={() => setCardTheme(t.id)}
                    style={{ background: t.gradient }}
                    className={`w-10 h-10 rounded-xl shrink-0 cursor-pointer border-2 transition ${
                      cardTheme === t.id ? 'border-white scale-110 shadow-md ring-2 ring-[#1E6FFF]' : 'border-transparent'
                    }`}
                  />
                ))}
              </div>
            </div>
          )}
        </div>

        {/* Pinned Bottom Bar: Vibe/Tag Chips + Add to Post Tray */}
        <div className="border-t border-[var(--border-subtle)] bg-[var(--bg-surface)] p-3 space-y-2.5 shrink-0">
          <div className="flex items-center gap-1.5 overflow-x-auto no-scrollbar">
            <span className="text-[11px] font-bold text-[var(--text-secondary)] mr-1 shrink-0">Vibe:</span>
            {POST_MOOD_TAGS.map((tag) => (
              <button
                key={tag}
                type="button"
                onClick={() => setMoodTag(moodTag === tag ? '' : tag)}
                className={`px-3 py-1 rounded-full text-xs font-semibold shrink-0 cursor-pointer transition ${
                  moodTag === tag
                    ? 'bg-[#1E6FFF] text-white'
                    : 'bg-[var(--bg-surface-variant)] text-[var(--text-secondary)] hover:text-[var(--text-primary)]'
                }`}
              >
                {tag}
              </button>
            ))}
          </div>

          <div className="flex items-center justify-between gap-2 px-3 py-2 rounded-2xl border border-[var(--border-subtle)] bg-[var(--bg-surface-variant)]/35">
            <span className="text-xs font-bold">Add to post</span>
            <div className="flex items-center gap-1">
              <input
                ref={fileInputRef}
                type="file"
                accept="image/*"
                onChange={handleFileSelected}
                className="hidden"
              />
              <button
                type="button"
                onClick={() => fileInputRef.current?.click()}
                title="Add Photo"
                className="w-10 h-10 rounded-full hover:bg-emerald-500/15 text-emerald-500 flex items-center justify-center cursor-pointer"
              >
                <ImagePlus size={20} />
              </button>
              <button
                type="button"
                onClick={() => setActivePanel(activePanel === 'FEELING' ? '' : 'FEELING')}
                title="Feeling"
                className={`w-10 h-10 rounded-full flex items-center justify-center cursor-pointer ${
                  activePanel === 'FEELING' ? 'bg-amber-500/20 text-amber-500' : 'hover:bg-amber-500/15 text-amber-500'
                }`}
              >
                <Smile size={20} />
              </button>
              <button
                type="button"
                onClick={() => setActivePanel(activePanel === 'LOCATION' ? '' : 'LOCATION')}
                title="Location"
                className={`w-10 h-10 rounded-full flex items-center justify-center cursor-pointer ${
                  activePanel === 'LOCATION' ? 'bg-rose-500/20 text-rose-500' : 'hover:bg-rose-500/15 text-rose-500'
                }`}
              >
                <MapPin size={20} />
              </button>
              <button
                type="button"
                disabled={Boolean(mediaData)}
                onClick={() => setActivePanel(activePanel === 'THEME' ? '' : 'THEME')}
                title="Card Style"
                className={`w-10 h-10 rounded-full flex items-center justify-center cursor-pointer disabled:opacity-35 ${
                  activePanel === 'THEME' ? 'bg-violet-500/20 text-violet-500' : 'hover:bg-violet-500/15 text-violet-500'
                }`}
              >
                <Palette size={20} />
              </button>
            </div>
          </div>
          <div className="text-[10px] text-right text-[var(--text-secondary)]">
            {text.length}/1000
          </div>
        </div>
      </div>
    </div>
  );
};

// ---------- Full-Screen Post Detail & Comments View ----------

export const PostDetailModal: React.FC<{
  postId: string;
  currentUser: UserProfile;
  isAdmin: boolean;
  myReaction?: PostReactionType | null;
  isSaved: boolean;
  hasActiveStory: boolean;
  focusCommentOnOpen?: boolean;
  onBack: () => void;
  onReact: (post: FeedPost, type: PostReactionType, forceSet: boolean) => void;
  onShare: (post: FeedPost) => void;
  onToggleSave: (post: FeedPost) => void;
  onDeletePost: (post: FeedPost) => void;
  onOpenUserProfile: (uid: string) => void;
  onOpenAuthorStory?: (authorUid: string) => void;
}> = ({
  postId,
  currentUser,
  isAdmin,
  myReaction = null,
  isSaved,
  hasActiveStory,
  focusCommentOnOpen = false,
  onBack,
  onReact,
  onShare,
  onToggleSave,
  onDeletePost,
  onOpenUserProfile,
  onOpenAuthorStory
}) => {
  const [post, setPost] = useState<FeedPost | null>(null);
  const [postLoaded, setPostLoaded] = useState(false);
  const [comments, setComments] = useState<PostComment[]>([]);
  const [loadingComments, setLoadingComments] = useState(true);
  const [draftComment, setDraftComment] = useState('');
  const [saving, setSaving] = useState(false);
  const [commentError, setCommentError] = useState<string | null>(null);
  const [showReactors, setShowReactors] = useState(false);
  const inputRef = useRef<HTMLInputElement | null>(null);
  const didInitDraftRef = useRef(false);

  useEffect(() => {
    didInitDraftRef.current = false;
    setPostLoaded(false);
    setLoadingComments(true);
    const u1 = observePostById(postId, (p) => {
      setPost(p);
      setPostLoaded(true);
    });
    const u2 = observePostComments(postId, (list) => {
      setComments(list);
      setLoadingComments(false);
      if (!didInitDraftRef.current) {
        const mine = list.find((c) => c.userId === currentUser.uid);
        if (mine) setDraftComment(mine.text);
        didInitDraftRef.current = true;
      }
    });
    return () => {
      u1();
      u2();
    };
  }, [postId, currentUser.uid]);

  useEffect(() => {
    if (focusCommentOnOpen && postLoaded) {
      window.setTimeout(() => inputRef.current?.focus(), 120);
    }
  }, [focusCommentOnOpen, postLoaded]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !showReactors) onBack();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onBack, showReactors]);

  const myComment = comments.find((c) => c.userId === currentUser.uid);

  const handleSubmitComment = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!post || !draftComment.trim() || saving) return;
    setSaving(true);
    setCommentError(null);
    try {
      await upsertPostComment(post, currentUser, draftComment);
      playSendPop();
    } catch (err) {
      setCommentError(err instanceof Error ? err.message : 'Could not save comment.');
    } finally {
      setSaving(false);
    }
  };

  const handleDeleteComment = async (ownerUid: string) => {
    setCommentError(null);
    try {
      await deletePostComment(postId, ownerUid);
      if (ownerUid === currentUser.uid) setDraftComment('');
    } catch (err) {
      setCommentError(err instanceof Error ? err.message : 'Could not delete comment.');
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-black/55 backdrop-blur-sm flex items-stretch sm:items-center justify-center sm:p-4 animate-liquid-fade">
      <div className="w-full sm:max-w-2xl sm:max-h-[94vh] flex flex-col bg-[var(--bg-app)] sm:rounded-3xl sm:border border-[var(--border-subtle)] shadow-2xl overflow-hidden animate-liquid-pop">
        {/* Header */}
        <div className="px-4 py-3 flex items-center gap-2.5 liquid-glass-strong border-b border-[var(--border-subtle)] shrink-0">
          <button
            type="button"
            onClick={onBack}
            aria-label="Back"
            className="w-10 h-10 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer"
          >
            <ArrowLeft size={19} />
          </button>
          <h2 className="font-bold text-base truncate flex-1">
            {post ? `${post.authorName.split(' ')[0]}'s Post` : 'Post'}
          </h2>
          {post && (
            <button
              type="button"
              onClick={() => onToggleSave(post)}
              aria-label={isSaved ? 'Remove bookmark' : 'Save post'}
              className={`w-10 h-10 rounded-full liquid-glass-icon flex items-center justify-center cursor-pointer ${
                isSaved ? 'text-[#1E6FFF]' : ''
              }`}
            >
              {isSaved ? <BookmarkCheck size={19} /> : <Bookmark size={19} />}
            </button>
          )}
        </div>

        {/* Scrollable Content */}
        <div className="flex-1 overflow-y-auto p-3 sm:p-4 space-y-4">
          {!postLoaded ? (
            <LoadingSpinner label="Loading post..." />
          ) : !post ? (
            <div className="py-16 text-center space-y-2">
              <div className="font-bold text-base">Post unavailable</div>
              <p className="text-xs text-[var(--text-secondary)]">This post may have been deleted.</p>
            </div>
          ) : (
            <>
              <FeedPostCard
                post={post}
                currentUid={currentUser.uid}
                isAdmin={isAdmin}
                myReaction={myReaction}
                isSaved={isSaved}
                hasActiveStory={hasActiveStory}
                showFullMedia
                onOpenAuthorStory={onOpenAuthorStory ? () => onOpenAuthorStory(post.authorUid) : undefined}
                onReact={(type, forceSet) => onReact(post, type, forceSet)}
                onOpenComments={() => inputRef.current?.focus()}
                onOpenPostDetail={() => {}}
                onOpenReactors={() => setShowReactors(true)}
                onShare={() => onShare(post)}
                onToggleSave={() => onToggleSave(post)}
                onOpenAuthorProfile={() => onOpenUserProfile(post.authorUid)}
                onDeletePost={() => {
                  onDeletePost(post);
                  onBack();
                }}
              />

              {/* Comments Section */}
              <div className="space-y-3 pb-4">
                <div className="px-1 flex items-center justify-between">
                  <h3 className="text-sm font-bold">
                    Comments ({comments.length})
                  </h3>
                  <span className="text-[11px] text-[var(--text-secondary)]">
                    {myComment ? 'Submitting updates your comment' : '1 comment per person'}
                  </span>
                </div>

                {commentError && <ErrorAlert message={commentError} onDismiss={() => setCommentError(null)} />}

                {loadingComments ? (
                  <LoadingSpinner label="Loading comments..." />
                ) : comments.length === 0 ? (
                  <div className="py-8 text-center rounded-2xl bg-white/60 dark:bg-[#11192B]/60 border border-[var(--border-subtle)] text-sm text-[var(--text-secondary)]">
                    No comments yet. Be the first to comment!
                  </div>
                ) : (
                  <div className="space-y-2">
                    {comments.map((c) => {
                      const canDel = c.userId === currentUser.uid || post.authorUid === currentUser.uid || isAdmin;
                      return (
                        <div
                          key={c.id}
                          className="p-3 rounded-2xl bg-white/85 dark:bg-[#11192B]/80 border border-slate-900/10 dark:border-white/10 flex items-start gap-2.5"
                        >
                          <div className="cursor-pointer shrink-0" onClick={() => onOpenUserProfile(c.userId)}>
                            <AvatarView avatarData={c.userAvatar} displayName={c.userName} size="sm" />
                          </div>
                          <div className="flex-1 min-w-0">
                            <div className="flex items-center gap-1.5 flex-wrap">
                              <button
                                type="button"
                                onClick={() => onOpenUserProfile(c.userId)}
                                className="text-xs font-bold hover:underline cursor-pointer"
                              >
                                <NameWithBadge name={c.userName} verified={c.userVerified} badgeSize={12} />
                              </button>
                              <span className="text-[10px] text-[var(--text-secondary)]">
                                {formatFeedTimestamp(c.createdAt)}
                                {c.edited ? ' • edited' : ''}
                              </span>
                            </div>
                            <p className="text-sm mt-0.5 whitespace-pre-wrap break-words">{c.text}</p>
                          </div>
                          {canDel && (
                            <button
                              type="button"
                              onClick={() => void handleDeleteComment(c.userId)}
                              aria-label="Delete comment"
                              className="w-8 h-8 rounded-full flex items-center justify-center text-[var(--text-secondary)] hover:text-red-500 hover:bg-red-500/10 cursor-pointer shrink-0"
                            >
                              <Trash2 size={14} />
                            </button>
                          )}
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>
            </>
          )}
        </div>

        {/* Pinned Bottom Comment Input */}
        {post && (
          <form
            onSubmit={handleSubmitComment}
            className="px-3 py-2.5 border-t border-[var(--border-subtle)] bg-[var(--bg-surface)] flex items-center gap-2 shrink-0"
          >
            <AvatarView avatarData={currentUser.avatarData} displayName={currentUser.displayName} size="sm" />
            <input
              ref={inputRef}
              type="text"
              value={draftComment}
              onChange={(e) => setDraftComment(e.target.value.slice(0, 500))}
              placeholder={myComment ? 'Edit your comment...' : 'Write a comment...'}
              className="flex-1 px-4 py-2.5 rounded-full bg-[var(--bg-surface-variant)]/70 text-sm focus:outline-none focus:ring-2 focus:ring-[#1E6FFF]"
            />
            <button
              type="submit"
              disabled={saving || !draftComment.trim()}
              aria-label="Send comment"
              className="w-10 h-10 rounded-full bg-[#1E6FFF] disabled:opacity-45 text-white flex items-center justify-center cursor-pointer shrink-0"
            >
              <Send size={17} />
            </button>
          </form>
        )}
      </div>

      {showReactors && post && (
        <ReactorsModal
          postId={post.id}
          onClose={() => setShowReactors(false)}
          onOpenUserProfile={(uid) => {
            setShowReactors(false);
            onOpenUserProfile(uid);
          }}
        />
      )}
    </div>
  );
};
