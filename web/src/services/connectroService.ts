import {
  collection,
  deleteDoc,
  deleteField,
  doc,
  documentId,
  getDoc,
  getDocs,
  getDocsFromCache,
  increment,
  limit,
  onSnapshot,
  orderBy,
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
  startAfter,
  Timestamp,
  updateDoc,
  where,
  arrayUnion,
  arrayRemove,
  type Unsubscribe
} from 'firebase/firestore';
import { deleteUser, type User as FirebaseUser } from 'firebase/auth';
import { ADMIN_EMAIL, auth, db, hashEmailSha256, hashPhoneNumberSha256 } from './firebase';
import { invalidateIceCache } from './rtcIceServers';
import { loadCachedMessages, saveCachedMessages } from './localCache';
import { normalizeUsername, validateBirthDate, validateUsername } from './usernameUtils';
import {
  type AccountPrivacy,
  type AdminDashboardMetrics,
  type AdminLog,
  type AdminUserRow,
  type AppNotification,
  type AppReleaseInfo,
  type BlockRecord,
  type Chat,
  type ChatMember,
  type FollowRequest,
  type Message,
  type MessageType,
  type RtcRelayConfig,
  type Story,
  type StoryMediaType,
  type StoryReaction,
  type StoryReactionType,
  type StoryView,
  STORY_REACTION_ITEMS,
  type UserProfile,
  type UserReport,
  type VerificationRequest,
  type VoiceCall,
  isActuallyOnline,
  tsToMillis
} from '../types/models';

function newId(prefix: string): string {
  const rand = Math.random().toString(36).slice(2, 10);
  return `${prefix}_${Date.now()}_${rand}`;
}

function newInvertedMessageId(): string {
  const invTs = Math.max(0, 9_999_999_999_999 - Date.now())
    .toString()
    .padStart(13, '0');
  const rand = Math.random().toString(36).slice(2, 10);
  return `${invTs}_${rand}`;
}

function docToModel<T>(snap: { id: string; data: () => Record<string, unknown> | undefined }): T {
  return { id: snap.id, ...(snap.data() || {}) } as T;
}

export async function isEmailRegisteredInRegistry(email: string): Promise<boolean> {
  const normalized = email.trim().toLowerCase();
  if (!normalized) return false;
  try {
    const hash = await hashEmailSha256(normalized);
    const snap = await getDoc(doc(db, 'emailRegistry', hash));
    return snap.exists() && snap.data()?.registered === true;
  } catch {
    return false;
  }
}

export async function ensureUserBootstrap(firebaseUser: FirebaseUser): Promise<void> {
  const uid = firebaseUser.uid;
  const email = firebaseUser.email || '';
  const googleName = (firebaseUser.displayName || '').trim().slice(0, 80) || 'Connectro User';
  const googlePhoto = (firebaseUser.photoURL || '').slice(0, 160_000);

  const userRef = doc(db, 'users', uid);
  const userSnap = await getDoc(userRef);

  if (!userSnap.exists()) {
    const payload: Record<string, unknown> = {
      uid,
      displayName: googleName,
      displayNameLower: googleName.toLowerCase(),
      username: '',
      birthDay: 1,
      birthMonth: 1,
      birthYear: 2000,
      bio: '',
      accountPrivacy: 'PUBLIC',
      verified: false,
      banned: false,
      online: true,
      profileCompleted: false,
      discoverable: false,
      followersCount: 0,
      followingCount: 0,
      lastSeenAt: serverTimestamp(),
      lastHeartbeatAt: serverTimestamp(),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    };
    if (googlePhoto) payload.avatarData = googlePhoto;
    await setDoc(userRef, payload);

    try {
      const summaryRef = doc(db, 'analytics', 'summary');
      const summarySnap = await getDoc(summaryRef);
      if (!summarySnap.exists()) {
        await setDoc(summaryRef, {
          totalUsers: 1,
          totalMessages: 0,
          dailyNewUsers: 1,
          updatedAt: serverTimestamp()
        });
      } else {
        await updateDoc(summaryRef, {
          totalUsers: increment(1),
          dailyNewUsers: increment(1),
          updatedAt: serverTimestamp()
        });
      }
    } catch {}
  }

  const privateRef = doc(db, 'userPrivate', uid);
  try {
    const privateSnap = await getDoc(privateRef);
    if (!privateSnap.exists()) {
      await setDoc(privateRef, {
        userId: uid,
        email,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });
    } else if (email && privateSnap.data()?.email !== email) {
      await updateDoc(privateRef, {
        email,
        updatedAt: serverTimestamp()
      });
    }
  } catch {}

  if (email === ADMIN_EMAIL && firebaseUser.emailVerified) {
    try {
      const adminRef = doc(db, 'admins', uid);
      const adminSnap = await getDoc(adminRef);
      if (!adminSnap.exists()) {
        await setDoc(adminRef, {
          userId: uid,
          email: ADMIN_EMAIL,
          role: 'ADMIN',
          createdAt: serverTimestamp()
        });
      }
    } catch {}
  }

  if (email) {
    hashEmailSha256(email)
      .then(async (hash) => {
        const regRef = doc(db, 'emailRegistry', hash);
        if (!(await getDoc(regRef)).exists()) {
          await setDoc(regRef, {
            ownerUid: uid,
            registered: true,
            createdAt: serverTimestamp()
          });
        }
      })
      .catch(() => {});
  }
}

export async function checkIsAdmin(uid: string): Promise<boolean> {
  try {
    const user = auth.currentUser;
    if (!user || user.uid !== uid || user.email !== ADMIN_EMAIL || !user.emailVerified) {
      return false;
    }
    const adminSnap = await getDoc(doc(db, 'admins', uid));
    return adminSnap.exists() && adminSnap.data()?.role === 'ADMIN';
  } catch {
    return false;
  }
}

const USER_MEMORY_TTL_MS = 30 * 60 * 1000;
const userMemoryCache = new Map<string, { user: UserProfile; fetchedAt: number }>();

export function seedUsersMemoryCache(users: UserProfile[]): void {
  const now = Date.now();
  for (const u of users) {
    if (u?.uid) {
      userMemoryCache.set(u.uid, { user: u, fetchedAt: now });
    }
  }
}

export function observeUser(
  uid: string,
  cb: (user: UserProfile | null) => void,
  onError?: (err: Error) => void
): Unsubscribe {
  return onSnapshot(
    doc(db, 'users', uid),
    (snap) => {
      if (snap.exists()) {
        const model = docToModel<UserProfile>(snap);
        userMemoryCache.set(uid, { user: model, fetchedAt: Date.now() });
        cb(model);
      } else {
        cb(null);
      }
    },
    (err) => {
      onError?.(err);
    }
  );
}

export async function getUser(uid: string, forceRefresh = false): Promise<UserProfile | null> {
  if (!forceRefresh) {
    const cached = userMemoryCache.get(uid);
    if (cached && Date.now() - cached.fetchedAt < USER_MEMORY_TTL_MS) {
      return cached.user;
    }
  }
  const snap = await getDoc(doc(db, 'users', uid));
  if (!snap.exists()) return null;
  const model = docToModel<UserProfile>(snap);
  userMemoryCache.set(uid, { user: model, fetchedAt: Date.now() });
  return model;
}

export async function getUsersByIds(uids: string[], forceRefresh = false): Promise<Record<string, UserProfile>> {
  const map: Record<string, UserProfile> = {};
  const unique = Array.from(new Set(uids.filter(Boolean))).slice(0, 50);
  const now = Date.now();
  const toFetch: string[] = [];

  for (const uid of unique) {
    const cached = userMemoryCache.get(uid);
    if (!forceRefresh && cached && now - cached.fetchedAt < USER_MEMORY_TTL_MS) {
      map[uid] = cached.user;
    } else {
      toFetch.push(uid);
    }
  }

  await Promise.all(
    toFetch.map(async (uid) => {
      try {
        const u = await getUser(uid);
        if (u) map[uid] = u;
      } catch {}
    })
  );
  return map;
}

export async function isUsernameAvailable(username: string, currentUid: string): Promise<boolean> {
  const normalized = normalizeUsername(username);
  if (validateUsername(normalized) !== null) return false;
  const snap = await getDoc(doc(db, 'usernames', normalized));
  return !snap.exists() || snap.data()?.uid === currentUid;
}

