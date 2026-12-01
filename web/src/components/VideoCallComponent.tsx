import React, { useEffect, useRef, useState } from 'react';
import {
  Camera,
  CameraOff,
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

export const VideoCallComponent: React.FC<{
  call: WebCallState | null;
  controller: WebCallController;
  onOpenChat: (chatId: string) => void;
}> = ({ call, controller, onOpenChat }) => {
  const [elapsedMs, setElapsedMs] = useState(0);
  const [isVideoOn, setIsVideoOn] = useState(true);
  const localVideoRef = useRef<HTMLVideoElement | null>(null);
  const remoteVideoRef = useRef<HTMLVideoElement | null>(null);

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

  // Bind WebRTC media streams to video elements
  useEffect(() => {
    if (!call || call.status !== 'ACCEPTED') return;
    try {
      const localStream = controller.getLocalStream?.();
      if (localVideoRef.current && localStream) {
        localVideoRef.current.srcObject = localStream;
      }
      const remoteStream = controller.getRemoteStream?.();
      if (remoteVideoRef.current && remoteStream) {
        remoteVideoRef.current.srcObject = remoteStream;
      }
    } catch {}
  }, [call?.status, controller]);

  if (!call) return null;

  const isRingingIncoming = call.status === 'RINGING' && call.isIncoming;
  const statusLabel =
    call.errorMessage ||
    (call.status === 'RINGING'
      ? call.isIncoming
        ? 'Incoming Connectro Video Call'
        : 'Calling video...'
      : call.connectedAtMs
      ? formatDurationMs(elapsedMs)
      : 'Connecting video...');

  const toggleCamera = () => {
    const next = !isVideoOn;
    setIsVideoOn(next);
    controller.toggleVideo?.(next);
  };

  if (call.isMinimized) {
    return (
      <div className="fixed top-3 left-1/2 -translate-x-1/2 z-50 w-[94%] max-w-md rounded-2xl bg-[#0F172A]/95 text-white border border-white/15 shadow-2xl px-3.5 py-2.5 flex items-center gap-3 backdrop-blur-md">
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
          <div className="text-xs text-[#66E8D6] truncate">{statusLabel}</div>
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
              title="Expand video call"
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
    <div className="fixed inset-0 z-50 bg-[#070D1A] text-white flex flex-col justify-between p-4 sm:p-6 overflow-hidden">
      {/* Top Header Controls */}
      <div className="flex items-center justify-between max-w-4xl w-full mx-auto z-10">
        <button
          type="button"
          onClick={() => controller.setMinimized(true)}
          className="px-3.5 py-2 rounded-full bg-black/40 hover:bg-black/60 text-xs font-semibold flex items-center gap-1.5 backdrop-blur-md cursor-pointer border border-white/10"
        >
          <Minimize2 size={15} />
          <span>Mini PiP</span>
        </button>

        <div className="flex items-center gap-2 px-4 py-1.5 rounded-full bg-black/40 backdrop-blur-md border border-white/10 text-xs font-semibold text-[#66E8D6]">
          <span className="w-2 h-2 rounded-full bg-[#22C55E] animate-pulse" />
          <span>{statusLabel}</span>
        </div>

        {call.chatId && (
          <button
            type="button"
            onClick={() => {
              controller.setMinimized(true);
              onOpenChat(call.chatId);
            }}
            className="px-3.5 py-2 rounded-full bg-black/40 hover:bg-black/60 text-xs font-semibold flex items-center gap-1.5 backdrop-blur-md cursor-pointer border border-white/10"
          >
            <MessageCircle size={15} />
            <span>Chat</span>
          </button>
        )}
      </div>

      {/* Video Feed Layout */}
      <div className="absolute inset-0 z-0 flex items-center justify-center p-2 sm:p-6">
        {call.status === 'ACCEPTED' ? (
          <div className="relative w-full h-full max-w-5xl max-h-[82vh] rounded-3xl overflow-hidden bg-slate-950 border border-white/10 shadow-2xl flex items-center justify-center">
            {/* Remote Peer Video */}
            <video
              ref={remoteVideoRef}
              autoPlay
              playsInline
              className="w-full h-full object-cover"
            />
            {!remoteVideoRef.current?.srcObject && (
              <div className="absolute inset-0 flex flex-col items-center justify-center bg-slate-900/90 text-center p-6 gap-3">
                <AvatarView avatarData={call.peerAvatar} displayName={call.peerName} size="xl" isOnline />
                <NameWithBadge
                  name={call.peerName}
                  verified={call.peerVerified}
                  className="text-xl font-bold text-center max-w-md px-2 block"
                  badgeSize={18}
                />
                <p className="text-xs text-white/60">Waiting for remote video stream...</p>
              </div>
            )}

            {/* Local User Self-View PiP */}
            <div className="absolute bottom-6 right-6 w-32 sm:w-44 aspect-[3/4] sm:aspect-video rounded-2xl overflow-hidden bg-slate-900 border-2 border-white/20 shadow-2xl flex items-center justify-center">
              {isVideoOn ? (
                <video
                  ref={localVideoRef}
                  autoPlay
                  playsInline
                  muted
                  className="w-full h-full object-cover scale-x-[-1]"
                />
              ) : (
                <div className="w-full h-full flex items-center justify-center bg-slate-800 text-white/50 text-xs font-semibold">
                  Camera Off
                </div>
              )}
            </div>
          </div>
        ) : (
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
          </div>
        )}
      </div>

      {/* Call Action Bar */}
      <div className="max-w-md w-full mx-auto z-10 pb-4 mt-auto">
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
          <div className="flex items-center justify-around px-5 py-3 rounded-3xl bg-black/50 backdrop-blur-xl border border-white/10 shadow-2xl">
            <button
              type="button"
              onClick={() => controller.toggleMute()}
              className="flex flex-col items-center gap-1.5 cursor-pointer"
            >
              <span
                className={`w-12 h-12 rounded-full flex items-center justify-center transition ${
                  call.isMuted ? 'bg-white text-slate-900' : 'bg-white/15 hover:bg-white/25'
                }`}
              >
                {call.isMuted ? <MicOff size={20} /> : <Mic size={20} />}
              </span>
              <span className="text-[11px] text-white/80">{call.isMuted ? 'Unmute' : 'Mute'}</span>
            </button>

            <button
              type="button"
              onClick={toggleCamera}
              className="flex flex-col items-center gap-1.5 cursor-pointer"
            >
              <span
                className={`w-12 h-12 rounded-full flex items-center justify-center transition ${
                  !isVideoOn ? 'bg-white text-slate-900' : 'bg-white/15 hover:bg-white/25'
                }`}
              >
                {isVideoOn ? <Camera size={20} /> : <CameraOff size={20} />}
              </span>
              <span className="text-[11px] text-white/80">{isVideoOn ? 'Camera' : 'Off'}</span>
            </button>

            <button
              type="button"
              onClick={() => controller.endCall()}
              className="flex flex-col items-center gap-1.5 cursor-pointer"
            >
              <span className="w-14 h-14 rounded-full bg-red-500 hover:bg-red-600 flex items-center justify-center shadow-xl">
                <PhoneOff size={24} />
              </span>
              <span className="text-[11px] text-white/80">End</span>
            </button>

            <button
              type="button"
              onClick={() => controller.toggleSpeakerMute()}
              className="flex flex-col items-center gap-1.5 cursor-pointer"
            >
              <span
                className={`w-12 h-12 rounded-full flex items-center justify-center transition ${
                  call.isSpeakerMuted ? 'bg-white text-slate-900' : 'bg-white/15 hover:bg-white/25'
                }`}
              >
                {call.isSpeakerMuted ? <VolumeX size={20} /> : <Volume2 size={20} />}
              </span>
              <span className="text-[11px] text-white/80">Audio</span>
            </button>
          </div>
        )}
      </div>
    </div>
  );
};
