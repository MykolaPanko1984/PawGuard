import React from 'react';
import { AnimalSex } from '../types/models';

/**
 * Crisp inline SVG gender symbols (♂ / ♀) used instead of raw Unicode glyphs,
 * which render with a dropped baseline in iOS Safari's Apple Symbols fallback font.
 */
export const SexSymbolIcon: React.FC<{
  sex: AnimalSex;
  className?: string;
}> = ({ sex, className = 'h-3 w-3 shrink-0' }) => {
  if (sex === 'FEMALE') {
    return (
      <svg
        viewBox="0 0 16 16"
        fill="none"
        stroke="currentColor"
        strokeWidth={1.9}
        strokeLinecap="round"
        strokeLinejoin="round"
        aria-hidden="true"
        data-testid="sex_icon_female"
        className={className}
      >
        <circle cx="8" cy="5.5" r="3.6" />
        <path d="M8 9.1V14.4" />
        <path d="M5.6 12.1H10.4" />
      </svg>
    );
  }

  if (sex === 'MALE') {
    return (
      <svg
        viewBox="0 0 16 16"
        fill="none"
        stroke="currentColor"
        strokeWidth={1.9}
        strokeLinecap="round"
        strokeLinejoin="round"
        aria-hidden="true"
        data-testid="sex_icon_male"
        className={className}
      >
        <circle cx="6.5" cy="9.5" r="3.6" />
        <path d="M9.1 6.9L13.5 2.5" />
        <path d="M10.1 2.5H13.5V5.9" />
      </svg>
    );
  }

  return null;
};