export async function saveProfileAndReserveUsername(params: {
  displayName: string;
  newUsername: string;
  oldUsername: string;
  birthDay: number;
  birthMonth: number;
  birthYear: number;
  bio: string;
  avatarData: string;
  privacy: AccountPrivacy;
  isBanned?: boolean;
  phoneNumber?: string;
}): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error('Please sign in first.');

  const cleanName = params.displayName.trim().slice(0, 80);
  const cleanUsername = normalizeUsername(params.newUsername);
  const cleanBio = params.bio.trim().slice(0, 300);
  const cleanPhone = (params.phoneNumber || '').trim().slice(0, 30);
  const phoneHashVal = cleanPhone ? await hashPhoneNumberSha256(cleanPhone) : '';

  if (!cleanName) throw new Error('Display name is required.');
  const uErr = validateUsername(cleanUsername);
  if (uErr) throw new Error(uErr);
  const dobErr = validateBirthDate(params.birthDay, params.birthMonth, params.birthYear);
  if (dobErr) throw new Error(dobErr);

  const userRef = doc(db, 'users', uid);
  const newUsernameRef = doc(db, 'usernames', cleanUsername);
  const oldClean = params.oldUsername.trim().toLowerCase();
  const oldUsernameRef = oldClean && oldClean !== cleanUsername ? doc(db, 'usernames', oldClean) : null;

  await runTransaction(db, async (tx) => {
    const userSnap = await tx.get(userRef);
    const targetSnap = await tx.get(newUsernameRef);
    const oldSnap = oldUsernameRef ? await tx.get(oldUsernameRef) : null;

    const existingUsername = String(userSnap.data()?.username || '').trim().toLowerCase();
    const isFirstUsername = !existingUsername;
    const isUsernameChanging = !isFirstUsername && existingUsername !== cleanUsername;

    if (isUsernameChanging) {
      const changedAt = userSnap.data()?.usernameChangedAt as Timestamp | undefined;
      const createdAt = userSnap.data()?.createdAt as Timestamp | undefined;
      const lastChangedMs = tsToMillis(changedAt) || tsToMillis(createdAt);
      const cooldownMs = 60 * 24 * 60 * 60 * 1000;
      const elapsed = Date.now() - lastChangedMs;
      if (lastChangedMs > 0 && elapsed < cooldownMs) {
        const dayMs = 24 * 60 * 60 * 1000;
        const daysLeft = Math.max(1, Math.ceil((cooldownMs - elapsed) / dayMs));
        throw new Error(`You can change your @username once every 60 days. Try again in ${daysLeft} day(s).`);
      }
    }

    if (targetSnap.exists() && targetSnap.data()?.uid !== uid) {
      throw new Error(`Username @${cleanUsername} is already taken.`);
    }
    if (oldUsernameRef && oldSnap?.exists() && oldSnap.data()?.uid === uid) {
      tx.delete(oldUsernameRef);
    }
    if (!targetSnap.exists()) {
      tx.set(newUsernameRef, {
        uid,
        username: cleanUsername,
        createdAt: serverTimestamp()
      });
    }

    const updates: Record<string, unknown> = {
      displayName: cleanName,
      displayNameLower: cleanName.toLowerCase(),
      username: cleanUsername,
      birthDay: params.birthDay,
      birthMonth: params.birthMonth,
      birthYear: params.birthYear,
      bio: cleanBio,
      accountPrivacy: params.privacy,
      profileCompleted: true,
      discoverable: !params.isBanned,
      phoneNumber: cleanPhone,
      phoneHash: phoneHashVal,
      updatedAt: serverTimestamp()
    };
    if (isFirstUsername || isUsernameChanging) {
      updates.usernameChangedAt = serverTimestamp();
    }
    if (params.avatarData) {
      updates.avatarData = params.avatarData.slice(0, 160_000);
    }
    tx.update(userRef, updates);
  });
}

export async function updateAccountPrivacy(privacy: AccountPrivacy): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error('Please sign in first.');
  await updateDoc(doc(db, 'users', uid), {
    accountPrivacy: privacy,
    updatedAt: serverTimestamp()
  });
}

export async function updateCoverPhoto(coverData: string): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error('Please sign in first.');
  await updateDoc(doc(db, 'users', uid), {
    coverData: coverData.slice(0, 540_000),
    updatedAt: serverTimestamp()
  });
}

let lastPresenceWriteMs = 0;
let lastPresenceOnlineState: boolean | null = null;

export async function updatePresence(
  online: boolean,
  sessionId: string,
  opts?: { knownBanned?: boolean; knownActiveSessionId?: string; force?: boolean }
): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid) return;
  if (opts?.knownBanned) return;
  const now = Date.now();

  if (online && !opts?.force && lastPresenceOnlineState === true && now - lastPresenceWriteMs < 300_000) {
    return;
  }
  if (!online && !opts?.force && lastPresenceOnlineState === false && now - lastPresenceWriteMs < 60_000) {
    return;
  }

  try {
    const userRef = doc(db, 'users', uid);
    if (!online) {
      let activeSession = opts?.knownActiveSessionId ?? '';
      if (!activeSession) {
        const snap = await getDoc(userRef);
        if (!snap.exists() || snap.data()?.banned === true) return;
        activeSession = String(snap.data()?.activeSessionId || '');
      }
      if (activeSession && activeSession !== sessionId) return;
    }

    const updates: Record<string, unknown> = {
      online,
      lastSeenAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    };
    if (online) {
      updates.lastHeartbeatAt = serverTimestamp();
      updates.activeSessionId = sessionId;
    }
    lastPresenceWriteMs = now;
    lastPresenceOnlineState = online;
    await updateDoc(userRef, updates);
  } catch {}
}

export async function touchPresenceIfStale(sessionId: string, knownBanned = false): Promise<void> {
  if (knownBanned || !navigator.onLine) return;
  const now = Date.now();
  if (lastPresenceOnlineState === true && now - lastPresenceWriteMs < 300_000) return;
  await updatePresence(true, sessionId, { knownBanned, force: true });
}

export async function findUserByExactUsername(searchText: string, currentUid: string): Promise<UserProfile | null> {
  const clean = searchText.trim().toLowerCase().replace(/^@/, '');
  if (!clean || !/^[a-z0-9._]{3,30}$/.test(clean)) return null;
  try {
    const unameSnap = await getDoc(doc(db, 'usernames', clean));
    if (!unameSnap.exists()) return null;
    const targetUid = String(unameSnap.data()?.uid || '');
    if (!targetUid || targetUid === currentUid) return null;
    const u = await getUser(targetUid);
    if (!u || u.banned || !u.discoverable) return null;
    return u;
  } catch {
    return null;
  }
}

export async function searchDiscoverableUsers(searchText: string, currentUid: string): Promise<UserProfile[]> {
  const trimmed = searchText.trim().toLowerCase().replace(/^@/, '');
  const q = query(collection(db, 'users'), where('discoverable', '==', true), limit(80));
  const snap = await getDocs(q);
  const all = snap.docs
    .map((d) => docToModel<UserProfile>(d))
    .filter((u) => u.uid !== currentUid && !u.banned)
    .sort((a, b) => a.displayNameLower.localeCompare(b.displayNameLower));
  seedUsersMemoryCache(all);

  if (!trimmed) {
    return all;
  }
  const filtered = all.filter(
    (u) =>
      u.displayNameLower.includes(trimmed) ||
      u.username.includes(trimmed) ||
      u.uid.toLowerCase() === trimmed
  );
  if (filtered.length > 0) return filtered;
  const exact = await findUserByExactUsername(trimmed, currentUid);
  return exact ? [exact] : [];
}

export async function findUsersByPhoneNumbers(phones: string[], currentUid: string): Promise<UserProfile[]> {
  const hashSet = new Set<string>();
  for (const raw of phones) {
    const cleaned = raw.replace(/[^0-9+]/g, '').trim();
    if (cleaned.length < 5) continue;
    const h1 = await hashPhoneNumberSha256(cleaned);
    if (h1) hashSet.add(h1);
    const digits = cleaned.replace(/[^0-9]/g, '');
    if (digits.length >= 10) {
      const last10 = digits.slice(-10);
      for (const variant of [last10, `0${last10}`, `+880${last10}`]) {
        const hv = await hashPhoneNumberSha256(variant);
        if (hv) hashSet.add(hv);
      }
    }
  }
  const hashes = Array.from(hashSet);
  if (hashes.length === 0) return [];

  const matched = new Map<string, UserProfile>();
  for (let i = 0; i < hashes.length; i += 30) {
    const chunk = hashes.slice(i, i + 30);
    const q = query(
      collection(db, 'users'),
      where('discoverable', '==', true),
      where('phoneHash', 'in', chunk)
    );
    const snap = await getDocs(q);
    for (const d of snap.docs) {
      const u = docToModel<UserProfile>(d);
      if (u.uid !== currentUid && !u.banned) {
        matched.set(u.uid, u);
      }
    }
  }
  return Array.from(matched.values()).sort((a, b) => a.displayNameLower.localeCompare(b.displayNameLower));
}

