import React, { useEffect, useRef, useState } from 'react';
import { BadgeCheck, Pause, Play, Loader2, AlertCircle } from 'lucide-react';
import { formatDurationMs } from '../types/models';

export const VerifiedBadge: React.FC<{ size?: number; className?: string }> = ({
  size = 16,
  className = ''
}) => (
  <BadgeCheck
    size={size}
    className={`inline-block shrink-0 text-[#1D9BF0] fill-[#1D9BF0]/15 ${className}`}
    aria-label="Verified account"
  />
);

export const NameWithBadge: React.FC<{
  name: string;
  verified?: boolean;
  className?: string;
  badgeSize?: number;
  singleLine?: boolean;
}> = ({ name, verified, className = '', badgeSize = 15, singleLine = false }) =>
  singleLine ? (
    <span className={`inline-flex items-center gap-1 max-w-full min-w-0 leading-snug ${className}`}>
      <span className="truncate">{name || 'Connectro User'}</span>
      {verified && <VerifiedBadge size={badgeSize} className="shrink-0" />}
    </span>
  ) : (
    <span className={`min-w-0 break-words leading-snug ${className}`}>
      <span>{name || 'Connectro User'}</span>
      {verified && (
        <VerifiedBadge
          size={badgeSize}
          className="inline-block ml-1 align-text-bottom"
        />
      )}
    </span>
  );

export const AvatarView: React.FC<{
  avatarData?: string;
  displayName?: string;
  size?: 'xs' | 'sm' | 'md' | 'lg' | 'xl';
  isOnline?: boolean;
  hasStoryRing?: boolean;
  onClick?: () => void;
}> = ({
  avatarData = '',
  displayName = 'User',
  size = 'md',
  isOnline = false,
  hasStoryRing = false,
  onClick
}) => {
  const sizeClasses: Record<string, string> = {
    xs: 'w-7 h-7 text-xs',
    sm: 'w-9 h-9 text-xs',
    md: 'w-12 h-12 text-sm',
    lg: 'w-16 h-16 text-xl',
    xl: 'w-24 h-24 text-2xl'
  };
  const dotSizes: Record<string, string> = {
    xs: 'w-2 h-2 border',
    sm: 'w-2.5 h-2.5 border-2',
    md: 'w-3 h-3 border-2',
    lg: 'w-4 h-4 border-2',
    xl: 'w-5 h-5 border-2'
  };

  const initials = (displayName || 'U')
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((p) => p[0]?.toUpperCase() || '')
    .join('') || 'U';

  const imgSrc =
    avatarData && (avatarData.startsWith('http') || avatarData.startsWith('data:'))
      ? avatarData
      : avatarData
      ? `data:image/jpeg;base64,${avatarData}`
      : '';

  const content = (
    <div className="relative inline-flex shrink-0">
      <div
        className={`rounded-full ${hasStoryRing ? 'p-[2.5px] connectro-ring' : ''}`}
      >
        <div
          className={`${sizeClasses[size]} rounded-full overflow-hidden flex items-center justify-center font-bold text-white connectro-gradient ${
            hasStoryRing ? 'ring-2 ring-white dark:ring-[#121A2B]' : ''
          }`}
        >
          {imgSrc ? (
            <img
              src={imgSrc}
              alt={displayName}
              className="w-full h-full object-cover"
              loading="lazy"
            />
          ) : (
            <span>{initials}</span>
          )}
        </div>
      </div>
      {isOnline && (
        <span
          className={`absolute bottom-0 right-0 ${dotSizes[size]} rounded-full bg-[#22C55E] border-white dark:border-[#121A2B]`}
          title="Online"
        />
      )}
    </div>
  );

  if (onClick) {
    return (
      <button
        type="button"
        onClick={onClick}
        className="inline-flex focus:outline-none hover:opacity-90 transition cursor-pointer"
      >
        {content}
      </button>
    );
  }
  return content;
};

const VOICE_SPEEDS = [1, 1.5, 2] as const;

