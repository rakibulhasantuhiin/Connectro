import type { Timestamp } from 'firebase/firestore';

export type ThemeMode = 'SYSTEM' | 'LIGHT' | 'DARK';
export type AccountPrivacy = 'PUBLIC' | 'PRIVATE';
export type ChatType = 'DIRECT' | 'GROUP';
export type MessageType = 'TEXT' | 'VOICE' | 'IMAGE' | 'FILE' | 'CALL';
export type StoryMediaType = 'IMAGE' | 'VIDEO';
export type CallStatus = 'RINGING' | 'ACCEPTED' | 'DECLINED' | 'ENDED' | 'MISSED';

export interface UserProfile {
  id: string;
  uid: string;
  displayName: string;
  displayNameLower: string;
  username: string;
  usernameChangedAt?: Timestamp | null;
  birthDay: number;
  birthMonth: number;
  birthYear: number;
  bio: string;
  avatarData: string;
  accountPrivacy: AccountPrivacy;
  verified: boolean;
  banned: boolean;
  online: boolean;
  lastSeenAt?: Timestamp | null;
  lastHeartbeatAt?: Timestamp | null;
  activeSessionId?: string;
  profileCompleted: boolean;
  discoverable: boolean;
  followersCount: number;
  followingCount: number;
  phoneNumber?: string;
  phoneHash?: string;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface Chat {
  id: string;
  type: ChatType;
  title: string;
  memberUids: string[];
  adminUids: string[];
  createdBy: string;
  lastMessageText: string;
  lastMessageType: string;
  lastMessageSenderId: string;
  lastMessageAt?: Timestamp | null;
  typingUids: string[];
  themeId?: string;
  quickEmoji?: string;
  nicknames?: Record<string, string>;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface ChatMember {
  id: string;
  chatId: string;
  userId: string;
  memberUids: string[];
  role: 'ADMIN' | 'MEMBER';
  unreadCount: number;
  muted: boolean;
  pinned?: boolean;
  pinnedAt?: Timestamp | null;
  lastReadAt?: Timestamp | null;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface ChatThemeSpec {
  id: string;
  label: string;
  outgoingStart: string;
  outgoingEnd: string;
  accent: string;
  backdropDarkTop: string;
  backdropDarkBottom: string;
  backdropLightTop: string;
  backdropLightBottom: string;
}

export const CHAT_THEMES: ReadonlyArray<ChatThemeSpec> = [
  {
    id: 'classic',
    label: 'Classic',
    outgoingStart: '#1E6FFF',
    outgoingEnd: '#00C2A8',
    accent: '#2563EB',
    backdropDarkTop: '#071022',
    backdropDarkBottom: '#0A192F',
    backdropLightTop: '#EAF2FF',
    backdropLightBottom: '#ECF7F8'
  },
  {
    id: 'love',
    label: 'Love',
    outgoingStart: '#FF3377',
    outgoingEnd: '#FF6B9E',
    accent: '#E11D64',
    backdropDarkTop: '#1E0814',
    backdropDarkBottom: '#150A18',
    backdropLightTop: '#FFEEF4',
    backdropLightBottom: '#FFF4F8'
  },
  {
    id: 'ocean',
    label: 'Ocean',
    outgoingStart: '#0284C7',
    outgoingEnd: '#06B6D4',
    accent: '#0284C7',
    backdropDarkTop: '#041724',
    backdropDarkBottom: '#071D2E',
    backdropLightTop: '#E0F5FE',
    backdropLightBottom: '#EDF9FF'
  },
  {
    id: 'sunset',
    label: 'Sunset',
    outgoingStart: '#F97316',
    outgoingEnd: '#EC4899',
    accent: '#EA580C',
    backdropDarkTop: '#1F100B',
    backdropDarkBottom: '#1B0C17',
    backdropLightTop: '#FFF1E6',
    backdropLightBottom: '#FFEEF4'
  },
  {
    id: 'berry',
    label: 'Berry',
    outgoingStart: '#9333EA',
    outgoingEnd: '#EC4899',
    accent: '#9333EA',
    backdropDarkTop: '#160921',
    backdropDarkBottom: '#140B1F',
    backdropLightTop: '#F6ECFF',
    backdropLightBottom: '#FFEFF7'
  },
  {
    id: 'emerald',
    label: 'Emerald',
    outgoingStart: '#059669',
    outgoingEnd: '#14B8A6',
    accent: '#059669',
    backdropDarkTop: '#051A16',
    backdropDarkBottom: '#081C1E',
    backdropLightTop: '#E6FAF3',
    backdropLightBottom: '#ECFCF9'
  },
  {
    id: 'aurora',
    label: 'Aurora',
    outgoingStart: '#4F46E5',
    outgoingEnd: '#06B6D4',
    accent: '#4F46E5',
    backdropDarkTop: '#0B0E24',
    backdropDarkBottom: '#071A26',
    backdropLightTop: '#EEEDFF',
    backdropLightBottom: '#EAF8FC'
  },
  {
    id: 'midnight',
    label: 'Graphite',
    outgoingStart: '#334155',
    outgoingEnd: '#0F172A',
    accent: '#64748B',
    backdropDarkTop: '#090D14',
    backdropDarkBottom: '#0F141D',
    backdropLightTop: '#EEF1F5',
    backdropLightBottom: '#F4F6F9'
  }
];

export function getChatTheme(id?: string | null): ChatThemeSpec {
  const key = (id || 'classic').toLowerCase();
  return CHAT_THEMES.find((t) => t.id === key) || CHAT_THEMES[0];
}

export const QUICK_EMOJIS: ReadonlyArray<string> = [
  '👍', '❤️', '😂', '🥰', '😮', '😢',
  '😡', '🔥', '🎉', '👏', '✨', '🙏',
  '💯', '😍', '🤣', '😘', '🫡', '🤝'
];

export function resolveChatDisplayName(
  chat: Chat | null | undefined,
  uid: string,
  fallback: string
): string {
  const nick = chat?.nicknames?.[uid];
  return nick && nick.trim().length > 0 ? nick.trim() : fallback;
}

export interface Message {
  id: string;
  chatId: string;
  senderId: string;
  senderName: string;
  memberUids: string[];
  type: MessageType;
  text: string;
  mediaData: string;
  mediaMimeType: string;
  fileName: string;
  mediaSizeBytes: number;
  audioDurationMs: number;
  waveform: number[];
  replyToMessageId: string;
  replyToPreview: string;
  deliveredTo: string[];
  seenBy: string[];
  reactions?: Record<string, string>;
  deleted: boolean;
  callId?: string;
  callStatus?: CallStatus;
  isVideo?: boolean;
  callDurationSec?: number;
  ringDurationSec?: number;
  isPendingSync?: boolean;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export const MESSENGER_REACTIONS: ReadonlyArray<{ emoji: string; label: string }> = [
  { emoji: '❤️', label: 'Love' },
  { emoji: '👍', label: 'Like' },
  { emoji: '🥰', label: 'Care' },
  { emoji: '😂', label: 'Haha' },
  { emoji: '😮', label: 'Wow' },
  { emoji: '😢', label: 'Sad' },
  { emoji: '😡', label: 'Angry' }
];

export interface Story {
  id: string;
  userId: string;
  authorName: string;
  authorUsername: string;
  authorAvatar: string;
  authorVerified: boolean;
  mediaType: StoryMediaType;
  mediaData: string;
  caption: string;
  visibility: 'PUBLIC' | 'FOLLOWERS';
  createdAt?: Timestamp | null;
  expiresAt?: Timestamp | null;
}

export interface StoryView {
  id: string;
  storyId: string;
  storyOwnerId: string;
  viewerId: string;
  viewerName: string;
  viewerUsername: string;
  viewerAvatar: string;
  viewedAt?: Timestamp | null;
}

export type StoryReactionType = 'LOVE' | 'LIKE' | 'WOW' | 'HAHA' | 'ANGRY';

export interface StoryReaction {
  id: string;
  storyId: string;
  storyOwnerId: string;
  reactorUid: string;
  reactorName: string;
  reactorUsername: string;
  reactorAvatar: string;
  reactionType: StoryReactionType;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export const STORY_REACTION_ITEMS: Array<{ type: StoryReactionType; emoji: string; label: string }> = [
  { type: 'LOVE', emoji: '❤️', label: 'Love' },
  { type: 'LIKE', emoji: '👍', label: 'Like' },
  { type: 'WOW', emoji: '😮', label: 'Wow' },
  { type: 'HAHA', emoji: '😂', label: 'Haha' },
  { type: 'ANGRY', emoji: '😡', label: 'Angry' }
];

export interface FollowRequest {
  id: string;
  fromUid: string;
  toUid: string;
  fromName: string;
  fromUsername: string;
  fromAvatar: string;
  status: 'PENDING' | 'ACCEPTED' | 'REJECTED';
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface BlockRecord {
  id: string;
  blockerUid: string;
  blockedUid: string;
  blockedName: string;
  blockedUsername: string;
  createdAt?: Timestamp | null;
}

export interface AppNotification {
  id: string;
  userId: string;
  actorUid: string;
  actorName: string;
  actorAvatar: string;
  type: string;
  title: string;
  body: string;
  targetId: string;
  read: boolean;
  createdAt?: Timestamp | null;
}

export interface VerificationRequest {
  id: string;
  userId: string;
  displayName: string;
  username: string;
  avatarData: string;
  category: string;
  reason: string;
  referenceLink: string;
  status: 'PENDING' | 'APPROVED' | 'REJECTED';
  adminNote: string;
  reviewedBy: string;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface UserReport {
  id: string;
  reporterUid: string;
  reportedUid: string;
  reportedUsername: string;
  chatId: string;
  messageId: string;
  reason: string;
  details: string;
  status: 'OPEN' | 'REVIEWED' | 'RESOLVED' | 'DISMISSED';
  adminAction: string;
  reviewedBy: string;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export interface AdminLog {
  id: string;
  adminUid: string;
  adminEmail: string;
  action: string;
  targetUid: string;
  details: string;
  createdAt?: Timestamp | null;
}

export interface AdminDashboardMetrics {
  totalRegisteredUsers: number;
  currentlyOnlineUsers: number;
  monthlyActiveUsers: number;
  dailyNewRegistrations: number;
  totalMessages: number;
  pendingVerifications: number;
  bannedAccounts: number;
  openReports: number;
}

export interface AdminUserRow {
  profile: UserProfile;
  email: string;
}

export interface AppReleaseInfo {
  id: string;
  versionCode: number;
  versionName: string;
  title: string;
  changelog: string;
  downloadUrl: string;
  mandatory: boolean;
  publishedBy: string;
  updatedAt?: Timestamp | null;
}

export interface RtcRelayConfig {
  id: string;
  meteredDomain: string;
  meteredApiKey: string;
  turnUrls: string;
  turnUsername: string;
  turnCredential: string;
  forceRelay: boolean;
  publishedBy: string;
  updatedAt?: Timestamp | null;
}

export interface VoiceCall {
  id: string;
  callId: string;
  chatId: string;
  callerUid: string;
  callerName: string;
  callerUsername: string;
  callerAvatar: string;
  callerVerified: boolean;
  calleeUid: string;
  calleeName: string;
  calleeUsername: string;
  calleeAvatar: string;
  calleeVerified: boolean;
  memberUids: string[];
  isVideo?: boolean;
  durationSec?: number | null;
  status: CallStatus;
  offerSdp: string;
  answerSdp: string;
  iceRestartNonce?: string;
  createdAt?: Timestamp | null;
  updatedAt?: Timestamp | null;
}

export function tsToMillis(ts?: Timestamp | null): number {
  if (!ts) return 0;
  if (typeof ts.toMillis === 'function') return ts.toMillis();
  if (typeof ts.toDate === 'function') return ts.toDate().getTime();
  return 0;
}

export function isActuallyOnline(user?: UserProfile | null, nowMs = Date.now()): boolean {
  if (!user || !user.online) return false;
  const hb = tsToMillis(user.lastHeartbeatAt) || tsToMillis(user.lastSeenAt);
  if (!hb) return false;
  return nowMs - hb <= 270_000;
}

export function resolveLastSeenMs(user?: UserProfile | null, fallbackRecentMs = 0): number {
  return Math.max(
    tsToMillis(user?.lastHeartbeatAt),
    tsToMillis(user?.lastSeenAt),
    fallbackRecentMs > 0 ? fallbackRecentMs : 0
  );
}

export function formatLastSeenMs(ms: number, nowMs = Date.now()): string {
  if (!ms) return '';
  const diff = Math.max(0, nowMs - ms);
  if (diff < 60_000) return 'just now';
  if (diff < 3_600_000) return `${Math.floor(diff / 60_000)}m ago`;
  const d = new Date(ms);
  const now = new Date(nowMs);
  const sameDay =
    d.getDate() === now.getDate() &&
    d.getMonth() === now.getMonth() &&
    d.getFullYear() === now.getFullYear();
  if (sameDay) {
    return d.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
  }
  const yesterday = new Date(now);
  yesterday.setDate(now.getDate() - 1);
  const isYesterday =
    d.getDate() === yesterday.getDate() &&
    d.getMonth() === yesterday.getMonth() &&
    d.getFullYear() === yesterday.getFullYear();
  if (isYesterday) {
    return `Yesterday ${d.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' })}`;
  }
  return d.toLocaleDateString([], { month: 'short', day: 'numeric' });
}

const MONTH_NAMES = [
  'January', 'February', 'March', 'April', 'May', 'June',
  'July', 'August', 'September', 'October', 'November', 'December'
];

export function formatBirthDate(user: UserProfile): string {
  const day = Math.min(31, Math.max(1, Number(user.birthDay || 1)));
  const monthIdx = Math.min(11, Math.max(0, Number(user.birthMonth || 1) - 1));
  const year = Math.min(2025, Math.max(1900, Number(user.birthYear || 2000)));
  return `${day} ${MONTH_NAMES[monthIdx]} ${year}`;
}

export function daysUntilUsernameChange(user: UserProfile, nowMs = Date.now()): number {
  if (!user.username || !user.profileCompleted) return 0;
  const refMs = tsToMillis(user.usernameChangedAt) || tsToMillis(user.createdAt);
  if (!refMs) return 0;
  const cooldownMs = 60 * 24 * 60 * 60 * 1000;
  const elapsed = nowMs - refMs;
  if (elapsed >= cooldownMs) return 0;
  const dayMs = 24 * 60 * 60 * 1000;
  return Math.max(1, Math.ceil((cooldownMs - elapsed) / dayMs));
}

export function formatTimestamp(ts?: Timestamp | null): string {
  const ms = tsToMillis(ts);
  if (!ms) return 'Now';
  const diff = Date.now() - ms;
  if (diff < 60_000) return 'Just now';
  if (diff < 3_600_000) return `${Math.floor(diff / 60_000)}m`;
  const d = new Date(ms);
  const now = new Date();
  const sameDay =
    d.getDate() === now.getDate() &&
    d.getMonth() === now.getMonth() &&
    d.getFullYear() === now.getFullYear();
  if (sameDay) {
    return d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
  }
  return d.toLocaleDateString([], { month: 'short', day: 'numeric' });
}

export function formatDurationMs(ms: number): string {
  const totalSec = Math.max(0, Math.floor(ms / 1000));
  const min = Math.floor(totalSec / 60);
  const sec = totalSec % 60;
  return `${min}:${sec.toString().padStart(2, '0')}`;
}

export function isVideoCallRecord(call: VoiceCall): boolean {
  if (typeof call.isVideo === 'boolean') return call.isVideo;
  return /\bm=video\b/i.test(call.offerSdp || '');
}

export function resolveCallDurationSec(call: VoiceCall): number {
  if (typeof call.durationSec === 'number' && Number.isFinite(call.durationSec)) {
    return Math.max(0, Math.round(call.durationSec));
  }
  if (call.status === 'ENDED' && (call.answerSdp || '').trim().length > 0) {
    const startMs = tsToMillis(call.createdAt);
    const endMs = tsToMillis(call.updatedAt);
    if (startMs > 0 && endMs > startMs) {
      return Math.min(86_400, Math.max(0, Math.round((endMs - startMs) / 1000)));
    }
  }
  return 0;
}

export function formatCallDurationSec(sec: number): string {
  const safe = Math.max(0, Math.round(sec));
  const hrs = Math.floor(safe / 3600);
  const mins = Math.floor((safe % 3600) / 60);
  const rem = safe % 60;
  if (hrs > 0) {
    return `${hrs}h ${mins.toString().padStart(2, '0')}m ${rem.toString().padStart(2, '0')}s`;
  }
  return `${mins}:${rem.toString().padStart(2, '0')}`;
}

export function formatCallDurationShort(sec: number): string {
  const safe = Math.max(0, Math.round(sec));
  const hrs = Math.floor(safe / 3600);
  const mins = Math.floor((safe % 3600) / 60);
  const rem = safe % 60;
  if (hrs > 0) return `${hrs}h ${mins.toString().padStart(2, '0')}m`;
  if (mins > 0) return `${mins}m ${rem}s`;
  return `${rem}s`;
}

export function formatCallTimestamp(ts?: Timestamp | null): string {
  const ms = tsToMillis(ts);
  if (!ms) return 'Just now';
  const d = new Date(ms);
  const now = new Date();
  const sameDay =
    d.getDate() === now.getDate() &&
    d.getMonth() === now.getMonth() &&
    d.getFullYear() === now.getFullYear();
  const timeStr = d.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
  if (sameDay) {
    return `Today, ${timeStr}`;
  }
  const yesterday = new Date(now);
  yesterday.setDate(now.getDate() - 1);
  const isYesterday =
    d.getDate() === yesterday.getDate() &&
    d.getMonth() === yesterday.getMonth() &&
    d.getFullYear() === yesterday.getFullYear();
  if (isYesterday) {
    return `Yesterday, ${timeStr}`;
  }
  const dateStr = d.toLocaleDateString([], { month: 'short', day: 'numeric' });
  return `${dateStr}, ${timeStr}`;
}

export function formatStoryTimestamp(ts?: Timestamp | null): string {
  const ms = tsToMillis(ts);
  if (!ms) return 'Just now';
  const d = new Date(ms);
  const clock = d.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
  const diffMs = Math.max(0, Date.now() - ms);
  let rel: string;
  if (diffMs < 60_000) rel = 'Just now';
  else if (diffMs < 3_600_000) rel = `${Math.floor(diffMs / 60_000)}m ago`;
  else rel = `${Math.floor(diffMs / 3_600_000)}h ago`;
  return `${rel} • ${clock}`;
}

export function isPendingDirectRequest(chat?: Chat | null): boolean {
  if (!chat || chat.type !== 'DIRECT') return false;
  return (
    Array.isArray(chat.adminUids) &&
    chat.adminUids.length === 1 &&
    Boolean(chat.createdBy) &&
    !chat.adminUids.includes(chat.createdBy)
  );
}

export function isIncomingRequestFor(chat: Chat | null | undefined, uid: string): boolean {
  return isPendingDirectRequest(chat) && Boolean(chat?.adminUids?.includes(uid));
}

export function isOutgoingRequestFrom(chat: Chat | null | undefined, uid: string): boolean {
  return isPendingDirectRequest(chat) && chat?.createdBy === uid;
}
