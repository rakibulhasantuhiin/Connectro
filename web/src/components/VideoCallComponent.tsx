import React, { useEffect, useRef, useState } from 'react';
import {
  Camera,
  CameraOff,
  Maximize2,
  MessageCircle,
  Mic,
  MicOff,
  Minimize2,
  PhoneOff,
  SwitchCamera,
  Video,
  Volume2,
  VolumeX
} from 'lucide-react';
import type { WebCallController, WebCallState } from '../services/webCallManager';
import { formatDurationMs } from '../types/models';
import { AvatarView, NameWithBadge } from './CommonUi';
import { NetworkQualityIndicator } from './NetworkQualityIndicator';

export const VideoCallComponent: React.FC<{
  call: WebCallState | null;
  controller: WebCallController;
  onOpenChat: (chatId: string) => void;
}> = ({ call, controller, onOpenChat }) => {
  const [elapsedMs, setElapsedMs] = useState(0);
  const localVideoRef = useRef<HTMLVideoElement | null>(null);
  const remoteVideoRef = useRef<HTMLVideoElement | null>(null);

  const attachStream = (el: HTMLVideoElement | null, stream: MediaStream | null) => {
    if (!el || !stream) return;
    try {
      if (el.srcObject !== stream) {
        el.srcObject = stream;
      }
      el.play().catch(() => {});
    } catch {}
  };

  const setLocalVideoEl = (el: HTMLVideoElement | null) => {
    localVideoRef.current = el;
    attachStream(el, controller.getLocalStream());
  };

  const setRemoteVideoEl = (el: HTMLVideoElement | null) => {
    remoteVideoRef.current = el;
    attachStream(el, controller.getRemoteStream());
  };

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

  useEffect(() => {
    if (!call || call.isMinimized) return;
    attachStream(localVideoRef.current, controller.getLocalStream());
    attachStream(remoteVideoRef.current, controller.getRemoteStream());
  }, [
    call?.status,
    call?.streamRevision,
    call?.isVideoOn,
    call?.hasLocalVideo,
    call?.hasRemoteVideo,
    call?.isMinimized,
    controller
  ]);

  if (!call) return null;

  const isRingingIncoming = call.status === 'RINGING' && call.isIncoming;
  const statusLabel =
    call.errorMessage ||
    (call.status === 'RINGING'
      ? call.isIncoming
        ? 'Incoming Connectro Video Call'
        : 'Video calling...'
      : call.connectedAtMs
      ? formatDurationMs(elapsedMs)
      : 'Connecting video...');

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
          <div className="text-xs text-[#66E8D6] flex items-center gap-1.5 mt-0.5 min-w-0">
            <Video size={12} className="shrink-0" />
            <span className="truncate">{statusLabel}</span>
            <NetworkQualityIndicator quality={call.networkQuality} compact />
          </div>
        </button>

        {isRingingIncoming ? (
          <div className="flex items-center gap-2 shrink-0">
            <button
              type="button"
              onClick={() => controller.declineIncomingCall()}
              className="w-10 h-10 rounded-full bg-red-500 hover:bg-red-600 flex items-center justify-center cursor-pointer"
              aria-label="Decline video call"
            >
              <PhoneOff size={16} />
            </button>
            <button
              type="button"
              onClick={() => controller.acceptIncomingCall()}
              className="w-10 h-10 rounded-full bg-[#22C55E] hover:bg-emerald-600 flex items-center justify-center cursor-pointer"
              aria-label="Accept video call"
            >
              <Video size={16} />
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
              aria-label={call.isMuted ? 'Unmute' : 'Mute'}
            >
              {call.isMuted ? <MicOff size={16} /> : <Mic size={16} />}
            </button>
            <button
              type="button"
              onClick={() => controller.toggleVideo()}
              className={`w-9 h-9 rounded-full flex items-center justify-center cursor-pointer ${
                !call.isVideoOn ? 'bg-white text-slate-900' : 'bg-white/15'
              }`}
              aria-label={call.isVideoOn ? 'Turn camera off' : 'Turn camera on'}
            >
              {call.isVideoOn ? <Camera size={16} /> : <CameraOff size={16} />}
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
              aria-label="End video call"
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
      <div className="flex items-center justify-between max-w-4xl w-full mx-auto z-10 gap-2">
        <button
          type="button"
          onClick={() => controller.setMinimized(true)}
          className="px-3.5 py-2 rounded-full bg-white/14 hover:bg-white/22 text-xs font-semibold flex items-center gap-1.5 backdrop-blur-2xl cursor-pointer border border-white/30 shadow-lg transition"
        >
          <Minimize2 size={15} />
          <span className="hidden xs:inline sm:inline">Mini PiP</span>
        </button>

        <div className="flex flex-col items-center gap-1.5 min-w-0">
          <div className="flex items-center gap-2 px-3.5 sm:px-4 py-1.5 rounded-full bg-white/14 backdrop-blur-2xl border border-white/30 text-xs font-semibold text-[#66E8D6] shadow-lg truncate max-w-full">
            <span className="w-2 h-2 rounded-full bg-[#22C55E] animate-pulse shrink-0" />
            <span className="truncate">{statusLabel}</span>
          </div>
          <NetworkQualityIndicator quality={call.networkQuality} />
        </div>

        {call.chatId ? (
          <button
            type="button"
            onClick={() => {
              controller.setMinimized(true);
              onOpenChat(call.chatId);
            }}
            className="px-3.5 py-2 rounded-full bg-white/14 hover:bg-white/22 text-xs font-semibold flex items-center gap-1.5 backdrop-blur-2xl cursor-pointer border border-white/30 shadow-lg transition"
          >
            <MessageCircle size={15} />
            <span className="hidden xs:inline sm:inline">Chat</span>
          </button>
        ) : (
          <div className="w-12 sm:w-16" />
        )}
      </div>

      {/* Video Feed Layout */}
      <div className="absolute inset-0 z-0 flex items-center justify-center p-2 sm:p-6">
        {call.status === 'ACCEPTED' ? (
          <div className="relative w-full h-full max-w-5xl max-h-[82vh] rounded-3xl overflow-hidden bg-slate-950 border border-white/10 shadow-2xl flex items-center justify-center">
            <video
              ref={setRemoteVideoEl}
              autoPlay
              playsInline
              muted
              onLoadedData={(e) => {
                e.currentTarget.play().catch(() => {});
              }}
              className="w-full h-full object-cover"
            />
            {!call.hasRemoteVideo && (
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

            {/* Local User Self-View PiP (Liquid Glass Squircle) */}
            <div className="absolute top-16 sm:top-auto sm:bottom-6 right-3 sm:right-6 w-28 h-40 sm:w-36 sm:h-52 rounded-[28px] sm:rounded-[32px] p-1 bg-gradient-to-br from-white/30 via-white/12 to-white/5 backdrop-blur-2xl border border-white/40 shadow-[0_14px_34px_rgba(0,0,0,0.45)] flex items-center justify-center">
              <div className="w-full h-full rounded-[24px] sm:rounded-[28px] overflow-hidden bg-slate-900/75 flex items-center justify-center">
                {call.isVideoOn && call.hasLocalVideo ? (
                  <video
                    ref={setLocalVideoEl}
                    autoPlay
                    playsInline
                    muted
                    className={`w-full h-full object-cover ${call.facingMode === 'user' ? 'scale-x-[-1]' : ''}`}
                  />
                ) : (
                  <div className="w-full h-full flex flex-col items-center justify-center gap-1 text-white/75 text-[11px] font-semibold">
                    <CameraOff size={18} />
                    <span>Cam Off</span>
                  </div>
                )}
              </div>
            </div>
          </div>
        ) : (
          <div className="relative w-full h-full flex flex-col items-center justify-center text-center">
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

            {!call.isIncoming && call.hasLocalVideo && (
              <div className="absolute bottom-28 right-4 sm:right-8 w-28 h-40 sm:w-36 sm:h-52 rounded-[28px] sm:rounded-[32px] p-1 bg-gradient-to-br from-white/30 via-white/12 to-white/5 backdrop-blur-2xl border border-white/40 shadow-[0_14px_34px_rgba(0,0,0,0.45)]">
                <div className="w-full h-full rounded-[24px] sm:rounded-[28px] overflow-hidden bg-slate-900/75 flex items-center justify-center">
                  {call.isVideoOn ? (
                    <video
                      ref={setLocalVideoEl}
                      autoPlay
                      playsInline
                      muted
                      className={`w-full h-full object-cover ${call.facingMode === 'user' ? 'scale-x-[-1]' : ''}`}
                    />
                  ) : (
                    <div className="w-full h-full flex items-center justify-center text-white/75 text-[11px] font-semibold">
                      Cam Off
                    </div>
                  )}
                </div>
              </div>
            )}
          </div>
        )}
      </div>

      {/* Call Action Bar */}
      <div className="max-w-lg w-full mx-auto z-20 pb-2 mt-auto">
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
                <Video size={26} />
              </span>
              <span className="text-xs font-medium text-white/80">Accept</span>
            </button>
          </div>
        ) : (
          <div className="flex items-center justify-around px-3 sm:px-5 py-3 rounded-3xl bg-white/14 backdrop-blur-2xl border border-white/30 shadow-[0_16px_42px_rgba(0,0,0,0.45)]">
            <button
              type="button"
              onClick={() => controller.toggleMute()}
              className="flex flex-col items-center gap-1.5 cursor-pointer"
            >
              <span
                className={`w-11 h-11 sm:w-12 sm:h-12 rounded-full flex items-center justify-center transition ${
                  call.isMuted ? 'bg-white text-slate-900' : 'bg-white/15 hover:bg-white/25'
                }`}
              >
                {call.isMuted ? <MicOff size={20} /> : <Mic size={20} />}
              </span>
              <span className="text-[11px] text-white/80">{call.isMuted ? 'Unmute' : 'Mute'}</span>
            </button>

            <button
              type="button"
              onClick={() => controller.toggleVideo()}
              className="flex flex-col items-center gap-1.5 cursor-pointer"
            >
              <span
                className={`w-11 h-11 sm:w-12 sm:h-12 rounded-full flex items-center justify-center transition ${
                  !call.isVideoOn ? 'bg-white text-slate-900' : 'bg-white/15 hover:bg-white/25'
                }`}
              >
                {call.isVideoOn ? <Camera size={20} /> : <CameraOff size={20} />}
              </span>
              <span className="text-[11px] text-white/80">{call.isVideoOn ? 'Camera' : 'Off'}</span>
            </button>

            <button
              type="button"
              onClick={() => controller.switchCamera()}
              className="flex flex-col items-center gap-1.5 cursor-pointer"
            >
              <span className="w-11 h-11 sm:w-12 sm:h-12 rounded-full flex items-center justify-center transition bg-white/15 hover:bg-white/25">
                <SwitchCamera size={20} />
              </span>
              <span className="text-[11px] text-white/80">Flip</span>
            </button>

            <button
              type="button"
              onClick={() => controller.toggleSpeakerMute()}
              className="flex flex-col items-center gap-1.5 cursor-pointer"
            >
              <span
                className={`w-11 h-11 sm:w-12 sm:h-12 rounded-full flex items-center justify-center transition ${
                  call.isSpeakerMuted ? 'bg-white text-slate-900' : 'bg-white/15 hover:bg-white/25'
                }`}
              >
                {call.isSpeakerMuted ? <VolumeX size={20} /> : <Volume2 size={20} />}
              </span>
              <span className="text-[11px] text-white/80">Audio</span>
            </button>

            <button
              type="button"
              onClick={() => controller.endCall()}
              className="flex flex-col items-center gap-1.5 cursor-pointer"
            >
              <span className="w-12 h-12 sm:w-14 sm:h-14 rounded-full bg-red-500 hover:bg-red-600 flex items-center justify-center shadow-xl">
                <PhoneOff size={22} />
              </span>
              <span className="text-[11px] text-white/80">End</span>
            </button>
          </div>
        )}
      </div>
    </div>
  );
};
