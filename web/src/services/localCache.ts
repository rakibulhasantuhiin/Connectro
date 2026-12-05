import { Timestamp } from 'firebase/firestore';
import type { Chat, ChatMember, Message, UserProfile } from '../types/models';

const PREFIX = 'connectro_cache_v1';

function reviveTimestamp(val: unknown): Timestamp | null {
  if (!val) return null;
  if (val instanceof Timestamp) return val;
  if (typeof val === 'number' && val > 0) return Timestamp.fromMillis(val);
  if (typeof val === 'object') {
    const obj = val as { seconds?: number; nanoseconds?: number; _ms?: number };
    if (typeof obj._ms === 'number' && obj._ms > 0) return Timestamp.fromMillis(obj._ms);
    if (typeof obj.seconds === 'number') {
      return new Timestamp(obj.seconds, Number(obj.nanoseconds || 0));
    }
  }
  return null;
}

function serializeTimestamp(ts?: Timestamp | null): number {
  if (!ts) return 0;
  if (typeof ts.toMillis === 'function') return ts.toMillis();
  if (typeof ts.toDate === 'function') return ts.toDate().getTime();
  return 0;
}

function safeWrite(key: string, value: unknown): void {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // QuotaExceededError — prune oldest per-chat message caches and retry once
    try {
      const msgKeys: string[] = [];
      for (let i = 0; i < localStorage.length; i++) {
        const k = localStorage.key(i);
        if (k && k.startsWith(`${PREFIX}_msgs_`)) msgKeys.push(k);
      }
      msgKeys.slice(0, Math.max(1, Math.floor(msgKeys.length / 2))).forEach((k) => {
        localStorage.removeItem(k);
      });
      localStorage.setItem(key, JSON.stringify(value));
    } catch {}
  }
}

export function loadCachedUserProfile(uid: string): UserProfile | null {
  try {
    const raw = localStorage.getItem(`${PREFIX}_me_${uid}`);
    if (!raw) return null;
    const p = JSON.parse(raw) as UserProfile & {
      _lastSeenMs?: number;
      _lastHeartbeatMs?: number;
      _createdMs?: number;
      _updatedMs?: number;
    };
    return {
      ...p,
      lastSeenAt: reviveTimestamp(p._lastSeenMs || p.lastSeenAt),
      lastHeartbeatAt: reviveTimestamp(p._lastHeartbeatMs || p.lastHeartbeatAt),
      createdAt: reviveTimestamp(p._createdMs || p.createdAt),
      updatedAt: reviveTimestamp(p._updatedMs || p.updatedAt)
    };
  } catch {
    return null;
  }
}

export function saveCachedUserProfile(uid: string, profile: UserProfile): void {
  safeWrite(`${PREFIX}_me_${uid}`, {
    ...profile,
    _lastSeenMs: serializeTimestamp(profile.lastSeenAt),
    _lastHeartbeatMs: serializeTimestamp(profile.lastHeartbeatAt),
    _createdMs: serializeTimestamp(profile.createdAt),
    _updatedMs: serializeTimestamp(profile.updatedAt)
  });
}

export function loadCachedUsers(uid: string): Record<string, UserProfile> {
  try {
    const raw = localStorage.getItem(`${PREFIX}_users_${uid}`);
    if (!raw) return {};
    const parsed = JSON.parse(raw) as Record<
      string,
      UserProfile & { _lastSeenMs?: number; _lastHeartbeatMs?: number }
    >;
    const out: Record<string, UserProfile> = {};
    for (const [k, p] of Object.entries(parsed)) {
      out[k] = {
        ...p,
        lastSeenAt: reviveTimestamp(p._lastSeenMs || p.lastSeenAt),
        lastHeartbeatAt: reviveTimestamp(p._lastHeartbeatMs || p.lastHeartbeatAt)
      };
    }
    return out;
  } catch {
    return {};
  }
}

export function saveCachedUsers(uid: string, users: Record<string, UserProfile>): void {
  const trimmed: Record<string, unknown> = {};
  Object.entries(users)
    .slice(0, 120)
    .forEach(([k, p]) => {
      trimmed[k] = {
        ...p,
        avatarData: p.avatarData && p.avatarData.length <= 165_000 ? p.avatarData : '',
        _lastSeenMs: serializeTimestamp(p.lastSeenAt),
        _lastHeartbeatMs: serializeTimestamp(p.lastHeartbeatAt)
      };
    });
  safeWrite(`${PREFIX}_users_${uid}`, trimmed);
}

const DIRECTORY_TTL_MS = 15 * 60 * 1000;

