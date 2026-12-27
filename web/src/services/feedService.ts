import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocFromCache,
  increment,
  limit,
  onSnapshot,
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  type Unsubscribe
} from 'firebase/firestore';
import { auth, db } from './firebase';
import {
  type FeedPost,
  type PostComment,
  type PostReaction,
  type PostReactionType,
  type SavedMessage,
  type UserProfile,
  getPostReactionMeta,
  tsToMillis
} from '../types/models';

export const FEED_CHAT_ID = 'feed';

export function postBookmarkIdFor(postId: string): string {
  return `${FEED_CHAT_ID}_${postId}`;
}

function requireUid(): string {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error('Please sign in with Google to use the Connectro feed.');
  return uid;
}

function newDocId(prefix: string): string {
  const rand = Math.random().toString(36).slice(2, 10);
  return `${prefix}_${Date.now()}_${rand}`;
}

function docToModel<T>(snap: { id: string; data: () => Record<string, unknown> | undefined }): T {
  return { id: snap.id, ...(snap.data() || {}) } as T;
}

// ---------- Local Post Draft Storage ----------

export interface PostDraft {
  text: string;
  mediaData: string;
  moodTag: string;
  feeling: string;
  location: string;
  cardTheme: string;
  updatedAt: number;
}

const DRAFT_PREFIX = 'connectro_post_draft_';

function draftKey(uid: string): string {
  return `${DRAFT_PREFIX}${uid.replace(/[^a-zA-Z0-9_-]/g, '_')}`;
}

export function loadPostDraft(uid: string): PostDraft | null {
  try {
    const raw = localStorage.getItem(draftKey(uid));
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<PostDraft>;
    const draft: PostDraft = {
      text: typeof parsed.text === 'string' ? parsed.text : '',
      mediaData: typeof parsed.mediaData === 'string' ? parsed.mediaData : '',
      moodTag: typeof parsed.moodTag === 'string' ? parsed.moodTag : '',
      feeling: typeof parsed.feeling === 'string' ? parsed.feeling : '',
      location: typeof parsed.location === 'string' ? parsed.location : '',
      cardTheme: typeof parsed.cardTheme === 'string' ? parsed.cardTheme : '',
      updatedAt: typeof parsed.updatedAt === 'number' ? parsed.updatedAt : Date.now()
    };
    const hasContent = Boolean(
      draft.text.trim() ||
        draft.mediaData ||
        draft.moodTag ||
        draft.feeling ||
        draft.location.trim() ||
        draft.cardTheme
    );
    return hasContent ? draft : null;
  } catch {
    return null;
  }
}

export function hasPostDraft(uid: string): boolean {
  return loadPostDraft(uid) !== null;
}

export function savePostDraft(uid: string, draft: Omit<PostDraft, 'updatedAt'>): void {
  const hasContent = Boolean(
    draft.text.trim() ||
      draft.mediaData ||
      draft.moodTag ||
      draft.feeling ||
      draft.location.trim() ||
      draft.cardTheme
  );
  if (!hasContent) {
    clearPostDraft(uid);
    return;
  }
  try {
    localStorage.setItem(
      draftKey(uid),
      JSON.stringify({ ...draft, updatedAt: Date.now() })
    );
  } catch {
    // Fallback if base64 image exceeds localStorage quota — keep text/metadata
    try {
      localStorage.setItem(
        draftKey(uid),
        JSON.stringify({ ...draft, mediaData: '', updatedAt: Date.now() })
      );
    } catch {}
  }
}

export function clearPostDraft(uid: string): void {
  try {
    localStorage.removeItem(draftKey(uid));
  } catch {}
}

// ---------- Feed Posts Observers & CRUD ----------

