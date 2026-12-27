import React, { useMemo, useState } from 'react';
import {
  Edit3,
  ImagePlus,
  MapPin,
  Palette,
  Plus,
  Search,
  Settings,
  Smile,
  Sparkles
} from 'lucide-react';
import { hasPostDraft, postBookmarkIdFor } from '../services/feedService';
import {
  type ComposerInitialTab,
  type FeedPost,
  type PostReactionType,
  type Story,
  type UserProfile
} from '../types/models';
import { AvatarView, LoadingSpinner } from './CommonUi';
import { FeedPostCard, ReactorsModal } from './FeedComponents';
import { StoriesTray } from './StoriesView';

export const FeedPane: React.FC<{
  currentUser: UserProfile;
  isAdmin: boolean;
  posts: FeedPost[];
  loading: boolean;
  stories: Story[];
  myReactions: Record<string, PostReactionType>;
  savedIds: Set<string>;
  draftRevision: number;
  onCreateStory: () => void;
  onOpenStoryGroup: (ownerUid: string) => void;
  onOpenSearch: () => void;
  onOpenSettings: () => void;
  onOpenCreatePost: (tab: ComposerInitialTab) => void;
  onOpenPostDetail: (postId: string, focusComment: boolean) => void;
  onOpenUserProfile: (uid: string) => void;
  onReact: (post: FeedPost, type: PostReactionType, forceSet: boolean) => void;
  onShare: (post: FeedPost) => void;
  onToggleSave: (post: FeedPost) => void;
  onDeletePost: (post: FeedPost) => void;
}> = ({
  currentUser,
  isAdmin,
  posts,
  loading,
  stories,
  myReactions,
  savedIds,
  draftRevision,
  onCreateStory,
  onOpenStoryGroup,
  onOpenSearch,
  onOpenSettings,
  onOpenCreatePost,
  onOpenPostDetail,
  onOpenUserProfile,
  onReact,
  onShare,
  onToggleSave,
  onDeletePost
}) => {
  const [reactorsPostId, setReactorsPostId] = useState<string | null>(null);
  const storyOwnerSet = useMemo(() => new Set(stories.map((s) => s.userId)), [stories]);
  const hasDraft = useMemo(
    () => hasPostDraft(currentUser.uid),
    [currentUser.uid, draftRevision] // eslint-disable-line react-hooks/exhaustive-deps
  );

  return (
    <div className="flex-1 h-full flex flex-col min-w-0">
      {/* Sticky Liquid Glass Header: + Create, Search, Settings */}
      <header className="px-4 py-2.5 shrink-0 z-10">
        <div className="max-w-2xl mx-auto px-3.5 py-2 rounded-3xl liquid-glass-strong flex items-center justify-between gap-3">
          <div className="flex items-center gap-2.5 min-w-0">
            <img
              src="/assets/img_connectro_icon_fg.jpg"
              alt="Connectro"
              className="w-8 h-8 rounded-xl object-cover ring-1 ring-white/25 md:hidden"
            />
            <h1 className="text-xl font-extrabold tracking-tight truncate">Home</h1>
          </div>

          <div className="flex items-center gap-1.5 shrink-0">
            <button
              type="button"
              onClick={() => onOpenCreatePost('NONE')}
              title="Create Post"
              aria-label="Create post"
              className="w-10 h-10 rounded-full liquid-glass-icon text-[#1E6FFF] flex items-center justify-center cursor-pointer"
            >
              <Plus size={20} />
            </button>
            <button
              type="button"
              onClick={onOpenSearch}
              title="Search People"
              aria-label="Search people"
              className="w-10 h-10 rounded-full liquid-glass-icon text-[var(--text-primary)] flex items-center justify-center cursor-pointer"
            >
              <Search size={18} />
            </button>
            <button
              type="button"
              onClick={onOpenSettings}
              title="Settings"
              aria-label="Settings"
              className="w-10 h-10 rounded-full liquid-glass-icon text-[var(--text-primary)] flex items-center justify-center cursor-pointer"
            >
              <Settings size={18} />
            </button>
          </div>
        </div>
      </header>

      {/* Scrollable Feed Column */}
      <div className="flex-1 overflow-y-auto px-3 sm:px-4 pb-24 md:pb-8">
        <div className="max-w-2xl mx-auto space-y-3.5">
          {/* 1. Instagram-style Stories Strip */}
          <div className="rounded-3xl bg-white/95 dark:bg-[#11192B]/90 border border-slate-900/10 dark:border-white/10 shadow-sm overflow-hidden">
            <StoriesTray
              currentUser={currentUser}
              stories={stories}
              onCreateStory={onCreateStory}
              onOpenStoryGroup={onOpenStoryGroup}
            />
          </div>

          {/* 2. Quick Post Composer Card */}
          <div className="rounded-3xl bg-white/95 dark:bg-[#11192B]/90 border border-slate-900/10 dark:border-white/10 shadow-sm p-3.5 space-y-2.5">
            <div className="flex items-center gap-2.5">
              <div
                className="cursor-pointer shrink-0"
                onClick={() => onOpenUserProfile(currentUser.uid)}
              >
                <AvatarView
                  avatarData={currentUser.avatarData}
                  displayName={currentUser.displayName}
                  size="md"
                />
              </div>
              <button
                type="button"
                onClick={() => onOpenCreatePost('NONE')}
                className={`flex-1 text-left px-4 py-2.5 rounded-full bg-[var(--bg-surface-variant)]/75 hover:bg-[var(--bg-surface-variant)] text-sm transition flex items-center gap-2 cursor-pointer ${
                  hasDraft ? 'text-[#1E6FFF] font-semibold' : 'text-[var(--text-secondary)]'
                }`}
              >
                {hasDraft && <Edit3 size={15} className="shrink-0" />}
                <span className="truncate">
                  {hasDraft ? 'Continue your saved draft...' : "What's on your mind?"}
                </span>
              </button>
            </div>

            <div className="border-t border-slate-900/10 dark:border-white/10 pt-2 grid grid-cols-4 gap-1">
              <button
                type="button"
                onClick={() => onOpenCreatePost('PHOTO')}
                className="py-2 rounded-xl hover:bg-emerald-500/10 text-xs font-semibold flex items-center justify-center gap-1.5 cursor-pointer transition"
              >
                <ImagePlus size={16} className="text-emerald-500" />
                <span className="hidden sm:inline">Photo</span>
              </button>
              <button
                type="button"
                onClick={() => onOpenCreatePost('FEELING')}
                className="py-2 rounded-xl hover:bg-amber-500/10 text-xs font-semibold flex items-center justify-center gap-1.5 cursor-pointer transition"
              >
                <Smile size={16} className="text-amber-500" />
                <span className="hidden sm:inline">Feeling</span>
              </button>
              <button
                type="button"
                onClick={() => onOpenCreatePost('LOCATION')}
                className="py-2 rounded-xl hover:bg-rose-500/10 text-xs font-semibold flex items-center justify-center gap-1.5 cursor-pointer transition"
              >
                <MapPin size={16} className="text-rose-500" />
                <span className="hidden sm:inline">Location</span>
              </button>
              <button
                type="button"
                onClick={() => onOpenCreatePost('THEME')}
                className="py-2 rounded-xl hover:bg-violet-500/10 text-xs font-semibold flex items-center justify-center gap-1.5 cursor-pointer transition"
              >
                <Palette size={16} className="text-violet-500" />
                <span className="hidden sm:inline">Style</span>
              </button>
            </div>
          </div>

          {/* 3. Feed Posts Stream */}
          {loading ? (
            <div className="py-12">
              <LoadingSpinner label="Loading feed..." />
            </div>
          ) : posts.length === 0 ? (
            <div className="rounded-3xl bg-white/90 dark:bg-[#11192B]/85 border border-slate-900/10 dark:border-white/10 p-10 text-center space-y-3">
              <div className="w-14 h-14 mx-auto rounded-full bg-[#1E6FFF]/12 text-[#1E6FFF] flex items-center justify-center">
                <Sparkles size={26} />
              </div>
              <h2 className="font-bold text-base">No posts yet</h2>
              <p className="text-xs text-[var(--text-secondary)] max-w-xs mx-auto">
                Be the first to share a photo, thought, or vibe on Connectro!
              </p>
              <button
                type="button"
                onClick={() => onOpenCreatePost('NONE')}
                className="px-5 py-2.5 rounded-full bg-[#1E6FFF] hover:bg-[#1558D6] text-white text-xs font-bold cursor-pointer"
              >
                Create First Post
              </button>
            </div>
          ) : (
            posts.map((post) => (
              <FeedPostCard
                key={post.id}
                post={post}
                currentUid={currentUser.uid}
                isAdmin={isAdmin}
                myReaction={myReactions[post.id] || null}
                isSaved={savedIds.has(postBookmarkIdFor(post.id))}
                hasActiveStory={storyOwnerSet.has(post.authorUid)}
                onOpenAuthorStory={() => onOpenStoryGroup(post.authorUid)}
                onReact={(type, forceSet) => onReact(post, type, forceSet)}
                onOpenComments={() => onOpenPostDetail(post.id, true)}
                onOpenPostDetail={() => onOpenPostDetail(post.id, false)}
                onOpenReactors={() => setReactorsPostId(post.id)}
                onShare={() => onShare(post)}
                onToggleSave={() => onToggleSave(post)}
                onOpenAuthorProfile={() => onOpenUserProfile(post.authorUid)}
                onDeletePost={() => onDeletePost(post)}
              />
            ))
          )}
        </div>
      </div>

      {reactorsPostId && (
        <ReactorsModal
          postId={reactorsPostId}
          onClose={() => setReactorsPostId(null)}
          onOpenUserProfile={(uid) => {
            setReactorsPostId(null);
            onOpenUserProfile(uid);
          }}
        />
      )}
    </div>
  );
};