export function loadCachedDirectory(uid: string): { users: UserProfile[]; isFresh: boolean } {
  try {
    const raw = localStorage.getItem(`${PREFIX}_dir_${uid}`);
    if (!raw) return { users: [], isFresh: false };
    const parsed = JSON.parse(raw) as {
      savedAt?: number;
      users?: Array<UserProfile & { _lastSeenMs?: number; _lastHeartbeatMs?: number }>;
    };
    const arr = Array.isArray(parsed.users) ? parsed.users : [];
    const users = arr.map((p) => ({
      ...p,
      lastSeenAt: reviveTimestamp(p._lastSeenMs || p.lastSeenAt),
      lastHeartbeatAt: reviveTimestamp(p._lastHeartbeatMs || p.lastHeartbeatAt)
    }));
    const savedAt = Number(parsed.savedAt || 0);
    const isFresh = users.length > 0 && savedAt > 0 && Date.now() - savedAt < DIRECTORY_TTL_MS;
    return { users, isFresh };
  } catch {
    return { users: [], isFresh: false };
  }
}

export function saveCachedDirectory(uid: string, users: UserProfile[]): void {
  const payload = users.slice(0, 80).map((p) => ({
    ...p,
    avatarData: p.avatarData && p.avatarData.length <= 165_000 ? p.avatarData : '',
    _lastSeenMs: serializeTimestamp(p.lastSeenAt),
    _lastHeartbeatMs: serializeTimestamp(p.lastHeartbeatAt)
  }));
  safeWrite(`${PREFIX}_dir_${uid}`, { savedAt: Date.now(), users: payload });
}

export function loadCachedChats(uid: string): Chat[] {
  try {
    const raw = localStorage.getItem(`${PREFIX}_chats_${uid}`);
    if (!raw) return [];
    const arr = JSON.parse(raw) as Array<
      Chat & { _lastMessageMs?: number; _createdMs?: number; _updatedMs?: number }
    >;
    return arr.map((c) => ({
      ...c,
      typingUids: [],
      lastMessageAt: reviveTimestamp(c._lastMessageMs || c.lastMessageAt),
      createdAt: reviveTimestamp(c._createdMs || c.createdAt),
      updatedAt: reviveTimestamp(c._updatedMs || c.updatedAt)
    }));
  } catch {
    return [];
  }
}

export function saveCachedChats(uid: string, chats: Chat[]): void {
  const payload = chats.slice(0, 80).map((c) => ({
    ...c,
    typingUids: [],
    _lastMessageMs: serializeTimestamp(c.lastMessageAt),
    _createdMs: serializeTimestamp(c.createdAt),
    _updatedMs: serializeTimestamp(c.updatedAt)
  }));
  safeWrite(`${PREFIX}_chats_${uid}`, payload);
}

export function loadCachedChatMembers(uid: string): Record<string, ChatMember> {
  try {
    const raw = localStorage.getItem(`${PREFIX}_members_${uid}`);
    return raw ? (JSON.parse(raw) as Record<string, ChatMember>) : {};
  } catch {
    return {};
  }
}

export function saveCachedChatMembers(uid: string, members: Record<string, ChatMember>): void {
  safeWrite(`${PREFIX}_members_${uid}`, members);
}

const memoryMessageCache = new Map<string, Message[]>();
const MAX_MEMORY_CHATS = 32;

function setMemoryMessages(key: string, messages: Message[]): void {
  if (memoryMessageCache.has(key)) memoryMessageCache.delete(key);
  memoryMessageCache.set(key, messages.slice(0, 40));
  if (memoryMessageCache.size > MAX_MEMORY_CHATS) {
    const oldest = memoryMessageCache.keys().next().value;
    if (oldest) memoryMessageCache.delete(oldest);
  }
}

export function loadCachedMessages(uid: string, chatId: string): Message[] {
  const key = `${PREFIX}_msgs_${uid}_${chatId}`;
  const inMem = memoryMessageCache.get(key);
  if (inMem) return inMem;
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return [];
    const arr = JSON.parse(raw) as Array<Message & { _createdMs?: number; _updatedMs?: number }>;
    const revived = arr.map((m) => ({
      ...m,
      createdAt: reviveTimestamp(m._createdMs || m.createdAt),
      updatedAt: reviveTimestamp(m._updatedMs || m.updatedAt)
    }));
    if (revived.length > 0) setMemoryMessages(key, revived);
    return revived;
  } catch {
    return [];
  }
}

export function saveCachedMessages(uid: string, chatId: string, messages: Message[]): void {
  const key = `${PREFIX}_msgs_${uid}_${chatId}`;
  setMemoryMessages(key, messages);
  const payload = messages.slice(0, 35).map((m) => ({
    ...m,
    mediaData:
      m.mediaData && (m.mediaData.length <= 90_000 || m.mediaData.startsWith('http'))
        ? m.mediaData
        : '',
    _createdMs: serializeTimestamp(m.createdAt),
    _updatedMs: serializeTimestamp(m.updatedAt)
  }));
  safeWrite(key, payload);
}