export function observePublicPosts(
  onData: (posts: FeedPost[]) => void,
  onError?: (err: Error) => void,
  limitCount = 25
): Unsubscribe {
  const safeLimit = Math.min(120, Math.max(10, limitCount));
  const q = query(
    collection(db, 'posts'),
    where('visibility', '==', 'PUBLIC'),
    limit(safeLimit)
  );
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => docToModel<FeedPost>(d))
        .sort((a, b) => tsToMillis(b.createdAt) - tsToMillis(a.createdAt));
      onData(list);
    },
    (err) => {
      onError?.(err);
    }
  );
}

export function observePostsByAuthor(
  authorUid: string,
  onData: (posts: FeedPost[]) => void,
  onError?: (err: Error) => void,
  limitCount = 50
): Unsubscribe {
  const safeLimit = Math.min(100, Math.max(1, limitCount));
  const q = query(
    collection(db, 'posts'),
    where('visibility', '==', 'PUBLIC'),
    where('authorUid', '==', authorUid),
    limit(safeLimit)
  );
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => docToModel<FeedPost>(d))
        .sort((a, b) => tsToMillis(b.createdAt) - tsToMillis(a.createdAt));
      onData(list);
    },
    (err) => {
      onError?.(err);
    }
  );
}

export function observePostById(
  postId: string,
  onData: (post: FeedPost | null) => void,
  onError?: (err: Error) => void
): Unsubscribe {
  return onSnapshot(
    doc(db, 'posts', postId),
    (snap) => {
      if (!snap.exists()) {
        onData(null);
      } else {
        onData(docToModel<FeedPost>(snap));
      }
    },
    (err) => {
      onError?.(err);
    }
  );
}

export async function createFeedPost(
  author: UserProfile,
  input: {
    text: string;
    mediaData?: string;
    moodTag?: string;
    feeling?: string;
    location?: string;
    cardTheme?: string;
  }
): Promise<string> {
  const uid = requireUid();
  const cleanText = (input.text || '').trim().slice(0, 1000);
  const cleanMedia = (input.mediaData || '').slice(0, 820_000);
  const cleanMood = (input.moodTag || '').trim().slice(0, 24);
  const cleanFeeling = (input.feeling || '').trim().slice(0, 40);
  const cleanLocation = (input.location || '').trim().slice(0, 80);
  const cleanTheme = cleanMedia ? '' : (input.cardTheme || '').trim().slice(0, 24);

  if (!cleanText && !cleanMedia) {
    throw new Error('Write something or attach a photo to post.');
  }

  const postId = newDocId('post');
  const payload: Record<string, unknown> = {
    authorUid: uid,
    authorName: (author.displayName || 'Connectro User').slice(0, 80),
    authorUsername: (author.username || '').slice(0, 30),
    authorVerified: Boolean(author.verified),
    text: cleanText,
    visibility: 'PUBLIC',
    reactionsCount: 0,
    reactionCounts: {},
    commentsCount: 0,
    sharesCount: 0,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };

  if (author.avatarData) {
    payload.authorAvatar = author.avatarData.slice(0, 550_000);
  }
  if (cleanMedia) {
    payload.mediaData = cleanMedia;
  }
  if (cleanMood) {
    payload.moodTag = cleanMood;
  }
  if (cleanFeeling) {
    payload.feeling = cleanFeeling;
  }
  if (cleanLocation) {
    payload.location = cleanLocation;
  }
  if (cleanTheme) {
    payload.cardTheme = cleanTheme;
  }

  await setDoc(doc(db, 'posts', postId), payload);
  return postId;
}

export async function deleteFeedPost(postId: string): Promise<void> {
  requireUid();
  await deleteDoc(doc(db, 'posts', postId));
}

// ---------- Reactions (1 reaction per user, atomic transaction) ----------

function myReactionsStorageKey(uid: string): string {
  return `connectro_my_reactions_${uid}`;
}