export async function followOrRequestUser(currentUser: UserProfile, targetUser: UserProfile): Promise<'FOLLOWING' | 'REQUESTED'> {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error('Not signed in');
  if (uid === targetUser.uid) throw new Error('Cannot follow yourself.');
  const docId = `${uid}_${targetUser.uid}`;
  const currentRef = doc(db, 'users', uid);
  const targetRef = doc(db, 'users', targetUser.uid);

  const targetSnap = await getDoc(targetRef);
  if (!targetSnap.exists()) throw new Error('User not found.');
  const currentSnap = await getDoc(currentRef);

  const targetIsPrivate = targetSnap.data()?.accountPrivacy === 'PRIVATE';
  const currentIsPrivate = currentSnap.data()?.accountPrivacy === 'PRIVATE';

  if (targetIsPrivate) {
    const reqRef = doc(db, 'followRequests', docId);
    const existingReq = await getDoc(reqRef);
    if (existingReq.exists() && existingReq.data()?.status === 'PENDING') {
      return 'REQUESTED';
    }
    const safeName = String(currentSnap.data()?.displayName || currentUser.displayName || 'Connectro User')
      .trim()
      .slice(0, 80) || 'Connectro User';
    const safeUsername = String(currentSnap.data()?.username || currentUser.username || '')
      .trim()
      .toLowerCase()
      .slice(0, 30);
    const safeAvatar = String(currentSnap.data()?.avatarData || currentUser.avatarData || '').slice(0, 160_000);

    if (existingReq.exists()) {
      const updatePayload: Record<string, unknown> = {
        fromName: safeName,
        fromUsername: safeUsername,
        status: 'PENDING',
        updatedAt: serverTimestamp()
      };
      if (safeAvatar) updatePayload.fromAvatar = safeAvatar;
      await updateDoc(reqRef, updatePayload);
    } else {
      const payload: Record<string, unknown> = {
        fromUid: uid,
        toUid: targetUser.uid,
        fromName: safeName,
        fromUsername: safeUsername,
        status: 'PENDING',
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      };
      if (safeAvatar) payload.fromAvatar = safeAvatar;
      await setDoc(reqRef, payload);
    }
    await sendNotification(
      targetUser.uid,
      currentUser,
      'FOLLOW_REQUEST',
      'Follow Request',
      `${safeName} requested to follow you`,
      uid
    );
    return 'REQUESTED';
  } else {
    const followRef = doc(db, 'follows', docId);
    let becameRequest = false;

    await runTransaction(db, async (tx) => {
      const existing = await tx.get(followRef);
      const liveTarget = await tx.get(targetRef);
      const liveCurrent = await tx.get(currentRef);
      if (liveTarget.data()?.accountPrivacy === 'PRIVATE') {
        becameRequest = true;
        return;
      }
      if (!existing.exists()) {
        const payload: Record<string, unknown> = {
          followerId: uid,
          followingId: targetUser.uid,
          publicFollowingId: targetUser.uid,
          createdAt: serverTimestamp()
        };
        const liveCurrentPublic = liveCurrent.exists()
          ? liveCurrent.data()?.accountPrivacy !== 'PRIVATE'
          : !currentIsPrivate;
        if (liveCurrentPublic) {
          payload.publicFollowerId = uid;
        }
        tx.set(followRef, payload);
        tx.update(targetRef, { followersCount: increment(1), updatedAt: serverTimestamp() });
        tx.update(currentRef, { followingCount: increment(1), updatedAt: serverTimestamp() });
      }
    });
    if (becameRequest) {
      return followOrRequestUser(currentUser, { ...targetUser, accountPrivacy: 'PRIVATE' });
    }
    await sendNotification(
      targetUser.uid,
      currentUser,
      'FOLLOW',
      'New Follower',
      `${currentUser.displayName} started following you`,
      uid
    );
    return 'FOLLOWING';
  }
}

export async function unfollowUser(targetUid: string): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid) return;
  const docId = `${uid}_${targetUid}`;
  const followRef = doc(db, 'follows', docId);
  const currentRef = doc(db, 'users', uid);
  const targetRef = doc(db, 'users', targetUid);

  await runTransaction(db, async (tx) => {
    const snap = await tx.get(followRef);
    const me = await tx.get(currentRef);
    const target = await tx.get(targetRef);
    if (snap.exists()) {
      tx.delete(followRef);
      const curFollowing = Number(me.data()?.followingCount || 0);
      if (curFollowing > 0) {
        tx.update(currentRef, { followingCount: curFollowing - 1, updatedAt: serverTimestamp() });
      }
      const targetFollowers = Number(target.data()?.followersCount || 0);
      if (targetFollowers > 0) {
        tx.update(targetRef, { followersCount: targetFollowers - 1, updatedAt: serverTimestamp() });
      }
    }
  });
  try {
    const reqRef = doc(db, 'followRequests', docId);
    const reqSnap = await getDoc(reqRef);
    if (reqSnap.exists()) {
      await deleteDoc(reqRef);
    }
  } catch {}
}

export async function cancelFollowRequest(targetUid: string): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid) return;
  await deleteDoc(doc(db, 'followRequests', `${uid}_${targetUid}`));
}

export async function respondToFollowRequest(
  request: FollowRequest,
  accept: boolean,
  currentUser: UserProfile
): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid) return;
  const reqRef = doc(db, 'followRequests', `${request.fromUid}_${uid}`);
  const followRef = doc(db, 'follows', `${request.fromUid}_${uid}`);
  const currentRef = doc(db, 'users', uid);
  const fromRef = doc(db, 'users', request.fromUid);

  await runTransaction(db, async (tx) => {
    const reqSnap = await tx.get(reqRef);
    if (!reqSnap.exists() || reqSnap.data()?.status !== 'PENDING') return;
    const currentSnap = await tx.get(currentRef);
    const fromSnap = await tx.get(fromRef);
    const followSnap = await tx.get(followRef);

    tx.update(reqRef, {
      status: accept ? 'ACCEPTED' : 'REJECTED',
      updatedAt: serverTimestamp()
    });
    if (accept && !followSnap.exists()) {
      const followPayload: Record<string, unknown> = {
        followerId: request.fromUid,
        followingId: uid,
        createdAt: serverTimestamp()
      };
      if (currentSnap.data()?.accountPrivacy === 'PUBLIC') {
        followPayload.publicFollowingId = uid;
      }
      if (fromSnap.data()?.accountPrivacy === 'PUBLIC') {
        followPayload.publicFollowerId = request.fromUid;
      }
      tx.set(followRef, followPayload);
      tx.update(currentRef, { followersCount: increment(1), updatedAt: serverTimestamp() });
      tx.update(fromRef, { followingCount: increment(1), updatedAt: serverTimestamp() });
    }
  });

  if (accept) {
    await sendNotification(
      request.fromUid,
      currentUser,
      'FOLLOW_ACCEPTED',
      'Follow Request Accepted',
      `${currentUser.displayName} accepted your follow request`,
      uid
    );
  }
}

export async function getRelationshipStatus(currentUid: string, targetUid: string): Promise<'FOLLOWING' | 'REQUESTED' | 'NONE'> {
  try {
    const follow = await getDoc(doc(db, 'follows', `${currentUid}_${targetUid}`));
    if (follow.exists()) return 'FOLLOWING';
    const req = await getDoc(doc(db, 'followRequests', `${currentUid}_${targetUid}`));
    if (req.exists() && req.data()?.status === 'PENDING') return 'REQUESTED';
    return 'NONE';
  } catch {
    return 'NONE';
  }
}

export async function getFollowers(targetUid: string, currentUid: string, isPublic: boolean): Promise<UserProfile[]> {
  if (targetUid !== currentUid && !isPublic) {
    throw new Error('This account is private. Follower lists are hidden.');
  }
  const field = targetUid === currentUid ? 'followingId' : 'publicFollowingId';
  const snap = await getDocs(query(collection(db, 'follows'), where(field, '==', targetUid), limit(100)));
  const uids = snap.docs.map((d) => String(d.data().followerId));
  return Object.values(await getUsersByIds(uids));
}

export async function getFollowing(targetUid: string, currentUid: string, isPublic: boolean): Promise<UserProfile[]> {
  if (targetUid !== currentUid && !isPublic) {
    throw new Error('This account is private. Following lists are hidden.');
  }
  const field = targetUid === currentUid ? 'followerId' : 'publicFollowerId';
  const snap = await getDocs(query(collection(db, 'follows'), where(field, '==', targetUid), limit(100)));
  const uids = snap.docs.map((d) => String(d.data().followingId));
  return Object.values(await getUsersByIds(uids));
}

export function observeIncomingFollowRequests(uid: string, cb: (reqs: FollowRequest[]) => void): Unsubscribe {
  return onSnapshot(query(collection(db, 'followRequests'), where('toUid', '==', uid)), (snap) => {
    cb(
      snap.docs
        .map((d) => docToModel<FollowRequest>(d))
        .filter((r) => r.status === 'PENDING')
    );
  });
}

export function observeBlockedUsers(uid: string, cb: (blocks: BlockRecord[]) => void): Unsubscribe {
  return onSnapshot(query(collection(db, 'blocks'), where('blockerUid', '==', uid)), (snap) => {
    cb(snap.docs.map((d) => docToModel<BlockRecord>(d)));
  });
}

const blockedPairCache = new Map<string, { blocked: boolean; ts: number }>();

export async function isBlockedBetween(uidA: string, uidB: string): Promise<boolean> {
  const pairKey = uidA <= uidB ? `${uidA}_${uidB}` : `${uidB}_${uidA}`;
  const cached = blockedPairCache.get(pairKey);
  if (cached && Date.now() - cached.ts < 120_000) {
    return cached.blocked;
  }
  try {
    const [b1, b2] = await Promise.all([
      getDoc(doc(db, 'blocks', `${uidA}_${uidB}`)),
      getDoc(doc(db, 'blocks', `${uidB}_${uidA}`))
    ]);
    const blocked = b1.exists() || b2.exists();
    blockedPairCache.set(pairKey, { blocked, ts: Date.now() });
    return blocked;
  } catch {
    return cached?.blocked ?? false;
  }
}

