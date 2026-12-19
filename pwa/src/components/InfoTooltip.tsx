import React, { useEffect, useId, useRef, useState } from 'react';

export interface InfoTooltipProps {
  text: string;
  triggerLabel: string;
  triggerTestId?: string;
  tooltipTestId?: string;
  children: React.ReactNode;
  align?: 'left' | 'right' | 'center';
  className?: string;
  stopPropagation?: boolean;
}

/**
 * Accessible tooltip that opens on hover/focus (desktop) AND click/tap (mobile/touch),
 * closes on Escape or outside pointer press, and exposes role="tooltip" for E2E & a11y.
 */
export const InfoTooltip: React.FC<InfoTooltipProps> = ({
  text,
  triggerLabel,
  triggerTestId,
  tooltipTestId,
  children,
  align = 'center',
  className = '',
  stopPropagation = false
}) => {
  const [open, setOpen] = useState(false);
  const [pinned, setPinned] = useState(false);
  const rootRef = useRef<HTMLSpanElement | null>(null);
  const tooltipId = useId();

  useEffect(() => {
    if (!open) return;
    const onPointerDown = (e: MouseEvent | TouchEvent) => {
      if (rootRef.current && !rootRef.current.contains(e.target as Node)) {
        setOpen(false);
        setPinned(false);
      }
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setOpen(false);
        setPinned(false);
      }
    };
    document.addEventListener('mousedown', onPointerDown);
    document.addEventListener('touchstart', onPointerDown, { passive: true });
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('mousedown', onPointerDown);
      document.removeEventListener('touchstart', onPointerDown);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [open]);

  const alignClasses =
    align === 'left'
      ? 'left-0'
      : align === 'right'
        ? 'right-0'
        : 'left-1/2 -translate-x-1/2';

  return (
    <span
      ref={rootRef}
      className={`relative inline-flex items-center ${className}`}
      onMouseEnter={() => setOpen(true)}
      onMouseLeave={() => {
        if (!pinned) setOpen(false);
      }}
    >
      <button
        type="button"
        data-testid={triggerTestId}
        aria-label={triggerLabel}
        aria-describedby={open ? tooltipId : undefined}
        aria-expanded={open}
        onClick={(e) => {
          if (stopPropagation) e.stopPropagation();
          setPinned((prev) => {
            const next = !prev;
            setOpen(next);
            return next;
          });
        }}
        onFocus={() => setOpen(true)}
        onBlur={(e) => {
          if (!pinned && !rootRef.current?.contains(e.relatedTarget as Node | null)) {
            setOpen(false);
          }
        }}
        className="inline-flex min-h-[36px] min-w-[36px] items-center justify-center rounded-full focus:outline-none focus:ring-2 focus:ring-primary/50"
      >
        {children}
      </button>

      {open && (
        <span
          id={tooltipId}
          role="tooltip"
          data-testid={tooltipTestId}
          onClick={(e) => {
            if (stopPropagation) e.stopPropagation();
          }}
          className={`absolute bottom-full z-[1150] mb-2 w-60 max-w-[80vw] rounded-xl border border-border bg-fg px-3 py-2 text-left text-[11px] font-medium leading-snug text-bg shadow-xl ${alignClasses}`}
        >
          {text}
        </span>
      )}
    </span>
  );
};