export function loadCachedMyReactions(uid: string): Record<string, PostReactionType> {
  if (!uid) return {};
  try {
    const raw = localStorage.getItem(myReactionsStorageKey(uid));
    if (!raw) return {};
    const parsed = JSON.parse(raw) as Record<string, string>;
    const clean: Record<string, PostReactionType> = {};
    for (const [postId, type] of Object.entries(parsed)) {
      const meta = getPostReactionMeta(type);
      if (meta) clean[postId] = meta.type;
    }
    return clean;
  } catch {
    return {};
  }
}

export function saveCachedMyReactions(uid: string, map: Record<string, PostReactionType>): void {
  if (!uid) return;
  try {
    localStorage.setItem(myReactionsStorageKey(uid), JSON.stringify(map));
  } catch {}
}

export async function getMyPostReaction(
  postId: string,
  uid: string
): Promise<PostReactionType | null> {
  if (!postId || !uid) return null;
  const ref = doc(db, 'posts', postId, 'reactions', uid);
  try {
    const cachedSnap = await getDocFromCache(ref);
    if (cachedSnap.exists()) {
      const raw = cachedSnap.data()?.type as string | undefined;
      return getPostReactionMeta(raw)?.type || null;
    }
  } catch {
    // Cache miss — fall back to server read once
  }
  try {
    const snap = await getDoc(ref);
    if (!snap.exists()) return null;
    const raw = snap.data()?.type as string | undefined;
    return getPostReactionMeta(raw)?.type || null;
  } catch {
    return null;
  }
}

export async function toggleOrSetPostReaction(
  post: FeedPost,
  reactor: UserProfile,
  requestedType: PostReactionType,
  forceSetWithoutToggleOff = false
): Promise<PostReactionType | null> {
  const uid = requireUid();
  const postRef = doc(db, 'posts', post.id);
  const reactionRef = doc(db, 'posts', post.id, 'reactions', uid);

  let isNewReaction = false;

  const finalType = await runTransaction(db, async (tx) => {
    const postSnap = await tx.get(postRef);
    if (!postSnap.exists()) {
      throw new Error('This post is no longer available.');
    }
    const postData = postSnap.data() || {};
    const reactionSnap = await tx.get(reactionRef);
    const existingRaw = reactionSnap.exists() ? (reactionSnap.data()?.type as string | undefined) : null;
    const existingType = getPostReactionMeta(existingRaw)?.type || null;

    const currentTotal = Number(postData.reactionsCount || 0);
    const rawMap = (postData.reactionCounts || {}) as Record<string, unknown>;
    const nextCounts: Record<string, number> = {};
    for (const [k, v] of Object.entries(rawMap)) {
      const n = Number(v || 0);
      if (n > 0 && getPostReactionMeta(k)) {
        nextCounts[k] = n;
      }
    }

    let resultType: PostReactionType | null;
    let totalDelta = 0;

    if (existingType === requestedType && forceSetWithoutToggleOff) {
      return existingType;
    } else if (existingType === requestedType) {
      tx.delete(reactionRef);
      const dec = Math.max(0, (nextCounts[requestedType] || 1) - 1);
      if (dec === 0) delete nextCounts[requestedType];
      else nextCounts[requestedType] = dec;
      totalDelta = -1;
      resultType = null;
    } else if (existingType) {
      const updates: Record<string, unknown> = {
        userName: (reactor.displayName || 'Connectro User').slice(0, 80),
        userUsername: (reactor.username || '').slice(0, 30),
        type: requestedType,
        updatedAt: serverTimestamp()
      };
      if (reactor.avatarData) {
        updates.userAvatar = reactor.avatarData.slice(0, 550_000);
      }
      tx.update(reactionRef, updates);
      const decOld = Math.max(0, (nextCounts[existingType] || 1) - 1);
      if (decOld === 0) delete nextCounts[existingType];
      else nextCounts[existingType] = decOld;
      nextCounts[requestedType] = (nextCounts[requestedType] || 0) + 1;
      totalDelta = 0;
      resultType = requestedType;
    } else {
      isNewReaction = true;
      const payload: Record<string, unknown> = {
        postId: post.id,
        userId: uid,
        userName: (reactor.displayName || 'Connectro User').slice(0, 80),
        userUsername: (reactor.username || '').slice(0, 30),
        type: requestedType,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      };
      if (reactor.avatarData) {
        payload.userAvatar = reactor.avatarData.slice(0, 550_000);
      }
      tx.set(reactionRef, payload);
      nextCounts[requestedType] = (nextCounts[requestedType] || 0) + 1;
      totalDelta = 1;
      resultType = requestedType;
    }

    tx.update(postRef, {
      reactionsCount: Math.max(0, currentTotal + totalDelta),
      reactionCounts: nextCounts,
      updatedAt: serverTimestamp()
    });

    return resultType;
  });

  if (isNewReaction && finalType && post.authorUid && post.authorUid !== uid) {
    const meta = getPostReactionMeta(finalType);
    if (meta) {
      void sendPostNotification(
        post.authorUid,
        reactor,
        'POST_REACTION',
        `${reactor.displayName || 'Someone'} reacted ${meta.emoji}`,
        `Reacted ${meta.label} to your post`,
        post.id
      );
    }
  }

  return finalType;
}

