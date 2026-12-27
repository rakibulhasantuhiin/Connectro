import React from 'react';
import type { PostReactionType } from '../types/models';

export const ReactionBadgeIcon: React.FC<{
  type: PostReactionType;
  size?: number;
  className?: string;
}> = ({ type, size = 34, className = '' }) => {
  const uid = React.useId().replace(/[^a-zA-Z0-9_-]/g, '');

  switch (type) {
    case 'LIKE':
      return (
        <svg
          width={size}
          height={size}
          viewBox="0 0 40 40"
          fill="none"
          className={className}
          aria-hidden="true"
        >
          <defs>
            <linearGradient id={`lk_${uid}`} x1="6" y1="2" x2="34" y2="38" gradientUnits="userSpaceOnUse">
              <stop offset="0%" stopColor="#3B93FF" />
              <stop offset="55%" stopColor="#1877F2" />
              <stop offset="100%" stopColor="#0C56C9" />
            </linearGradient>
          </defs>
          <circle cx="20" cy="20" r="19" fill={`url(#lk_${uid})`} />
          <ellipse cx="14.5" cy="9.5" rx="7.5" ry="3.5" fill="#fff" fillOpacity="0.18" />
          {/* Crisp white thumbs up */}
          <rect x="10.2" y="18.2" width="4.5" height="11.2" rx="1.6" fill="#FFFFFF" />
          <path
            d="M16.4 18.8V28.4C16.4 29 16.9 29.4 17.5 29.4H25.7C27.2 29.4 28.4 28.4 28.7 26.9L30.2 20.4C30.6 18.6 29.2 16.8 27.3 16.8H22.6L23.5 12.6C23.8 11.2 23 9.7 21.6 9.3C20.9 9.1 20.2 9.4 19.9 10L16.4 17.5C16.4 17.9 16.4 18.4 16.4 18.8Z"
            fill="#FFFFFF"
          />
        </svg>
      );

    case 'LOVE':
      return (
        <svg
          width={size}
          height={size}
          viewBox="0 0 40 40"
          fill="none"
          className={className}
          aria-hidden="true"
        >
          <defs>
            <linearGradient id={`lv_${uid}`} x1="8" y1="2" x2="32" y2="38" gradientUnits="userSpaceOnUse">
              <stop offset="0%" stopColor="#FF6B86" />
              <stop offset="50%" stopColor="#F33E58" />
              <stop offset="100%" stopColor="#D11C3B" />
            </linearGradient>
          </defs>
          <circle cx="20" cy="20" r="19" fill={`url(#lv_${uid})`} />
          <ellipse cx="14.5" cy="9.5" rx="7.5" ry="3.4" fill="#fff" fillOpacity="0.2" />
          <path
            d="M20 30.2C19.6 30.2 19.2 30 18.9 29.8C13.6 25.5 9.8 21.9 9.8 17.2C9.8 13.8 12.5 11.2 15.7 11.2C17.6 11.2 19.2 12.1 20 13.5C20.8 12.1 22.4 11.2 24.3 11.2C27.5 11.2 30.2 13.8 30.2 17.2C30.2 21.9 26.4 25.5 21.1 29.8C20.8 30 20.4 30.2 20 30.2Z"
            fill="#FFFFFF"
          />
        </svg>
      );

    case 'CARE':
      return (
        <svg
          width={size}
          height={size}
          viewBox="0 0 40 40"
          fill="none"
          className={className}
          aria-hidden="true"
        >
          <defs>
            <linearGradient id={`cr_f_${uid}`} x1="10" y1="3" x2="30" y2="38" gradientUnits="userSpaceOnUse">
              <stop offset="0%" stopColor="#FFE97A" />
              <stop offset="55%" stopColor="#FFC940" />
              <stop offset="100%" stopColor="#F59E0B" />
            </linearGradient>
            <linearGradient id={`cr_h_${uid}`} x1="12" y1="20" x2="27" y2="37" gradientUnits="userSpaceOnUse">
              <stop offset="0%" stopColor="#FF5F78" />
              <stop offset="100%" stopColor="#E11D48" />
            </linearGradient>
          </defs>
          <circle cx="20" cy="19.5" r="18" fill={`url(#cr_f_${uid})`} />
          <ellipse cx="14.5" cy="9.5" rx="7" ry="3" fill="#fff" fillOpacity="0.22" />
          {/* Rosy cheeks */}
          <ellipse cx="11.5" cy="19.5" rx="3.2" ry="2" fill="#FF7B54" fillOpacity="0.32" />
          <ellipse cx="28.5" cy="19.5" rx="3.2" ry="2" fill="#FF7B54" fillOpacity="0.32" />
          {/* Soft tilted eyebrows */}
          <path d="M10.5 11.8C11.6 10.6 13.6 10.2 15.1 10.9" stroke="#7A3E10" strokeWidth="1.7" strokeLinecap="round" />
          <path d="M29.5 11.8C28.4 10.6 26.4 10.2 24.9 10.9" stroke="#7A3E10" strokeWidth="1.7" strokeLinecap="round" />
          {/* Sweet curved eyes */}
          <path d="M11.6 16.6C12.3 15.2 14.3 15.1 15.1 16.5" stroke="#3B2314" strokeWidth="2.1" strokeLinecap="round" />
          <path d="M24.9 16.5C25.7 15.1 27.7 15.2 28.4 16.6" stroke="#3B2314" strokeWidth="2.1" strokeLinecap="round" />
          {/* Gentle smile */}
          <path d="M17.2 19.6C18.3 20.9 21.7 20.9 22.8 19.6" stroke="#3B2314" strokeWidth="1.8" strokeLinecap="round" />
          {/* Hugged glossy red heart */}
          <path
            d="M19.8 38.2C19.3 38.2 18.8 38 18.5 37.7C13.8 33.8 10.7 30.8 10.7 27.1C10.7 24.1 13 21.9 15.9 21.9C17.6 21.9 19 22.7 19.8 24C20.6 22.7 22 21.9 23.7 21.9C26.6 21.9 28.9 24.1 28.9 27.1C28.9 30.8 25.8 33.8 21.1 37.7C20.8 38 20.3 38.2 19.8 38.2Z"
            fill={`url(#cr_h_${uid})`}
          />
          <ellipse cx="15.3" cy="25.5" rx="2.2" ry="1.2" transform="rotate(-25 15.3 25.5)" fill="#fff" fillOpacity="0.35" />
          {/* Hugging hands/arms */}
          <path
            d="M5.5 23.8C7.8 26.8 11.4 28.3 14.3 29C15.5 29.3 16.1 30.7 15.4 31.8C14.8 32.8 13.5 33.1 12.2 32.7C8.2 31.6 4.6 29 3 25.6C2.5 24.6 4.6 22.6 5.5 23.8Z"
            fill="#FBBF24"
            stroke="#D97706"
            strokeWidth="0.9"
          />
          <path
            d="M34.5 23.8C32.2 26.8 28.6 28.3 25.7 29C24.5 29.3 23.9 30.7 24.6 31.8C25.2 32.8 26.5 33.1 27.8 32.7C31.8 31.6 35.4 29 37 25.6C37.5 24.6 35.4 22.6 34.5 23.8Z"
            fill="#FBBF24"
            stroke="#D97706"
            strokeWidth="0.9"
          />
        </svg>
      );

    case 'HAHA':
      return (
        <svg
          width={size}
          height={size}
          viewBox="0 0 40 40"
          fill="none"
          className={className}
          aria-hidden="true"
        >
          <defs>
            <linearGradient id={`hh_${uid}`} x1="10" y1="2" x2="30" y2="38" gradientUnits="userSpaceOnUse">
              <stop offset="0%" stopColor="#FFE97A" />
              <stop offset="55%" stopColor="#FFC940" />
              <stop offset="100%" stopColor="#F59E0B" />
            </linearGradient>
          </defs>
          <circle cx="20" cy="20" r="19" fill={`url(#hh_${uid})`} />
          <ellipse cx="14.5" cy="9.5" rx="7.5" ry="3.2" fill="#fff" fillOpacity="0.24" />
          {/* Squinting > < laughing eyes */}
          <path d="M9.6 13.8L15.6 16.3L9.6 18.8" stroke="#3B2314" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" />
          <path d="M30.4 13.8L24.4 16.3L30.4 18.8" stroke="#3B2314" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" />
          {/* Wide open mouth */}
          <path
            d="M8.5 22.6C8.5 21.8 9.2 21.3 10 21.3H30C30.8 21.3 31.5 21.8 31.5 22.6C31.2 29.3 26.2 33.8 20 33.8C13.8 33.8 8.8 29.3 8.5 22.6Z"
            fill="#4A210B"
          />
          {/* Pink tongue */}
          <path
            d="M13.2 29.9C15.1 27.6 17.4 26.7 20 26.7C22.6 26.7 24.9 27.6 26.8 29.9C24.9 32.3 22.6 33.5 20 33.5C17.4 33.5 15.1 32.3 13.2 29.9Z"
            fill="#F45B7A"
          />
        </svg>
      );

    case 'WOW':
      return (
        <svg
          width={size}
          height={size}
          viewBox="0 0 40 40"
          fill="none"
          className={className}
          aria-hidden="true"
        >
          <defs>
            <linearGradient id={`ww_${uid}`} x1="10" y1="2" x2="30" y2="38" gradientUnits="userSpaceOnUse">
              <stop offset="0%" stopColor="#FFE97A" />
              <stop offset="55%" stopColor="#FFC940" />
              <stop offset="100%" stopColor="#F59E0B" />
            </linearGradient>
          </defs>
          <circle cx="20" cy="20" r="19" fill={`url(#ww_${uid})`} />
          <ellipse cx="14.5" cy="9.5" rx="7.5" ry="3.2" fill="#fff" fillOpacity="0.24" />
          {/* Raised eyebrows */}
          <path d="M9.8 11.4C11.4 9.2 14.3 9.2 15.9 10.9" stroke="#7A3E10" strokeWidth="2.1" strokeLinecap="round" />
          <path d="M24.1 10.9C25.7 9.2 28.6 9.2 30.2 11.4" stroke="#7A3E10" strokeWidth="2.1" strokeLinecap="round" />
          {/* Oval dark eyes */}
          <ellipse cx="13.4" cy="17.2" rx="2.4" ry="3.2" fill="#3B2314" />
          <ellipse cx="26.6" cy="17.2" rx="2.4" ry="3.2" fill="#3B2314" />
          {/* Tall open O mouth */}
          <ellipse cx="20" cy="27.8" rx="4.9" ry="6.4" fill="#4A210B" />
          <ellipse cx="20" cy="31.5" rx="3.1" ry="1.8" fill="#8C3F28" fillOpacity="0.45" />
        </svg>
      );

    case 'SAD':
      return (
        <svg
          width={size}
          height={size}
          viewBox="0 0 40 40"
          fill="none"
          className={className}
          aria-hidden="true"
        >
          <defs>
            <linearGradient id={`sd_${uid}`} x1="10" y1="2" x2="30" y2="38" gradientUnits="userSpaceOnUse">
              <stop offset="0%" stopColor="#FFE97A" />
              <stop offset="55%" stopColor="#FFC940" />
              <stop offset="100%" stopColor="#F59E0B" />
            </linearGradient>
            <linearGradient id={`sd_t_${uid}`} x1="9" y1="22" x2="12" y2="35" gradientUnits="userSpaceOnUse">
              <stop offset="0%" stopColor="#6CD4FF" />
              <stop offset="100%" stopColor="#1877F2" />
            </linearGradient>
          </defs>
          <circle cx="20" cy="20" r="19" fill={`url(#sd_${uid})`} />
          <ellipse cx="14.5" cy="9.5" rx="7.5" ry="3.2" fill="#fff" fillOpacity="0.22" />
          {/* Drooping eyebrows */}
          <path d="M9.8 14.8C11.4 13.4 13.8 12.8 15.8 12.4" stroke="#7A3E10" strokeWidth="2.1" strokeLinecap="round" />
          <path d="M30.2 14.8C28.6 13.4 26.2 12.8 24.2 12.4" stroke="#7A3E10" strokeWidth="2.1" strokeLinecap="round" />
          {/* Dark eyes */}
          <circle cx="13.5" cy="19.2" r="2.6" fill="#3B2314" />
          <circle cx="26.5" cy="19.2" r="2.6" fill="#3B2314" />
          {/* Sad frown */}
          <path d="M14.2 29.8C16.1 26.4 23.9 26.4 25.8 29.8" stroke="#4A210B" strokeWidth="2.3" strokeLinecap="round" />
          {/* Glossy blue teardrop */}
          <path
            d="M11 22.8C11 22.8 7.5 27.6 7.5 30.2C7.5 32.3 9.1 33.8 11 33.8C12.9 33.8 14.5 32.3 14.5 30.2C14.5 27.6 11 22.8 11 22.8Z"
            fill={`url(#sd_t_${uid})`}
          />
          <ellipse cx="9.8" cy="29.4" rx="1" ry="1.8" transform="rotate(-15 9.8 29.4)" fill="#FFFFFF" fillOpacity="0.55" />
        </svg>
      );

    case 'ANGRY':
      return (
        <svg
          width={size}
          height={size}
          viewBox="0 0 40 40"
          fill="none"
          className={className}
          aria-hidden="true"
        >
          <defs>
            <linearGradient id={`ag_${uid}`} x1="20" y1="1" x2="20" y2="39" gradientUnits="userSpaceOnUse">
              <stop offset="0%" stopColor="#F04724" />
              <stop offset="45%" stopColor="#FF7A33" />
              <stop offset="100%" stopColor="#FFCB57" />
            </linearGradient>
          </defs>
          <circle cx="20" cy="20" r="19" fill={`url(#ag_${uid})`} />
          <ellipse cx="14.5" cy="9" rx="7.5" ry="3.2" fill="#fff" fillOpacity="0.16" />
          {/* Angled furrowed eyebrows */}
          <path d="M9.6 16.4L17 19.6" stroke="#3B180B" strokeWidth="2.6" strokeLinecap="round" />
          <path d="M30.4 16.4L23 19.6" stroke="#3B180B" strokeWidth="2.6" strokeLinecap="round" />
          {/* Narrow dark eyes under brows */}
          <ellipse cx="13.5" cy="21.6" rx="2.4" ry="2.2" fill="#3B180B" />
          <ellipse cx="26.5" cy="21.6" rx="2.4" ry="2.2" fill="#3B180B" />
          {/* Scowl mouth */}
          <path
            d="M14.2 30.8C14.8 28.4 17.2 27.6 20 27.6C22.8 27.6 25.2 28.4 25.8 30.8C25.2 31.6 14.8 31.6 14.2 30.8Z"
            fill="#4A1E0C"
          />
        </svg>
      );
  }
};

/** Overlapping mini glossy reaction badge cluster matching Facebook-style right-side badges */
export const ReactionBadgeStack: React.FC<{
  types: PostReactionType[];
  size?: number;
  ringClassName?: string;
}> = ({ types, size = 19, ringClassName = 'ring-white dark:ring-[#152036]' }) => {
  const display = types.length > 0 ? types.slice(0, 3) : (['LIKE'] as PostReactionType[]);
  return (
    <span className="inline-flex items-center -space-x-1">
      {display.map((t, i) => (
        <span
          key={t}
          style={{ zIndex: display.length - i }}
          className={`inline-flex rounded-full ring-[1.5px] ${ringClassName} shadow-sm`}
        >
          <ReactionBadgeIcon type={t} size={size} />
        </span>
      ))}
    </span>
  );
};