export async function blockUser(target: UserProfile): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid) return;
  const pairKey = uid <= target.uid ? `${uid}_${target.uid}` : `${target.uid}_${uid}`;
  blockedPairCache.set(pairKey, { blocked: true, ts: Date.now() });
  await setDoc(doc(db, 'blocks', `${uid}_${target.uid}`), {
    blockerUid: uid,
    blockedUid: target.uid,
    blockedName: target.displayName || 'User',
    blockedUsername: target.username,
    createdAt: serverTimestamp()
  });
}

export async function unblockUser(blockedUid: string): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid) return;
  const pairKey = uid <= blockedUid ? `${uid}_${blockedUid}` : `${blockedUid}_${uid}`;
  blockedPairCache.delete(pairKey);
  await deleteDoc(doc(db, 'blocks', `${uid}_${blockedUid}`));
}

export function observeNotifications(uid: string, cb: (items: AppNotification[]) => void): Unsubscribe {
  return onSnapshot(
    query(collection(db, 'notifications'), where('userId', '==', uid), limit(35)),
    (snap) => {
      const list = snap.docs
        .map((d) => docToModel<AppNotification>(d))
        .sort((a, b) => tsToMillis(b.createdAt) - tsToMillis(a.createdAt));
      cb(list);
    }
  );
}

export async function markNotificationRead(id: string): Promise<void> {
  await updateDoc(doc(db, 'notifications', id), { read: true });
}

export async function sendNotification(
  targetUserId: string,
  actor: UserProfile,
  type: string,
  title: string,
  body: string,
  targetId = ''
): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid || !targetUserId || targetUserId === uid) return;
  try {
    const id = newId('notif');
    const payload: Record<string, unknown> = {
      userId: targetUserId,
      actorUid: uid,
      actorName: (actor.displayName || 'Connectro User').slice(0, 80),
      type,
      title: title.slice(0, 100),
      body: body.slice(0, 300),
      read: false,
      createdAt: serverTimestamp()
    };
    if (actor.avatarData) payload.actorAvatar = actor.avatarData.slice(0, 160_000);
    if (targetId) payload.targetId = targetId.slice(0, 128);
    await setDoc(doc(db, 'notifications', id), payload);
  } catch {}
}

export function observeChats(uid: string, cb: (chats: Chat[]) => void): Unsubscribe {
  return onSnapshot(
    query(collection(db, 'chats'), where('memberUids', 'array-contains', uid), limit(60)),
    (snap) => {
      const list = snap.docs
        .map((d) => docToModel<Chat>(d))
        .sort((a, b) => {
          const ta = tsToMillis(a.lastMessageAt) || tsToMillis(a.updatedAt) || tsToMillis(a.createdAt);
          const tb = tsToMillis(b.lastMessageAt) || tsToMillis(b.updatedAt) || tsToMillis(b.createdAt);
          return tb - ta;
        });
      cb(list);
    },
    () => cb([])
  );
}

export function observeChat(chatId: string, cb: (chat: Chat | null) => void): Unsubscribe {
  return onSnapshot(
    doc(db, 'chats', chatId),
    (snap) => {
      cb(snap.exists() ? docToModel<Chat>(snap) : null);
    },
    () => cb(null)
  );
}

export function observeChatMembers(uid: string, cb: (members: Record<string, ChatMember>) => void): Unsubscribe {
  return onSnapshot(
    query(collection(db, 'chatMembers'), where('userId', '==', uid), limit(60)),
    (snap) => {
      const map: Record<string, ChatMember> = {};
      snap.docs.forEach((d) => {
        const m = docToModel<ChatMember>(d);
        map[m.chatId] = m;
      });
      cb(map);
    },
    () => cb({})
  );
}

async function requiresMessageRequest(currentUid: string, otherUid: string): Promise<boolean> {
  try {
    const targetSnap = await getDoc(doc(db, 'users', otherUid));
    if (!targetSnap.exists() || targetSnap.data()?.accountPrivacy !== 'PRIVATE') return false;
    const [f1, f2] = await Promise.all([
      getDoc(doc(db, 'follows', `${currentUid}_${otherUid}`)),
      getDoc(doc(db, 'follows', `${otherUid}_${currentUid}`))
    ]);
    return !(f1.exists() || f2.exists());
  } catch {
    return false;
  }
}

export async function getOrCreateDirectChat(otherUid: string): Promise<string> {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error('Please sign in first.');
  if (uid === otherUid) throw new Error('Cannot message yourself.');
  if (await isBlockedBetween(uid, otherUid)) {
    throw new Error('Messaging is unavailable because one user has blocked the other.');
  }
  const sorted = [uid, otherUid].sort();
  const chatId = `dm_${sorted[0].slice(0, 40)}_${sorted[1].slice(0, 40)}`;
  const chatRef = doc(db, 'chats', chatId);
  const snap = await getDoc(chatRef);
  if (!snap.exists()) {
    const isReq = await requiresMessageRequest(uid, otherUid);
    const initialAdmins = isReq ? [otherUid] : sorted;
    await setDoc(chatRef, {
      type: 'DIRECT',
      title: '',
      memberUids: sorted,
      adminUids: initialAdmins,
      createdBy: uid,
      lastMessageText: '',
      lastMessageType: 'NONE',
      lastMessageSenderId: '',
      typingUids: [],
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
    await Promise.all(
      sorted.map((member) =>
        setDoc(doc(db, 'chatMembers', `${chatId}_${member}`), {
          chatId,
          userId: member,
          memberUids: sorted,
          role: initialAdmins.includes(member) ? 'ADMIN' : 'MEMBER',
          unreadCount: 0,
          muted: false,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp()
        })
      )
    );
  }
  return chatId;
}

export async function acceptMessageRequest(chat: Chat): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid) return;
  const admins = Array.from(new Set(chat.memberUids)).sort();
  await updateDoc(doc(db, 'chats', chat.id), {
    adminUids: admins,
    updatedAt: serverTimestamp()
  });
  await updateDoc(doc(db, 'chatMembers', `${chat.id}_${uid}`), {
    role: 'ADMIN',
    updatedAt: serverTimestamp()
  }).catch(() => {});
}

export async function declineMessageRequest(chatId: string): Promise<void> {
  await deleteDoc(doc(db, 'chats', chatId));
}

