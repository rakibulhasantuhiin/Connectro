import React, { useEffect, useState } from 'react';
import {
  Maximize2,
  MessageCircle,
  Mic,
  MicOff,
  Minimize2,
  Phone,
  PhoneOff,
  Volume2,
  VolumeX
} from 'lucide-react';
import type { WebCallController, WebCallState } from '../services/webCallManager';
import { formatDurationMs } from '../types/models';
import { AvatarView, NameWithBadge } from './CommonUi';
import { NetworkQualityIndicator } from './NetworkQualityIndicator';

export const CallOverlay: React.FC<{
  call: WebCallState | null;
  controller: WebCallController;
  onOpenChat: (chatId: string) => void;
}> = ({ call, controller, onOpenChat }) => {
  const [elapsedMs, setElapsedMs] = useState(0);

  useEffect(() => {
    if (!call?.connectedAtMs) {
      setElapsedMs(0);
      return;
    }
    const id = window.setInterval(() => {
      setElapsedMs(Math.max(0, Date.now() - call.connectedAtMs!));
    }, 1000);
    return () => clearInterval(id);
  }, [call?.connectedAtMs]);

  if (!call) return null;

  const isRingingIncoming = call.status === 'RINGING' && call.isIncoming;
  const statusLabel =
    call.errorMessage ||
    (call.status === 'RINGING'
      ? call.isIncoming
        ? 'Incoming Connectro Voice Call'
        : 'Ringing...'
      : call.connectedAtMs
      ? formatDurationMs(elapsedMs)
      : 'Connecting audio...');

  if (call.isMinimized) {
    return (
      <div className="fixed top-3 left-1/2 -translate-x-1/2 z-50 w-[94%] max-w-md rounded-3xl bg-slate-900/75 text-white border border-white/25 shadow-[0_18px_40px_rgba(0,0,0,0.45)] px-3.5 py-2.5 flex items-center gap-3 backdrop-blur-2xl">
        <AvatarView avatarData={call.peerAvatar} displayName={call.peerName} size="sm" isOnline />
        <button
          type="button"
          onClick={() => controller.setMinimized(false)}
          className="flex-1 min-w-0 text-left cursor-pointer"
        >
          <NameWithBadge
            name={call.peerName}
            verified={call.peerVerified}
            className="text-sm font-bold block"
            badgeSize={13}
          />
          <div className="flex items-center gap-1.5 mt-0.5 min-w-0">
            <span className="text-xs text-[#66E8D6] truncate">{statusLabel}</span>
            <NetworkQualityIndicator quality={call.networkQuality} compact />
          </div>
        </button>

        {isRingingIncoming ? (
          <div className="flex items-center gap-2 shrink-0">
            <button
              type="button"
              onClick={() => controller.declineIncomingCall()}
              className="w-9 h-9 rounded-full bg-red-500 hover:bg-red-600 flex items-center justify-center cursor-pointer"
              aria-label="Decline call"
            >
              <PhoneOff size={16} />
            </button>
            <button
              type="button"
              onClick={() => controller.acceptIncomingCall()}
              className="w-9 h-9 rounded-full bg-[#22C55E] hover:bg-emerald-600 flex items-center justify-center cursor-pointer"
              aria-label="Accept call"
            >
              <Phone size={16} />
            </button>
          </div>
        ) : (
          <div className="flex items-center gap-1.5 shrink-0">
            <button
              type="button"
              onClick={() => controller.toggleMute()}
              className={`w-9 h-9 rounded-full flex items-center justify-center cursor-pointer ${
                call.isMuted ? 'bg-white text-slate-900' : 'bg-white/15'
              }`}
            >
              {call.isMuted ? <MicOff size={16} /> : <Mic size={16} />}
            </button>
            <button
              type="button"
              onClick={() => controller.setMinimized(false)}
              className="w-9 h-9 rounded-full bg-white/15 hover:bg-white/25 flex items-center justify-center cursor-pointer"
              title="Expand call"
            >
              <Maximize2 size={15} />
            </button>
            <button
              type="button"
              onClick={() => controller.endCall()}
              className="w-9 h-9 rounded-full bg-red-500 hover:bg-red-600 flex items-center justify-center cursor-pointer"
            >
              <PhoneOff size={16} />
            </button>
          </div>
        )}
      </div>
    );
  }

  return (
    <div className="fixed inset-0 z-50 bg-gradient-to-b from-[#071124] via-[#0B2A5A] to-[#090E1A] text-white flex flex-col justify-between p-6">
      <div className="flex items-center justify-between max-w-md w-full mx-auto">
        <button
          type="button"
          onClick={() => controller.setMinimized(true)}
          className="px-3.5 py-2 rounded-full bg-white/14 hover:bg-white/22 backdrop-blur-2xl border border-white/30 text-xs font-semibold flex items-center gap-1.5 cursor-pointer transition"
        >
          <Minimize2 size={15} />
          <span>Mini PiP</span>
        </button>

        {call.chatId && (
          <button
            type="button"
            onClick={() => {
              controller.setMinimized(true);
              onOpenChat(call.chatId);
            }}
            className="px-3.5 py-2 rounded-full bg-white/14 hover:bg-white/22 backdrop-blur-2xl border border-white/30 text-xs font-semibold flex items-center gap-1.5 cursor-pointer transition"
          >
            <MessageCircle size={15} />
            <span>Open Chat</span>
          </button>
        )}
      </div>

      <div className="flex flex-col items-center text-center my-auto">
        <div className="relative flex items-center justify-center mb-6">
          <span className="absolute w-36 h-36 rounded-full bg-[#00C2A8]/20 animate-ping" />
          <span className="absolute w-28 h-28 rounded-full bg-[#1E6FFF]/30" />
          <AvatarView avatarData={call.peerAvatar} displayName={call.peerName} size="xl" isOnline />
        </div>

        <NameWithBadge
          name={call.peerName}
          verified={call.peerVerified}
          className="text-2xl font-bold text-center max-w-md px-2 block"
          badgeSize={20}
        />
        {call.peerUsername && <div className="text-sm text-white/65 mt-0.5">@{call.peerUsername}</div>}
        <div className="mt-3 px-4 py-1.5 rounded-full bg-white/10 text-sm font-semibold text-[#66E8D6]">
          {statusLabel}
        </div>
        <div className="mt-2.5">
          <NetworkQualityIndicator quality={call.networkQuality} />
        </div>
      </div>

      <div className="max-w-sm w-full mx-auto pb-4">
        {isRingingIncoming ? (
          <div className="flex items-center justify-around">
            <button
              type="button"
              onClick={() => controller.declineIncomingCall()}
              className="flex flex-col items-center gap-2 cursor-pointer"
            >
              <span className="w-16 h-16 rounded-full bg-red-500 hover:bg-red-600 flex items-center justify-center shadow-xl">
                <PhoneOff size={26} />
              </span>
              <span className="text-xs font-medium text-white/80">Decline</span>
            </button>
            <button
              type="button"
              onClick={() => controller.acceptIncomingCall()}
              className="flex flex-col items-center gap-2 cursor-pointer"
            >
              <span className="w-16 h-16 rounded-full bg-[#22C55E] hover:bg-emerald-600 flex items-center justify-center shadow-xl">
                <Phone size={26} />
              </span>
              <span className="text-xs font-medium text-white/80">Accept</span>
            </button>
          </div>
        ) : (
          <div className="flex items-center justify-around">
            <button
              type="button"
              onClick={() => controller.toggleMute()}
              className="flex flex-col items-center gap-2 cursor-pointer"
            >
              <span
                className={`w-14 h-14 rounded-full flex items-center justify-center ${
                  call.isMuted ? 'bg-white text-slate-900' : 'bg-white/15 hover:bg-white/25'
                }`}
              >
                {call.isMuted ? <MicOff size={22} /> : <Mic size={22} />}
              </span>
              <span className="text-xs text-white/80">{call.isMuted ? 'Unmute' : 'Mute'}</span>
            </button>

            <button
              type="button"
              onClick={() => controller.endCall()}
              className="flex flex-col items-center gap-2 cursor-pointer"
            >
              <span className="w-16 h-16 rounded-full bg-red-500 hover:bg-red-600 flex items-center justify-center shadow-xl">
                <PhoneOff size={26} />
              </span>
              <span className="text-xs text-white/80">End Call</span>
            </button>

            <button
              type="button"
              onClick={() => controller.toggleSpeakerMute()}
              className="flex flex-col items-center gap-2 cursor-pointer"
            >
              <span
                className={`w-14 h-14 rounded-full flex items-center justify-center ${
                  call.isSpeakerMuted ? 'bg-white text-slate-900' : 'bg-white/15 hover:bg-white/25'
                }`}
              >
                {call.isSpeakerMuted ? <VolumeX size={22} /> : <Volume2 size={22} />}
              </span>
              <span className="text-xs text-white/80">{call.isSpeakerMuted ? 'Muted' : 'Audio'}</span>
            </button>
          </div>
        )}
      </div>
    </div>
  );
};