export function observePostReactions(
  postId: string,
  onData: (reactions: PostReaction[]) => void
): Unsubscribe {
  const q = query(collection(db, 'posts', postId, 'reactions'), limit(100));
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => docToModel<PostReaction>(d))
        .sort((a, b) => tsToMillis(b.updatedAt) - tsToMillis(a.updatedAt));
      onData(list);
    },
    () => onData([])
  );
}

// ---------- Comments (1 comment per user, atomic transaction) ----------

export function observePostComments(
  postId: string,
  onData: (comments: PostComment[]) => void
): Unsubscribe {
  const q = query(collection(db, 'posts', postId, 'comments'), limit(100));
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => docToModel<PostComment>(d))
        .sort((a, b) => (tsToMillis(a.createdAt) || Number.MAX_SAFE_INTEGER) - (tsToMillis(b.createdAt) || Number.MAX_SAFE_INTEGER));
      onData(list);
    },
    () => onData([])
  );
}

export async function upsertPostComment(
  post: FeedPost,
  author: UserProfile,
  text: string
): Promise<boolean> {
  const uid = requireUid();
  const cleanText = text.trim().slice(0, 500);
  if (!cleanText) throw new Error('Please write a comment.');

  const postRef = doc(db, 'posts', post.id);
  const commentRef = doc(db, 'posts', post.id, 'comments', uid);

  const isNew = await runTransaction(db, async (tx) => {
    const postSnap = await tx.get(postRef);
    if (!postSnap.exists()) {
      throw new Error('This post is no longer available.');
    }
    const commentSnap = await tx.get(commentRef);
    if (commentSnap.exists()) {
      const updates: Record<string, unknown> = {
        text: cleanText,
        userName: (author.displayName || 'Connectro User').slice(0, 80),
        userUsername: (author.username || '').slice(0, 30),
        userVerified: Boolean(author.verified),
        edited: true,
        updatedAt: serverTimestamp()
      };
      if (author.avatarData) {
        updates.userAvatar = author.avatarData.slice(0, 550_000);
      }
      tx.update(commentRef, updates);
      return false;
    } else {
      const payload: Record<string, unknown> = {
        postId: post.id,
        userId: uid,
        userName: (author.displayName || 'Connectro User').slice(0, 80),
        userUsername: (author.username || '').slice(0, 30),
        userVerified: Boolean(author.verified),
        text: cleanText,
        edited: false,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      };
      if (author.avatarData) {
        payload.userAvatar = author.avatarData.slice(0, 550_000);
      }
      tx.set(commentRef, payload);
      const currentCount = Number(postSnap.data()?.commentsCount || 0);
      tx.update(postRef, {
        commentsCount: currentCount + 1,
        updatedAt: serverTimestamp()
      });
      return true;
    }
  });

  if (isNew && post.authorUid && post.authorUid !== uid) {
    void sendPostNotification(
      post.authorUid,
      author,
      'POST_COMMENT',
      `${author.displayName || 'Someone'} commented`,
      cleanText.slice(0, 120),
      post.id
    );
  }

  return isNew;
}