export async function createGroupChat(title: string, selectedMemberUids: string[]): Promise<string> {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error('Please sign in first.');
  const cleanTitle = title.trim().slice(0, 100);
  if (!cleanTitle) throw new Error('Group name is required.');
  const members = Array.from(new Set([...selectedMemberUids, uid])).slice(0, 50);
  if (members.length < 2) throw new Error('Select at least one other member.');

  const chatId = newId('grp');
  await setDoc(doc(db, 'chats', chatId), {
    type: 'GROUP',
    title: cleanTitle,
    memberUids: members,
    adminUids: [uid],
    createdBy: uid,
    lastMessageText: 'Group created',
    lastMessageType: 'TEXT',
    lastMessageSenderId: uid,
    lastMessageAt: serverTimestamp(),
    typingUids: [],
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  await Promise.all(
    members.map((member) =>
      setDoc(doc(db, 'chatMembers', `${chatId}_${member}`), {
        chatId,
        userId: member,
        memberUids: members,
        role: member === uid ? 'ADMIN' : 'MEMBER',
        unreadCount: 0,
        muted: false,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      })
    )
  );
  return chatId;
}

export function observeLatestMessages(
  chatId: string,
  uid: string,
  cb: (msgs: Message[]) => void,
  pageSize = 35
): Unsubscribe {
  const q = query(
    collection(db, 'chats', chatId, 'messages'),
    where('memberUids', 'array-contains', uid),
    limit(pageSize)
  );
  return onSnapshot(q, { includeMetadataChanges: true }, (snap) => {
    const msgs = snap.docs.map((d) => ({
      ...docToModel<Message>(d),
      isPendingSync: d.metadata.hasPendingWrites
    }));
    cb(msgs);
  });
}

export async function prefetchChatMessages(chatId: string, uid: string, pageSize = 30): Promise<void> {
  try {
    const q = query(
      collection(db, 'chats', chatId, 'messages'),
      where('memberUids', 'array-contains', uid),
      limit(pageSize)
    );
    let snap = await getDocsFromCache(q).catch(() => null);
    if (!snap || snap.empty) {
      snap = await getDocs(q);
    }
    if (snap && !snap.empty) {
      const msgs = snap.docs.map((d) => docToModel<Message>(d));
      saveCachedMessages(uid, chatId, msgs);
    } else if (loadCachedMessages(uid, chatId).length === 0) {
      // Nothing cached yet — leave empty without overwriting
    }
  } catch {}
}

export async function loadOlderMessages(chatId: string, uid: string, lastMsgId: string, pageSize = 30): Promise<Message[]> {
  const q = query(
    collection(db, 'chats', chatId, 'messages'),
    where('memberUids', 'array-contains', uid),
    orderBy(documentId()),
    startAfter(lastMsgId),
    limit(pageSize)
  );
  const snap = await getDocs(q);
  return snap.docs.map((d) => docToModel<Message>(d));
}

export async function sendMessage(params: {
  chat: Chat;
  sender: UserProfile;
  type: MessageType;
  text: string;
  mediaData?: string;
  mediaMimeType?: string;
  fileName?: string;
  mediaSizeBytes?: number;
  audioDurationMs?: number;
  waveform?: number[];
  replyTo?: Message | null;
}): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error('Not signed in');
  const cleanText = params.text.trim().slice(0, 4000);
  if (params.type === 'TEXT' && !cleanText) throw new Error('Message cannot be empty.');

  if (params.chat.type === 'DIRECT') {
    const otherUid = params.chat.memberUids.find((m) => m !== uid);
    if (otherUid && (await isBlockedBetween(uid, otherUid))) {
      throw new Error('Message not sent because one user has blocked the other.');
    }
  }

  const msgId = newInvertedMessageId();
  const payload: Record<string, unknown> = {
    chatId: params.chat.id,
    senderId: uid,
    senderName: (params.sender.displayName || 'Connectro User').slice(0, 80),
    memberUids: params.chat.memberUids,
    type: params.type,
    text: cleanText,
    deliveredTo: [uid],
    seenBy: [uid],
    deleted: false,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (params.mediaData) payload.mediaData = params.mediaData;
  if (params.mediaMimeType) payload.mediaMimeType = params.mediaMimeType.slice(0, 120);
  if (params.fileName) payload.fileName = params.fileName.slice(0, 200);
  if (params.mediaSizeBytes && params.mediaSizeBytes > 0) payload.mediaSizeBytes = params.mediaSizeBytes;
  if (params.audioDurationMs && params.audioDurationMs > 0) payload.audioDurationMs = params.audioDurationMs;
  if (params.waveform && params.waveform.length > 0) payload.waveform = params.waveform.slice(0, 60);
  if (params.replyTo) {
    payload.replyToMessageId = params.replyTo.id;
    const prev =
      params.replyTo.type === 'TEXT'
        ? params.replyTo.text.slice(0, 120)
        : params.replyTo.type === 'VOICE'
        ? 'Voice message'
        : params.replyTo.type === 'IMAGE'
        ? 'Photo'
        : params.replyTo.type === 'CALL'
        ? params.replyTo.text || (params.replyTo.isVideo ? 'Video call' : 'Voice call')
        : params.replyTo.fileName || 'File';
    payload.replyToPreview = `${params.replyTo.senderName}: ${prev}`.slice(0, 280);
  }

  const previewSummary =
    params.type === 'TEXT'
      ? cleanText.slice(0, 120)
      : params.type === 'VOICE'
      ? `Voice message (${Math.floor((params.audioDurationMs || 0) / 1000)}s)`
      : params.type === 'IMAGE'
      ? 'Sent a photo'
      : params.type === 'CALL'
      ? cleanText.slice(0, 120) || 'Call'
      : `File: ${params.fileName || 'attachment'}`.slice(0, 120);

  // Fire writes without hanging if offline — persistentLocalCache syncs automatically!
  const msgPromise = setDoc(doc(db, 'chats', params.chat.id, 'messages', msgId), payload);
  const chatPromise = updateDoc(doc(db, 'chats', params.chat.id), {
    lastMessageText: previewSummary,
    lastMessageType: params.type,
    lastMessageSenderId: uid,
    lastMessageAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  const memberPromises = params.chat.memberUids
    .filter((m) => m !== uid)
    .map((m) =>
      updateDoc(doc(db, 'chatMembers', `${params.chat.id}_${m}`), {
        unreadCount: increment(1),
        updatedAt: serverTimestamp()
      }).catch(() => {})
    );

  if (navigator.onLine) {
    await Promise.race([
      Promise.all([msgPromise, chatPromise, ...memberPromises]),
      new Promise((res) => setTimeout(res, 1800))
    ]);
  }
}

const lastMemberReadWriteMs = new Map<string, number>();
const markedSeenMessageIds = new Set<string>();

export async function markChatSeen(
  chatId: string,
  messages: Message[],
  currentUnreadCount?: number
): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid) return;
  try {
    const unseen = messages
      .filter(
        (m) =>
          !m.isPendingSync &&
          m.senderId !== uid &&
          !(m.seenBy || []).includes(uid) &&
          !markedSeenMessageIds.has(`${chatId}_${m.id}`)
      )
      .slice(0, 15);

    const now = Date.now();
    const lastMemberWrite = lastMemberReadWriteMs.get(chatId) || 0;
    const hasUnread = typeof currentUnreadCount === 'number' ? currentUnreadCount > 0 : unseen.length > 0;
    const shouldResetMember = hasUnread || unseen.length > 0 || now - lastMemberWrite > 300_000;

    if (shouldResetMember) {
      lastMemberReadWriteMs.set(chatId, now);
      updateDoc(doc(db, 'chatMembers', `${chatId}_${uid}`), {
        unreadCount: 0,
        lastReadAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      }).catch(() => {});
    }

    unseen.forEach((m) => {
      markedSeenMessageIds.add(`${chatId}_${m.id}`);
      updateDoc(doc(db, 'chats', chatId, 'messages', m.id), {
        deliveredTo: arrayUnion(uid),
        seenBy: arrayUnion(uid),
        updatedAt: serverTimestamp()
      }).catch(() => {
        markedSeenMessageIds.delete(`${chatId}_${m.id}`);
      });
    });
  } catch {}
}

export async function setTyping(chatId: string, isTyping: boolean): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid) return;
  try {
    await updateDoc(doc(db, 'chats', chatId), {
      typingUids: isTyping ? arrayUnion(uid) : arrayRemove(uid),
      updatedAt: serverTimestamp()
    });
  } catch {}
}

export async function deleteMessage(chatId: string, messageId: string): Promise<void> {
  await updateDoc(doc(db, 'chats', chatId, 'messages', messageId), {
    deleted: true,
    text: 'Message deleted',
    mediaData: '',
    updatedAt: serverTimestamp()
  });
}

export async function toggleMessageReaction(
  chatId: string,
  messageId: string,
  currentReactions: Record<string, string> | undefined,
  emoji: string
): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid || !emoji) return;
  const existing = currentReactions?.[uid];
  await updateDoc(doc(db, 'chats', chatId, 'messages', messageId), {
    [`reactions.${uid}`]: existing === emoji ? deleteField() : emoji,
    updatedAt: serverTimestamp()
  });
}

export async function setChatPinned(chatId: string, memberUids: string[], pinned: boolean): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid || !chatId) return;
  const ref = doc(db, 'chatMembers', `${chatId}_${uid}`);
  const payload: Record<string, unknown> = {
    pinned,
    pinnedAt: pinned ? serverTimestamp() : null,
    updatedAt: serverTimestamp()
  };
  try {
    await updateDoc(ref, payload);
  } catch {
    const allMembers = memberUids.length >= 2 ? memberUids : [uid];
    await setDoc(ref, {
      chatId,
      userId: uid,
      memberUids: allMembers,
      role: 'MEMBER',
      unreadCount: 0,
      muted: false,
      pinned,
      pinnedAt: pinned ? serverTimestamp() : null,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  }
}

export async function setChatMuted(chatId: string, memberUids: string[], muted: boolean): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid || !chatId) return;
  const ref = doc(db, 'chatMembers', `${chatId}_${uid}`);
  try {
    await updateDoc(ref, {
      muted,
      updatedAt: serverTimestamp()
    });
  } catch {
    const allMembers = memberUids.length >= 2 ? memberUids : [uid];
    await setDoc(ref, {
      chatId,
      userId: uid,
      memberUids: allMembers,
      role: 'MEMBER',
      unreadCount: 0,
      muted,
      pinned: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  }
}

export async function updateChatTheme(chatId: string, themeId: string): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid || !chatId) return;
  const safeTheme = (themeId || 'classic').trim().toLowerCase().slice(0, 32);
  await updateDoc(doc(db, 'chats', chatId), {
    themeId: safeTheme,
    updatedAt: serverTimestamp()
  });
}

export async function updateChatQuickEmoji(chatId: string, emoji: string): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid || !chatId) return;
  const safeEmoji = emoji.trim().slice(0, 16) || '👍';
  await updateDoc(doc(db, 'chats', chatId), {
    quickEmoji: safeEmoji,
    updatedAt: serverTimestamp()
  });
}

export async function updateChatNickname(chatId: string, targetUid: string, nickname: string): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid || !chatId || !targetUid) return;
  const clean = nickname.trim().slice(0, 40);
  await updateDoc(doc(db, 'chats', chatId), {
    [`nicknames.${targetUid}`]: clean ? clean : deleteField(),
    updatedAt: serverTimestamp()
  });
}

