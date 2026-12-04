import React from 'react';
import {
  MessageSquare,
  Phone,
  PhoneIncoming,
  PhoneMissed,
  PhoneOutgoing,
  Video
} from 'lucide-react';
import {
  type UserProfile,
  type VoiceCall,
  formatCallDurationSec,
  formatCallTimestamp,
  isActuallyOnline,
  isVideoCallRecord,
  resolveCallDurationSec
} from '../types/models';
import { AvatarView, NameWithBadge } from './CommonUi';

export type CallHistoryFilter = 'ALL' | 'VIDEO' | 'VOICE' | 'MISSED';

function resolvePeer(call: VoiceCall, currentUid: string, usersCache: Record<string, UserProfile>) {
  const isOutgoing = call.callerUid === currentUid;
  const peerUid = isOutgoing ? call.calleeUid : call.callerUid;
  const cached = peerUid ? usersCache[peerUid] : undefined;
  const displayName =
    cached?.displayName || (isOutgoing ? call.calleeName : call.callerName) || 'Connectro User';
  const username =
    cached?.username || (isOutgoing ? call.calleeUsername : call.callerUsername) || '';
  const avatarData =
    cached?.avatarData || (isOutgoing ? call.calleeAvatar : call.callerAvatar) || '';
  const verified = Boolean(
    cached?.verified ?? (isOutgoing ? call.calleeVerified : call.callerVerified)
  );
  const profile: UserProfile | null = peerUid
    ? cached || {
        id: peerUid,
        uid: peerUid,
        displayName,
        displayNameLower: displayName.toLowerCase(),
        username,
        birthDay: 1,
        birthMonth: 1,
        birthYear: 2000,
        bio: '',
        avatarData,
        accountPrivacy: 'PUBLIC',
        verified,
        banned: false,
        online: false,
        profileCompleted: true,
        discoverable: true,
        followersCount: 0,
        followingCount: 0
      }
    : null;
  return {
    isOutgoing,
    peerUid,
    displayName,
    username,
    avatarData,
    verified,
    isOnline: isActuallyOnline(cached),
    profile
  };
}

export function isUnansweredOrMissedCall(call: VoiceCall): boolean {
  const dur = resolveCallDurationSec(call);
  if (call.status === 'MISSED' || call.status === 'DECLINED') return true;
  if (call.status === 'ENDED' && dur === 0 && !(call.answerSdp || '').trim()) return true;
  return false;
}