export async function deletePostComment(
  postId: string,
  commentOwnerUid: string
): Promise<void> {
  requireUid();
  const postRef = doc(db, 'posts', postId);
  const commentRef = doc(db, 'posts', postId, 'comments', commentOwnerUid);

  await runTransaction(db, async (tx) => {
    const postSnap = await tx.get(postRef);
    const commentSnap = await tx.get(commentRef);
    if (!commentSnap.exists()) return;
    tx.delete(commentRef);
    if (postSnap.exists()) {
      const currentCount = Number(postSnap.data()?.commentsCount || 0);
      tx.update(postRef, {
        commentsCount: Math.max(0, currentCount - 1),
        updatedAt: serverTimestamp()
      });
    }
  });
}

export async function incrementPostShareCount(postId: string): Promise<void> {
  requireUid();
  await updateDoc(doc(db, 'posts', postId), {
    sharesCount: increment(1),
    updatedAt: serverTimestamp()
  });
}

async function sendPostNotification(
  recipientUid: string,
  actor: UserProfile,
  type: 'POST_REACTION' | 'POST_COMMENT',
  title: string,
  body: string,
  postId: string
): Promise<void> {
  try {
    const uid = auth.currentUser?.uid;
    if (!uid) return;
    const notifId = newDocId('ntf');
    const payload: Record<string, unknown> = {
      userId: recipientUid,
      actorUid: uid,
      actorName: (actor.displayName || 'Connectro User').slice(0, 80),
      type,
      title: title.slice(0, 100),
      body: (body || 'New activity').slice(0, 300),
      targetId: postId.slice(0, 128),
      read: false,
      createdAt: serverTimestamp()
    };
    if (actor.avatarData) {
      payload.actorAvatar = actor.avatarData.slice(0, 550_000);
    }
    await setDoc(doc(db, 'notifications', notifId), payload);
  } catch {}
}

// ---------- Universal Saved Messages & Bookmarked Posts ----------

export function observeSavedMessages(
  uid: string,
  onData: (items: SavedMessage[]) => void
): Unsubscribe {
  const q = query(collection(db, 'users', uid, 'savedMessages'), limit(200));
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => docToModel<SavedMessage>(d))
        .sort((a, b) => tsToMillis(b.savedAt) - tsToMillis(a.savedAt));
      onData(list);
    },
    () => onData([])
  );
}

export async function togglePostBookmark(post: FeedPost): Promise<boolean> {
  const uid = requireUid();
  const bookmarkId = postBookmarkIdFor(post.id);
  const ref = doc(db, 'users', uid, 'savedMessages', bookmarkId);
  const existing = await getDoc(ref);
  if (existing.exists()) {
    await deleteDoc(ref);
    return false;
  }
  const payload: Record<string, unknown> = {
    userId: uid,
    chatId: FEED_CHAT_ID,
    chatTitle: 'Home Feed',
    chatType: 'FEED',
    messageId: post.id,
    senderId: post.authorUid,
    senderName: (post.authorName || 'Connectro User').slice(0, 80),
    type: 'POST',
    text: (post.text || '').slice(0, 4000),
    savedAt: serverTimestamp()
  };
  if (post.mediaData) {
    payload.mediaData = post.mediaData.slice(0, 820_000);
  }
  if (post.createdAt) {
    payload.messageCreatedAt = post.createdAt;
  }
  await setDoc(ref, payload);
  return true;
}

export async function removeSavedMessage(bookmarkId: string): Promise<void> {
  const uid = requireUid();
  await deleteDoc(doc(db, 'users', uid, 'savedMessages', bookmarkId));
}