export async function sendStoryReply(
  story: Story,
  sender: UserProfile,
  replyText: string
): Promise<string> {
  const clean = replyText.trim().slice(0, 4000);
  if (!clean) throw new Error('Reply cannot be empty.');
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error('Please sign in first.');
  if (story.userId === uid) throw new Error('You cannot reply to your own story.');

  const chatId = await getOrCreateDirectChat(story.userId);
  const chatRef = doc(db, 'chats', chatId);
  const chatSnap = await getDoc(chatRef).catch(() => null);
  const sorted = [uid, story.userId].sort();
  const chat: Chat = chatSnap?.exists()
    ? docToModel<Chat>(chatSnap)
    : {
        id: chatId,
        type: 'DIRECT',
        title: '',
        memberUids: sorted,
        adminUids: sorted,
        createdBy: uid,
        lastMessageText: '',
        lastMessageType: 'NONE',
        lastMessageSenderId: '',
        typingUids: []
      };

  const previewLabel = story.caption?.trim()
    ? `Replied to story: "${story.caption.trim().slice(0, 90)}"`
    : `Replied to ${story.authorName || 'story'}`;

  const msgId = newInvertedMessageId();
  await setDoc(doc(db, 'chats', chatId, 'messages', msgId), {
    chatId,
    senderId: uid,
    senderName: (sender.displayName || 'Connectro User').slice(0, 80),
    memberUids: chat.memberUids,
    type: 'TEXT',
    text: clean,
    replyToMessageId: story.id.slice(0, 128),
    replyToPreview: previewLabel.slice(0, 280),
    deliveredTo: [uid],
    seenBy: [uid],
    deleted: false,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  await updateDoc(chatRef, {
    lastMessageText: clean.slice(0, 120),
    lastMessageType: 'TEXT',
    lastMessageSenderId: uid,
    lastMessageAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  }).catch(() => {});

  await Promise.all(
    chat.memberUids
      .filter((m) => m !== uid)
      .map((m) =>
        updateDoc(doc(db, 'chatMembers', `${chatId}_${m}`), {
          unreadCount: increment(1),
          updatedAt: serverTimestamp()
        }).catch(() => {})
      )
  );

  return chatId;
}

export async function reportUser(params: {
  reportedUid: string;
  reportedUsername: string;
  reason: string;
  details: string;
  chatId?: string;
  messageId?: string;
}): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error('Not signed in');
  const id = newId('rep');
  const payload: Record<string, unknown> = {
    reporterUid: uid,
    reportedUid: params.reportedUid,
    reportedUsername: params.reportedUsername.slice(0, 30),
    reason: params.reason.trim().slice(0, 100),
    details: params.details.trim().slice(0, 500),
    status: 'OPEN',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (params.chatId) payload.chatId = params.chatId;
  if (params.messageId) payload.messageId = params.messageId;
  await setDoc(doc(db, 'userReports', id), payload);
}

export function observePublicStories(cb: (stories: Story[]) => void): Unsubscribe {
  return onSnapshot(
    query(collection(db, 'stories'), where('visibility', '==', 'PUBLIC'), limit(40)),
    (snap) => {
      const now = Date.now();
      const list = snap.docs
        .map((d) => docToModel<Story>(d))
        .filter((s) => tsToMillis(s.expiresAt) > now)
        .sort((a, b) => tsToMillis(b.createdAt) - tsToMillis(a.createdAt));
      cb(list);
    },
    () => cb([])
  );
}

export function observeOwnStories(uid: string, cb: (stories: Story[]) => void): Unsubscribe {
  return onSnapshot(
    query(collection(db, 'stories'), where('userId', '==', uid), limit(40)),
    (snap) => {
      const now = Date.now();
      const list = snap.docs
        .map((d) => docToModel<Story>(d))
        .filter((s) => tsToMillis(s.expiresAt) > now)
        .sort((a, b) => tsToMillis(b.createdAt) - tsToMillis(a.createdAt));
      cb(list);
    },
    () => cb([])
  );
}

export async function loadFollowedPrivateStories(uid: string): Promise<Story[]> {
  const now = Date.now();
  const snap = await getDocs(query(collection(db, 'storyFeed', uid, 'items'), limit(40)));
  const stories: Story[] = [];
  for (const d of snap.docs) {
    const item = d.data();
    const exp = tsToMillis(item.expiresAt as Timestamp);
    if (!exp || exp <= now) {
      deleteDoc(d.ref).catch(() => {});
      continue;
    }
    try {
      const sSnap = await getDoc(doc(db, 'stories', String(item.storyId)));
      if (sSnap.exists()) {
        const story = docToModel<Story>(sSnap);
        if (tsToMillis(story.expiresAt) > now) stories.push(story);
      }
    } catch {}
  }
  return stories.sort((a, b) => tsToMillis(b.createdAt) - tsToMillis(a.createdAt));
}

export async function createStory(params: {
  author: UserProfile;
  mediaType: StoryMediaType;
  mediaData: string;
  caption: string;
}): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error('Not signed in');
  if (!params.mediaData) throw new Error('Please select story media.');

  const storyId = newId('st');
  const visibility = params.author.accountPrivacy === 'PRIVATE' ? 'FOLLOWERS' : 'PUBLIC';
  const expiresAt = Timestamp.fromMillis(Date.now() + 24 * 60 * 60 * 1000);

  const payload: Record<string, unknown> = {
    userId: uid,
    authorName: (params.author.displayName || 'Connectro User').slice(0, 80),
    authorUsername: params.author.username.slice(0, 30),
    authorVerified: params.author.verified,
    mediaType: params.mediaType,
    mediaData: params.mediaData.slice(0, 820_000),
    caption: params.caption.trim().slice(0, 300),
    visibility,
    createdAt: serverTimestamp(),
    expiresAt
  };
  if (params.author.avatarData) payload.authorAvatar = params.author.avatarData.slice(0, 160_000);

  await setDoc(doc(db, 'stories', storyId), payload);

  if (visibility === 'FOLLOWERS') {
    const fSnap = await getDocs(query(collection(db, 'follows'), where('followingId', '==', uid), limit(100)));
    const followers = Array.from(new Set(fSnap.docs.map((d) => String(d.data().followerId))));
    await Promise.all(
      followers.map((fid) =>
        setDoc(doc(db, 'storyFeed', fid, 'items', storyId), {
          storyId,
          authorId: uid,
          createdAt: serverTimestamp(),
          expiresAt
        }).catch(() => {})
      )
    );
  }
}

const viewedStoryIds = new Set<string>();

export async function recordStoryView(story: Story, viewer: UserProfile): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid || story.userId === uid) return;
  const viewKey = `${story.id}_${uid}`;
  if (viewedStoryIds.has(viewKey)) return;
  viewedStoryIds.add(viewKey);
  try {
    const payload: Record<string, unknown> = {
      storyId: story.id,
      storyOwnerId: story.userId,
      viewerId: uid,
      viewerName: (viewer.displayName || 'Connectro User').slice(0, 80),
      viewerUsername: viewer.username.slice(0, 30),
      viewedAt: serverTimestamp()
    };
    if (viewer.avatarData) payload.viewerAvatar = viewer.avatarData.slice(0, 160_000);
    await setDoc(doc(db, 'storyViews', viewKey), payload);
  } catch {
    viewedStoryIds.delete(viewKey);
  }
}

export async function getStoryViewers(storyId: string): Promise<StoryView[]> {
  const uid = auth.currentUser?.uid;
  if (!uid) return [];
  const snap = await getDocs(query(collection(db, 'storyViews'), where('storyOwnerId', '==', uid), limit(200)));
  return snap.docs
    .map((d) => docToModel<StoryView>(d))
    .filter((v) => v.storyId === storyId)
    .sort((a, b) => tsToMillis(b.viewedAt) - tsToMillis(a.viewedAt));
}

export async function getMyStoryReaction(storyId: string): Promise<StoryReactionType | null> {
  const uid = auth.currentUser?.uid;
  if (!uid || !storyId) return null;
  try {
    const snap = await getDoc(doc(db, 'storyReactions', `${storyId}_${uid}`));
    if (!snap.exists()) return null;
    const raw = String(snap.data()?.reactionType || '');
    const found = STORY_REACTION_ITEMS.find((r) => r.type === raw);
    return found ? found.type : null;
  } catch {
    return null;
  }
}

export async function reactToStory(
  story: Story,
  reactor: UserProfile,
  reactionType: StoryReactionType
): Promise<StoryReactionType> {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error('Not signed in');
  if (!story.id || !story.userId) throw new Error('Invalid story.');
  const docId = `${story.id}_${uid}`;
  const ref = doc(db, 'storyReactions', docId);
  const existing = await getDoc(ref);
  let shouldNotify = false;

  if (existing.exists()) {
    const currentType = String(existing.data()?.reactionType || '');
    if (currentType === reactionType) {
      return reactionType;
    }
    const updates: Record<string, unknown> = {
      reactorName: (reactor.displayName || 'Connectro User').slice(0, 80),
      reactorUsername: (reactor.username || '').slice(0, 30),
      reactionType,
      updatedAt: serverTimestamp()
    };
    if (reactor.avatarData) updates.reactorAvatar = reactor.avatarData.slice(0, 160_000);
    await updateDoc(ref, updates);
    shouldNotify = true;
  } else {
    const payload: Record<string, unknown> = {
      storyId: story.id,
      storyOwnerId: story.userId,
      reactorUid: uid,
      reactorName: (reactor.displayName || 'Connectro User').slice(0, 80),
      reactorUsername: (reactor.username || '').slice(0, 30),
      reactionType,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    };
    if (reactor.avatarData) payload.reactorAvatar = reactor.avatarData.slice(0, 160_000);
    await setDoc(ref, payload);
    shouldNotify = true;
  }

  if (shouldNotify && story.userId !== uid) {
    const item = STORY_REACTION_ITEMS.find((r) => r.type === reactionType);
    await sendNotification(
      story.userId,
      reactor,
      'STORY_REACTION',
      `${reactor.displayName || 'Someone'} reacted ${item?.emoji || '❤️'}`,
      `Reacted ${item?.label || ''} to your story`,
      uid
    );
  }
  return reactionType;
}

