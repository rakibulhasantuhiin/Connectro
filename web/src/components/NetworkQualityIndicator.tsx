import React from 'react';
import type { NetworkQualityLevel, NetworkQualityStats } from '../services/webCallManager';

const LEVEL_CONFIG: Record<
  NetworkQualityLevel,
  { bars: number; label: string; colorClass: string; textClass: string; pulse?: boolean }
> = {
  EXCELLENT: {
    bars: 4,
    label: 'Excellent',
    colorClass: 'bg-[#22C55E]',
    textClass: 'text-[#86EFAC]'
  },
  GOOD: {
    bars: 3,
    label: 'Good',
    colorClass: 'bg-[#66E8D6]',
    textClass: 'text-[#66E8D6]'
  },
  FAIR: {
    bars: 2,
    label: 'Fair',
    colorClass: 'bg-[#F59E0B]',
    textClass: 'text-[#FCD34D]'
  },
  POOR: {
    bars: 1,
    label: 'Poor',
    colorClass: 'bg-[#EF4444]',
    textClass: 'text-[#FCA5A5]',
    pulse: true
  }
};

export const NetworkQualityIndicator: React.FC<{
  quality: NetworkQualityStats | null | undefined;
  compact?: boolean;
}> = ({ quality, compact = false }) => {
  if (!quality) return null;

  const cfg = LEVEL_CONFIG[quality.level];
  const rttText = quality.rttMs !== null ? `${quality.rttMs}ms` : null;
  const lossText =
    quality.packetLossPct !== null
      ? `${quality.packetLossPct < 0.1 ? '0' : quality.packetLossPct.toFixed(1)}% loss`
      : null;

  const tooltipParts = [`Connection: ${cfg.label}`];
  if (rttText) tooltipParts.push(`Latency: ${rttText}`);
  if (lossText) tooltipParts.push(`Packet loss: ${lossText}`);
  tooltipParts.push(quality.usingRelay ? 'Route: Relay (TURN)' : 'Route: Direct');
  const titleText = tooltipParts.join(' • ');

  const barHeights = compact ? ['h-1.5', 'h-2', 'h-2.5', 'h-3'] : ['h-1.5', 'h-2.5', 'h-3', 'h-3.5'];

  if (compact) {
    return (
      <span
        title={titleText}
        aria-label={titleText}
        data-testid="network-quality-indicator"
        className={`inline-flex items-center gap-1 px-1.5 py-0.5 rounded-full bg-white/12 border border-white/20 backdrop-blur-md text-[10px] font-semibold shrink-0 ${cfg.textClass}`}
      >
        <span className="inline-flex items-end gap-[2px]" aria-hidden="true">
          {barHeights.map((hClass, idx) => {
            const active = idx < cfg.bars;
            return (
              <span
                key={idx}
                className={`w-[2.5px] rounded-full transition-colors ${hClass} ${
                  active ? `${cfg.colorClass} ${cfg.pulse ? 'animate-pulse' : ''}` : 'bg-white/25'
                }`}
              />
            );
          })}
        </span>
        <span>{rttText ?? cfg.label}</span>
      </span>
    );
  }

  return (
    <div
      title={titleText}
      aria-label={titleText}
      data-testid="network-quality-indicator"
      className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-white/14 backdrop-blur-2xl border border-white/28 shadow-lg text-[11px] font-semibold text-white/90"
    >
      <span className="inline-flex items-end gap-[2.5px]" aria-hidden="true">
        {barHeights.map((hClass, idx) => {
          const active = idx < cfg.bars;
          return (
            <span
              key={idx}
              className={`w-[3px] rounded-full transition-colors ${hClass} ${
                active ? `${cfg.colorClass} ${cfg.pulse ? 'animate-pulse' : ''}` : 'bg-white/25'
              }`}
            />
          );
        })}
      </span>
      <span className={cfg.textClass}>{cfg.label}</span>
      {rttText && <span className="text-white/75">• {rttText}</span>}
      {quality.packetLossPct !== null && (quality.packetLossPct >= 0.1 || !rttText) && (
        <span className="text-white/75">• {lossText}</span>
      )}
    </div>
  );
};