export const CallHistoryList: React.FC<{
  calls: VoiceCall[];
  currentUid: string;
  usersCache: Record<string, UserProfile>;
  filter: CallHistoryFilter;
  onChangeFilter: (f: CallHistoryFilter) => void;
  onStartCall?: (target: UserProfile, chatId: string, isVideo: boolean) => void;
  onOpenChat?: (chatId: string) => void;
  maxVisible?: number;
  emptyHint?: string;
}> = ({
  calls,
  currentUid,
  usersCache,
  filter,
  onChangeFilter,
  onStartCall,
  onOpenChat,
  maxVisible,
  emptyHint = 'Past audio and video calls will appear here with duration and time.'
}) => {
  const filtered = calls.filter((call) => {
    const isVideo = isVideoCallRecord(call);
    if (filter === 'VIDEO') return isVideo;
    if (filter === 'VOICE') return !isVideo;
    if (filter === 'MISSED') return isUnansweredOrMissedCall(call);
    return true;
  });

  const visible = typeof maxVisible === 'number' ? filtered.slice(0, maxVisible) : filtered;

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap gap-1.5">
        {(['ALL', 'VIDEO', 'VOICE', 'MISSED'] as CallHistoryFilter[]).map((f) => (
          <button
            key={f}
            type="button"
            onClick={() => onChangeFilter(f)}
            className={`px-3 py-1 rounded-full text-xs font-semibold transition cursor-pointer ${
              filter === f
                ? 'bg-[#1E6FFF] text-white shadow-sm'
                : 'bg-[var(--bg-surface-variant)]/70 text-[var(--text-secondary)] hover:text-[var(--text-primary)]'
            }`}
          >
            {f === 'ALL' ? 'All' : f === 'VIDEO' ? 'Video' : f === 'VOICE' ? 'Voice' : 'Missed'}
          </button>
        ))}
      </div>

      {visible.length === 0 ? (
        <div className="py-6 text-center rounded-2xl bg-[var(--bg-surface-variant)]/35 px-4">
          <p className="text-xs font-semibold text-[var(--text-primary)]">No call history yet</p>
          <p className="text-[11px] text-[var(--text-secondary)] mt-1">{emptyHint}</p>
        </div>
      ) : (
        <div className="space-y-2">
          {visible.map((call) => {
            const peer = resolvePeer(call, currentUid, usersCache);
            const isVideo = isVideoCallRecord(call);
            const durationSec = resolveCallDurationSec(call);
            const unanswered = isUnansweredOrMissedCall(call);
            const showAlertRed =
              call.status === 'DECLINED' ||
              (!peer.isOutgoing && unanswered);

            const statusLabel =
              call.status === 'DECLINED'
                ? 'Declined'
                : call.status === 'MISSED'
                ? peer.isOutgoing
                  ? 'No answer'
                  : 'Missed'
                : call.status === 'RINGING'
                ? peer.isOutgoing
                  ? 'Ringing'
                  : 'Incoming'
                : durationSec > 0
                ? formatCallDurationSec(durationSec)
                : call.answerSdp
                ? '0:00'
                : peer.isOutgoing
                ? 'Canceled'
                : 'Missed';

            const directionLabel = peer.isOutgoing ? 'Outgoing' : 'Incoming';
            const typeLabel = isVideo ? 'Video' : 'Voice';

            return (
              <div
                key={call.id || call.callId}
                className="flex items-center gap-3 p-2.5 rounded-2xl bg-[var(--bg-surface-variant)]/45 border border-[var(--border-subtle)]/70"
              >
                <AvatarView
                  avatarData={peer.avatarData}
                  displayName={peer.displayName}
                  size="sm"
                  isOnline={peer.isOnline}
                />

                <div className="min-w-0 flex-1">
                  <div className="flex items-center gap-1.5 min-w-0">
                    <NameWithBadge
                      name={peer.displayName}
                      verified={peer.verified}
                      singleLine
                      className="text-sm font-semibold"
                      badgeSize={13}
                    />
                  </div>
                  <div className="flex flex-wrap items-center gap-1.5 text-[11px] mt-0.5">
                    {showAlertRed ? (
                      <PhoneMissed size={12} className="text-red-500 shrink-0" />
                    ) : peer.isOutgoing ? (
                      <PhoneOutgoing size={12} className="text-[#1E6FFF] shrink-0" />
                    ) : (
                      <PhoneIncoming size={12} className="text-emerald-500 shrink-0" />
                    )}
                    <span className={showAlertRed ? 'text-red-500 font-semibold' : 'text-[var(--text-secondary)]'}>
                      {directionLabel} {typeLabel.toLowerCase()}
                    </span>
                    <span className="text-[var(--text-secondary)]">&bull;</span>
                    <span
                      className={`font-semibold ${
                        showAlertRed
                          ? 'text-red-500'
                          : durationSec > 0
                          ? 'text-[var(--text-primary)]'
                          : 'text-[var(--text-secondary)]'
                      }`}
                    >
                      {statusLabel}
                    </span>
                    <span className="text-[var(--text-secondary)]">&bull;</span>
                    <span className="text-[var(--text-secondary)] truncate">
                      {formatCallTimestamp(call.createdAt)}
                    </span>
                  </div>
                </div>

                <div className="flex items-center gap-1.5 shrink-0">
                  {onOpenChat && call.chatId && (
                    <button
                      type="button"
                      onClick={() => onOpenChat(call.chatId)}
                      title="Open Chat"
                      className="w-8 h-8 rounded-full liquid-glass-icon flex items-center justify-center text-[var(--text-secondary)] hover:text-[#1E6FFF] cursor-pointer"
                    >
                      <MessageSquare size={14} />
                    </button>
                  )}
                  {onStartCall && peer.profile && (
                    <>
                      <button
                        type="button"
                        onClick={() => onStartCall(peer.profile!, call.chatId || '', false)}
                        title="Voice Call"
                        className="w-8 h-8 rounded-full liquid-glass-icon flex items-center justify-center text-[#1E6FFF] cursor-pointer"
                      >
                        <Phone size={14} />
                      </button>
                      <button
                        type="button"
                        onClick={() => onStartCall(peer.profile!, call.chatId || '', true)}
                        title="Video Call"
                        className="w-8 h-8 rounded-full liquid-glass-icon flex items-center justify-center text-[#1E6FFF] cursor-pointer"
                      >
                        <Video size={14} />
                      </button>
                    </>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
};