export async function getStoryReactions(storyId: string): Promise<StoryReaction[]> {
  const uid = auth.currentUser?.uid;
  if (!uid) return [];
  const snap = await getDocs(query(collection(db, 'storyReactions'), where('storyOwnerId', '==', uid), limit(200)));
  return snap.docs
    .map((d) => docToModel<StoryReaction>(d))
    .filter((r) => r.storyId === storyId)
    .sort((a, b) => tsToMillis(b.updatedAt) - tsToMillis(a.updatedAt));
}

export async function deleteStory(storyId: string): Promise<void> {
  await deleteDoc(doc(db, 'stories', storyId));
}

export function observeMyVerificationRequest(uid: string, cb: (req: VerificationRequest | null) => void): Unsubscribe {
  return onSnapshot(query(collection(db, 'verificationRequests'), where('userId', '==', uid)), (snap) => {
    const list = snap.docs
      .map((d) => docToModel<VerificationRequest>(d))
      .sort((a, b) => tsToMillis(b.updatedAt) - tsToMillis(a.updatedAt));
    cb(list[0] || null);
  });
}

export async function submitVerificationRequest(params: {
  user: UserProfile;
  category: string;
  reason: string;
  referenceLink: string;
}): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error('Not signed in');
  const cleanReason = params.reason.trim().slice(0, 500);
  if (cleanReason.length < 5) throw new Error('Please enter a reason of at least 5 characters.');
  const payload: Record<string, unknown> = {
    userId: uid,
    displayName: (params.user.displayName || 'Connectro User').slice(0, 80),
    username: params.user.username.slice(0, 30),
    category: (params.category || 'Creator').trim().slice(0, 60),
    reason: cleanReason,
    status: 'PENDING',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (params.user.avatarData) payload.avatarData = params.user.avatarData.slice(0, 160_000);
  if (params.referenceLink.trim()) payload.referenceLink = params.referenceLink.trim().slice(0, 300);
  await setDoc(doc(db, 'verificationRequests', newId('ver')), payload);
}

export function observeLatestRelease(cb: (rel: AppReleaseInfo | null) => void): Unsubscribe {
  return onSnapshot(
    doc(db, 'appConfig', 'latestRelease'),
    (snap) => cb(snap.exists() ? docToModel<AppReleaseInfo>(snap) : null),
    () => cb(null)
  );
}

export async function loadAdminDashboard(): Promise<AdminDashboardMetrics> {
  const usersSnap = await getDocs(query(collection(db, 'users'), limit(500)));
  const users = usersSnap.docs.map((d) => docToModel<UserProfile>(d));
  const nowMs = Date.now();
  const startOfDay = new Date();
  startOfDay.setHours(0, 0, 0, 0);
  const startOfDayMs = startOfDay.getTime();
  const thirtyDaysAgoMs = nowMs - 30 * 24 * 60 * 60 * 1000;

  const summarySnap = await getDoc(doc(db, 'analytics', 'summary'));
  const pendingVerifSnap = await getDocs(query(collection(db, 'verificationRequests'), where('status', '==', 'PENDING')));
  const openRepSnap = await getDocs(query(collection(db, 'userReports'), where('status', '==', 'OPEN')));

  return {
    totalRegisteredUsers: users.length,
    currentlyOnlineUsers: users.filter((u) => isActuallyOnline(u, nowMs)).length,
    monthlyActiveUsers: users.filter((u) => {
      const seen = tsToMillis(u.lastHeartbeatAt) || tsToMillis(u.lastSeenAt) || tsToMillis(u.updatedAt);
      return seen >= thirtyDaysAgoMs;
    }).length,
    dailyNewRegistrations: users.filter((u) => tsToMillis(u.createdAt) >= startOfDayMs).length,
    totalMessages: Number(summarySnap.data()?.totalMessages || 0),
    pendingVerifications: pendingVerifSnap.size,
    bannedAccounts: users.filter((u) => u.banned).length,
    openReports: openRepSnap.size
  };
}

export async function loadAdminUsers(search = ''): Promise<AdminUserRow[]> {
  const [usersSnap, privSnap] = await Promise.all([
    getDocs(query(collection(db, 'users'), limit(300))),
    getDocs(query(collection(db, 'userPrivate'), limit(300)))
  ]);
  const emails: Record<string, string> = {};
  privSnap.docs.forEach((d) => {
    emails[String(d.data().userId)] = String(d.data().email || '');
  });
  const rows: AdminUserRow[] = usersSnap.docs.map((d) => {
    const profile = docToModel<UserProfile>(d);
    return { profile, email: emails[profile.uid] || '' };
  });
  const q = search.trim().toLowerCase().replace(/^@/, '');
  if (!q) {
    return rows.sort((a, b) => tsToMillis(b.profile.createdAt) - tsToMillis(a.profile.createdAt));
  }
  return rows.filter(
    (r) =>
      r.profile.displayNameLower.includes(q) ||
      r.profile.username.includes(q) ||
      r.email.toLowerCase().includes(q) ||
      r.profile.uid.toLowerCase().includes(q)
  );
}

async function logAdminAction(action: string, targetUid: string, details: string): Promise<void> {
  const adminUid = auth.currentUser?.uid;
  if (!adminUid) return;
  try {
    await setDoc(doc(db, 'adminLogs', newId('log')), {
      adminUid,
      adminEmail: auth.currentUser?.email || ADMIN_EMAIL,
      action: action.slice(0, 100),
      targetUid: targetUid.slice(0, 128),
      details: details.slice(0, 500),
      createdAt: serverTimestamp()
    });
  } catch {}
}

export async function setUserVerified(targetUid: string, verified: boolean): Promise<void> {
  await updateDoc(doc(db, 'users', targetUid), {
    verified,
    updatedAt: serverTimestamp()
  });
  await logAdminAction(
    verified ? 'VERIFY_USER' : 'UNVERIFY_USER',
    targetUid,
    verified ? 'Granted blue verification badge' : 'Removed verification badge'
  );
}

export async function setUserBanned(targetUid: string, banned: boolean): Promise<void> {
  const snap = await getDoc(doc(db, 'users', targetUid));
  const completed = Boolean(snap.data()?.profileCompleted);
  await updateDoc(doc(db, 'users', targetUid), {
    banned,
    discoverable: !banned && completed,
    online: banned ? false : Boolean(snap.data()?.online),
    updatedAt: serverTimestamp()
  });
  await logAdminAction(banned ? 'BAN_USER' : 'UNBAN_USER', targetUid, banned ? 'Banned by admin' : 'Unbanned by admin');
}

export async function loadVerificationRequests(): Promise<VerificationRequest[]> {
  const snap = await getDocs(query(collection(db, 'verificationRequests'), limit(200)));
  return snap.docs
    .map((d) => docToModel<VerificationRequest>(d))
    .sort((a, b) => tsToMillis(b.createdAt) - tsToMillis(a.createdAt));
}

export async function reviewVerificationRequest(req: VerificationRequest, approve: boolean, adminNote: string): Promise<void> {
  const adminUid = auth.currentUser?.uid || '';
  const status = approve ? 'APPROVED' : 'REJECTED';
  await updateDoc(doc(db, 'verificationRequests', req.id), {
    status,
    adminNote: adminNote.trim().slice(0, 300),
    reviewedBy: adminUid,
    updatedAt: serverTimestamp()
  });
  await updateDoc(doc(db, 'users', req.userId), {
    verified: approve,
    updatedAt: serverTimestamp()
  });
  await logAdminAction(
    approve ? 'APPROVE_VERIFICATION' : 'REJECT_VERIFICATION',
    req.userId,
    `Verification ${status}: ${adminNote.slice(0, 150)}`
  );
}

export async function loadUserReports(): Promise<UserReport[]> {
  const snap = await getDocs(query(collection(db, 'userReports'), limit(200)));
  return snap.docs
    .map((d) => docToModel<UserReport>(d))
    .sort((a, b) => tsToMillis(b.createdAt) - tsToMillis(a.createdAt));
}