export const AudioWaveformPlayer: React.FC<{
  mediaData: string;
  durationMs: number;
  waveform: number[];
  isMine: boolean;
}> = ({ mediaData, durationMs, waveform, isMine }) => {
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const [playing, setPlaying] = useState(false);
  const [progress, setProgress] = useState(0);
  const [currentMs, setCurrentMs] = useState(0);
  const [speedIdx, setSpeedIdx] = useState(0);
  const [audioErr, setAudioErr] = useState<string | null>(null);
  const speed = VOICE_SPEEDS[speedIdx];

  const src =
    mediaData.startsWith('http') || mediaData.startsWith('data:')
      ? mediaData
      : `data:audio/mp4;base64,${mediaData}`;

  const bars =
    waveform && waveform.length > 0
      ? waveform.slice(0, 24)
      : [24, 42, 66, 48, 78, 52, 34, 68, 84, 54, 42, 72, 56, 38, 62, 44, 30, 50, 68, 40];

  useEffect(() => {
    return () => {
      audioRef.current?.pause();
      audioRef.current = null;
    };
  }, []);

  useEffect(() => {
    if (audioRef.current) {
      audioRef.current.playbackRate = speed;
    }
  }, [speed]);

  const togglePlay = (e: React.MouseEvent) => {
    e.stopPropagation();
    setAudioErr(null);
    if (!audioRef.current) {
      const audio = new Audio(src);
      audio.playbackRate = speed;
      audioRef.current = audio;
      audio.ontimeupdate = () => {
        const dur = audio.duration && isFinite(audio.duration) ? audio.duration * 1000 : durationMs || 1;
        const cur = audio.currentTime * 1000;
        setCurrentMs(cur);
        setProgress(Math.min(1, cur / Math.max(1, dur)));
      };
      audio.onended = () => {
        setPlaying(false);
        setProgress(0);
        setCurrentMs(0);
      };
      audio.onerror = () => {
        setPlaying(false);
        setAudioErr('Audio format unsupported in this browser');
      };
    } else {
      audioRef.current.playbackRate = speed;
    }

    if (playing) {
      audioRef.current.pause();
      setPlaying(false);
    } else {
      audioRef.current
        .play()
        .then(() => setPlaying(true))
        .catch(() => {
          setPlaying(false);
          setAudioErr('Unable to play audio');
        });
    }
  };

  const cycleSpeed = (e: React.MouseEvent) => {
    e.stopPropagation();
    const nextIdx = (speedIdx + 1) % VOICE_SPEEDS.length;
    setSpeedIdx(nextIdx);
    if (audioRef.current) {
      audioRef.current.playbackRate = VOICE_SPEEDS[nextIdx];
    }
  };

  const speedLabel = speed === 1.5 ? '1.5x' : `${speed}x`;

  return (
    <div className="min-w-[178px] max-w-[228px]">
      <div className="flex items-center gap-2">
        <button
          type="button"
          onClick={togglePlay}
          aria-label={playing ? 'Pause voice message' : 'Play voice message'}
          className={`w-[30px] h-[30px] rounded-full flex items-center justify-center shrink-0 transition active:scale-90 cursor-pointer ${
            isMine
              ? 'bg-white/22 hover:bg-white/32 text-white'
              : 'bg-[#1E6FFF] hover:bg-[#0B489B] text-white'
          }`}
        >
          {playing ? <Pause size={14} /> : <Play size={14} className="ml-0.5" />}
        </button>

        <div className="flex-1 flex flex-col gap-0.5 min-w-0">
          <div className="flex items-center gap-[2px] h-[18px]">
            {bars.map((amp, idx) => {
              const frac = idx / bars.length;
              const active = frac <= progress;
              const h = Math.max(22, Math.min(100, Number(amp) || 30));
              return (
                <div
                  key={idx}
                  style={{ height: `${h}%` }}
                  className={`flex-1 rounded-full transition-colors ${
                    active
                      ? isMine
                        ? 'bg-white'
                        : 'bg-[#1E6FFF]'
                      : isMine
                      ? 'bg-white/35'
                      : 'bg-slate-400/40 dark:bg-slate-500/45'
                  }`}
                />
              );
            })}
          </div>
          <div
            className={`text-[10px] font-medium flex items-center justify-between leading-none ${
              isMine ? 'text-white/85' : 'text-slate-500 dark:text-slate-400'
            }`}
          >
            <span>{playing ? formatDurationMs(currentMs) : formatDurationMs(durationMs)}</span>
            <button
              type="button"
              onClick={cycleSpeed}
              aria-label={`Playback speed ${speedLabel}. Tap to change.`}
              title="Toggle playback speed (1x, 1.5x, 2x)"
              className={`h-[18px] px-1.5 rounded-full text-[9.5px] font-bold transition active:scale-90 cursor-pointer ${
                isMine
                  ? 'bg-white/22 hover:bg-white/35 text-white'
                  : 'bg-[#1E6FFF]/12 hover:bg-[#1E6FFF]/22 text-[#1E6FFF]'
              }`}
            >
              {speedLabel}
            </button>
          </div>
        </div>
      </div>
      {audioErr && <p className="text-[10px] text-amber-300 mt-1">{audioErr}</p>}
    </div>
  );
};

export const LoadingSpinner: React.FC<{ label?: string }> = ({ label = 'Loading...' }) => (
  <div className="flex flex-col items-center justify-center p-8 gap-3 text-slate-500 dark:text-slate-400">
    <Loader2 className="animate-spin text-[#1E6FFF]" size={28} />
    <span className="text-sm font-medium">{label}</span>
  </div>
);

export const ErrorAlert: React.FC<{ message: string; onDismiss?: () => void }> = ({
  message,
  onDismiss
}) => (
  <div className="flex items-start gap-2.5 px-3.5 py-2.5 rounded-xl bg-red-500/12 border border-red-500/30 text-red-600 dark:text-red-300 text-xs sm:text-sm">
    <AlertCircle size={16} className="shrink-0 mt-0.5" />
    <span className="flex-1">{message}</span>
    {onDismiss && (
      <button
        type="button"
        onClick={onDismiss}
        className="text-xs font-semibold underline cursor-pointer"
      >
        Close
      </button>
    )}
  </div>
);
