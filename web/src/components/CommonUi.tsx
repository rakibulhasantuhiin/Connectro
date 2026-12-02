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
  const [audioErr, setAudioErr] = useState<string | null>(null);

  const src =
    mediaData.startsWith('http') || mediaData.startsWith('data:')
      ? mediaData
      : `data:audio/mp4;base64,${mediaData}`;

  const bars =
    waveform && waveform.length > 0
      ? waveform.slice(0, 28)
      : [22, 40, 62, 48, 76, 52, 34, 68, 82, 54, 42, 70, 56, 38, 60, 44, 30, 50, 66, 40];

  useEffect(() => {
    return () => {
      audioRef.current?.pause();
      audioRef.current = null;
    };
  }, []);

  const togglePlay = () => {
    setAudioErr(null);
    if (!audioRef.current) {
      const audio = new Audio(src);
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

  return (
    <div className="min-w-[205px] max-w-[260px]">
      <div className="flex items-center gap-2.5">
        <button
          type="button"
          onClick={togglePlay}
          aria-label={playing ? 'Pause voice message' : 'Play voice message'}
          className={`w-9 h-9 rounded-full flex items-center justify-center shrink-0 transition cursor-pointer ${
            isMine
              ? 'bg-white/20 hover:bg-white/30 text-white'
              : 'bg-[#1E6FFF] hover:bg-[#0B489B] text-white'
          }`}
        >
          {playing ? <Pause size={16} /> : <Play size={16} className="ml-0.5" />}
        </button>
        <div className="flex-1 flex flex-col gap-1">
          <div className="flex items-center gap-[2px] h-7">
            {bars.map((amp, idx) => {
              const frac = idx / bars.length;
              const active = frac <= progress;
              const h = Math.max(20, Math.min(100, Number(amp) || 30));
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
            className={`text-[10px] font-medium flex justify-between ${
              isMine ? 'text-white/80' : 'text-slate-500 dark:text-slate-400'
            }`}
          >
            <span>{playing ? formatDurationMs(currentMs) : formatDurationMs(durationMs)}</span>
            <span>Voice</span>
          </div>
        </div>
      </div>
      {audioErr && <p className="text-[11px] text-amber-300 mt-1">{audioErr}</p>}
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