export async function resolveReport(report: UserReport, status: 'RESOLVED' | 'DISMISSED', adminAction: string, alsoBan: boolean): Promise<void> {
  const adminUid = auth.currentUser?.uid || '';
  await updateDoc(doc(db, 'userReports', report.id), {
    status,
    adminAction: adminAction.trim().slice(0, 200),
    reviewedBy: adminUid,
    updatedAt: serverTimestamp()
  });
  if (alsoBan) {
    await setUserBanned(report.reportedUid, true);
  }
  await logAdminAction(`MODERATION_${status}`, report.reportedUid, (adminAction || report.reason).slice(0, 300));
}

export async function loadAdminLogs(): Promise<AdminLog[]> {
  const snap = await getDocs(query(collection(db, 'adminLogs'), limit(100)));
  return snap.docs
    .map((d) => docToModel<AdminLog>(d))
    .sort((a, b) => tsToMillis(b.createdAt) - tsToMillis(a.createdAt));
}

export async function publishAppRelease(params: {
  versionCode: number;
  versionName: string;
  title: string;
  changelog: string;
  downloadUrl: string;
  mandatory: boolean;
}): Promise<void> {
  const adminUid = auth.currentUser?.uid;
  if (!adminUid) throw new Error('Not signed in');
  if (params.versionCode < 1) throw new Error('Version code must be >= 1.');
  if (!params.downloadUrl.startsWith('https://')) throw new Error('Download URL must start with https://');
  await setDoc(doc(db, 'appConfig', 'latestRelease'), {
    versionCode: params.versionCode,
    versionName: params.versionName.trim().slice(0, 40),
    title: params.title.trim().slice(0, 100),
    changelog: params.changelog.trim().slice(0, 1000),
    downloadUrl: params.downloadUrl.trim().slice(0, 500),
    mandatory: params.mandatory,
    publishedBy: adminUid,
    updatedAt: serverTimestamp()
  });
  await logAdminAction('PUBLISH_APP_UPDATE', 'latestRelease', `Published v${params.versionName} (${params.versionCode})`);
}

export async function loadRtcRelayConfig(): Promise<RtcRelayConfig | null> {
  const snap = await getDoc(doc(db, 'appConfig', 'rtcConfig'));
  return snap.exists() ? docToModel<RtcRelayConfig>(snap) : null;
}

export async function saveRtcRelayConfig(params: {
  meteredDomain: string;
  meteredApiKey: string;
  turnUrls: string;
  turnUsername: string;
  turnCredential: string;
  forceRelay: boolean;
}): Promise<void> {
  const adminUid = auth.currentUser?.uid;
  if (!adminUid) throw new Error('Not signed in');
  const cleanDomain = params.meteredDomain
    .trim()
    .replace(/^https?:\/\//i, '')
    .replace(/\/+$/, '')
    .slice(0, 160);
  const cleanKey = params.meteredApiKey.trim().slice(0, 256);
  const cleanUrls = params.turnUrls.trim().slice(0, 1000);
  const cleanUser = params.turnUsername.trim().slice(0, 200);
  const cleanCred = params.turnCredential.trim().slice(0, 200);

  await setDoc(doc(db, 'appConfig', 'rtcConfig'), {
    meteredDomain: cleanDomain,
    meteredApiKey: cleanKey,
    turnUrls: cleanUrls,
    turnUsername: cleanUser,
    turnCredential: cleanCred,
    forceRelay: Boolean(params.forceRelay),
    publishedBy: adminUid,
    updatedAt: serverTimestamp()
  });
  invalidateIceCache();
  await logAdminAction(
    'UPDATE_RTC_RELAY',
    'rtcConfig',
    `Updated TURN relay (metered=${Boolean(cleanDomain)}, custom=${Boolean(cleanUrls)}, forceRelay=${Boolean(params.forceRelay)})`
  );
}

export function observeCallHistory(
  uid: string,
  cb: (calls: VoiceCall[]) => void,
  maxCount = 50
): Unsubscribe {
  const q = query(
    collection(db, 'calls'),
    where('memberUids', 'array-contains', uid),
    limit(maxCount)
  );
  return onSnapshot(
    q,
    (snap) => {
      const calls = snap.docs
        .map((d) => docToModel<VoiceCall>(d))
        .filter((c) => Boolean(c.callId || c.id))
        .sort((a, b) => tsToMillis(b.createdAt) - tsToMillis(a.createdAt));
      cb(calls);
    },
    () => {
      cb([]);
    }
  );
}

const loggedCallIds = new Set<string>();

function formatShortCallSec(sec: number): string {
  const safe = Math.max(0, Math.round(sec));
  const h = Math.floor(safe / 3600);
  const m = Math.floor((safe % 3600) / 60);
  const s = safe % 60;
  if (h > 0) return `${h}h ${m.toString().padStart(2, '0')}m`;
  if (m > 0) return `${m}m ${s}s`;
  return `${s}s`;
}

export async function logCallToInbox(params: {
  callId: string;
  chatId: string;
  peerUid: string;
  isVideo: boolean;
  status: 'ENDED' | 'DECLINED' | 'MISSED';
  durationSec: number;
  ringDurationSec: number;
}): Promise<void> {
  const uid = auth.currentUser?.uid;
  if (!uid || !params.callId || !params.peerUid) return;
  if (loggedCallIds.has(params.callId)) return;
  loggedCallIds.add(params.callId);

  try {
    const sorted = [uid, params.peerUid].sort();
    const fallbackChatId = `dm_${sorted[0].slice(0, 40)}_${sorted[1].slice(0, 40)}`;
    const targetChatId = params.chatId || fallbackChatId;

    let chatRef = doc(db, 'chats', targetChatId);
    let chatSnap = await getDoc(chatRef).catch(() => null);
    let finalChatId = targetChatId;
    if (!chatSnap || !chatSnap.exists()) {
      finalChatId = await getOrCreateDirectChat(params.peerUid);
      chatRef = doc(db, 'chats', finalChatId);
      chatSnap = await getDoc(chatRef).catch(() => null);
    }

    const memberUids = Array.isArray(chatSnap?.data()?.memberUids)
      ? (chatSnap!.data()!.memberUids as string[])
      : sorted;

    const myProfMap = await getUsersByIds([uid]).catch(() => ({} as Record<string, UserProfile>));
    const myProf = myProfMap[uid];
    const senderName = (myProf?.displayName || auth.currentUser?.displayName || 'Connectro User').slice(0, 80);

    const safeDur = Math.max(0, Math.min(86_400, Math.round(params.durationSec)));
    const safeRing = Math.max(0, Math.min(3600, Math.round(params.ringDurationSec)));
    const kindLabel = params.isVideo ? 'Video call' : 'Voice call';

    let summaryText: string;
    if (params.status === 'MISSED') {
      summaryText = `Missed ${params.isVideo ? 'video' : 'voice'} call`;
    } else if (params.status === 'DECLINED') {
      summaryText = `${kindLabel} declined`;
    } else if (safeDur > 0) {
      summaryText = `${kindLabel} • ${formatShortCallSec(safeDur)}`;
    } else if (safeRing > 0) {
      summaryText = `${kindLabel} • Cut after ${formatShortCallSec(safeRing)}`;
    } else {
      summaryText = `${kindLabel} canceled`;
    }

    const invTs = (9_999_999_999_999 - Date.now()).toString().padStart(13, '0');
    const suffix = params.callId.replace(/[^a-zA-Z0-9]/g, '').slice(-10) || 'call';
    const msgId = `${invTs}_call_${suffix}`;

    await setDoc(doc(db, 'chats', finalChatId, 'messages', msgId), {
      chatId: finalChatId,
      senderId: uid,
      senderName,
      memberUids,
      type: 'CALL',
      text: summaryText,
      callId: params.callId.slice(0, 128),
      callStatus: params.status,
      isVideo: params.isVideo,
      callDurationSec: safeDur,
      ringDurationSec: safeRing,
      deliveredTo: [uid],
      seenBy: [uid],
      deleted: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });

    await updateDoc(chatRef, {
      lastMessageText: summaryText.slice(0, 120),
      lastMessageType: 'CALL',
      lastMessageSenderId: uid,
      lastMessageAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    }).catch(() => {});

    if (params.status === 'MISSED') {
      await updateDoc(doc(db, 'chatMembers', `${finalChatId}_${params.peerUid}`), {
        unreadCount: increment(1),
        updatedAt: serverTimestamp()
      }).catch(() => {});
    }
  } catch {
    loggedCallIds.delete(params.callId);
  }
}

export async function deleteMyAccount(username: string): Promise<void> {
  const user = auth.currentUser;
  if (!user) throw new Error('Not signed in.');
  const uid = user.uid;
  const email = user.email || '';
  if (email) {
    try {
      const hash = await hashEmailSha256(email);
      await deleteDoc(doc(db, 'emailRegistry', hash));
    } catch {}
  }
  if (username) {
    try {
      const uRef = doc(db, 'usernames', username.toLowerCase());
      const uSnap = await getDoc(uRef);
      if (uSnap.exists() && uSnap.data()?.uid === uid) {
        await deleteDoc(uRef);
      }
    } catch {}
  }
  await deleteDoc(doc(db, 'userPrivate', uid)).catch(() => {});
  await deleteDoc(doc(db, 'users', uid)).catch(() => {});
  await deleteUser(user);
}
