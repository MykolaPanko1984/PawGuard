import React, { useEffect } from 'react';
import { ExternalLink, Info, User, X } from 'lucide-react';
import { PwaStrings } from '../i18n/strings';
import { APP_VERSION, DEFAULT_AUTHOR_PROFILE_URL } from '../utils/authorSignature';

export interface AboutAppCardProps {
  strings: PwaStrings;
  version?: string;
  profileUrl?: string;
}

export const AboutAppCard: React.FC<AboutAppCardProps> = ({
  strings,
  version = APP_VERSION,
  profileUrl = DEFAULT_AUTHOR_PROFILE_URL
}) => {
  const cleanUrl = profileUrl.trim();
  return (
    <section
      data-testid="about_app_section"
      className="rounded-2xl border border-border bg-surface p-4 shadow-sm"
    >
      <div className="flex items-start gap-3">
        <img
          src="/icon-192.png"
          alt="PawGuard"
          className="h-11 w-11 shrink-0 rounded-xl border border-border/70 shadow-sm"
        />
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="flex items-center gap-1.5 font-display text-sm font-bold text-fg">
              <Info className="h-4 w-4 text-primary" aria-hidden="true" />
              <span>{strings.aboutAppTitle}</span>
            </h2>
            <span
              data-testid="about_app_version"
              className="rounded-full bg-primary-container px-2.5 py-0.5 text-[11px] font-bold text-primary"
            >
              {strings.aboutVersionLabel} v{version}
            </span>
          </div>
          <p className="mt-2 text-xs leading-relaxed text-muted-fg">
            {strings.aboutAppDescription}
          </p>
        </div>
      </div>

      <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-border pt-3">
        <div className="flex items-center gap-2 text-xs">
          <User className="h-3.5 w-3.5 text-primary" aria-hidden="true" />
          <span className="text-muted-fg">{strings.aboutAuthorLabel}:</span>
          <span className="font-semibold text-fg">{strings.aboutAuthorName}</span>
        </div>

        {cleanUrl && (
          <a
            href={cleanUrl}
            target="_blank"
            rel="noopener noreferrer"
            data-testid="about_app_linkedin_link"
            className="inline-flex min-h-[36px] items-center gap-1.5 rounded-xl border border-primary/25 bg-primary-container/60 px-3 text-xs font-semibold text-primary transition hover:bg-primary-container"
          >
            <span>{strings.aboutLinkedInCta}</span>
            <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
          </a>
        )}
      </div>
    </section>
  );
};

export interface AboutAppModalProps {
  open: boolean;
  onClose: () => void;
  strings: PwaStrings;
  version?: string;
  profileUrl?: string;
}

export const AboutAppModal: React.FC<AboutAppModalProps> = ({
  open,
  onClose,
  strings,
  version = APP_VERSION,
  profileUrl = DEFAULT_AUTHOR_PROFILE_URL
}) => {
  useEffect(() => {
    if (!open) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        onClose();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, onClose]);

  if (!open) return null;

  const cleanUrl = profileUrl.trim();

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="about-pawguard-modal-title"
      data-testid="about_app_modal"
      className="fixed inset-0 z-[1100] flex items-center justify-center bg-black/55 p-4 backdrop-blur-sm"
      onClick={onClose}
    >
      <div
        className="w-full max-w-md rounded-3xl border border-border bg-surface p-5 shadow-2xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-3">
          <div className="flex items-center gap-3">
            <img
              src="/icon-192.png"
              alt="PawGuard"
              className="h-14 w-14 rounded-2xl border-2 border-primary-container shadow-md"
            />
            <div>
              <h2
                id="about-pawguard-modal-title"
                className="font-display text-lg font-extrabold tracking-tight text-fg"
              >
                {strings.aboutAppTitle}
              </h2>
              <span
                data-testid="about_modal_version"
                className="mt-1 inline-flex rounded-full bg-primary-container px-2.5 py-0.5 text-[11px] font-bold text-primary"
              >
                {strings.aboutVersionLabel} v{version}
              </span>
            </div>
          </div>

          <button
            type="button"
            onClick={onClose}
            aria-label={strings.aboutCloseAction}
            data-testid="about_modal_close_icon"
            className="flex h-10 w-10 items-center justify-center rounded-full text-muted-fg transition hover:bg-surface-variant hover:text-fg"
          >
            <X className="h-5 w-5" aria-hidden="true" />
          </button>
        </div>

        <p className="mt-4 text-sm leading-relaxed text-muted-fg">
          {strings.aboutAppDescription}
        </p>

        <div className="mt-4 rounded-2xl border border-border bg-bg p-3.5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <p className="text-[11px] font-semibold uppercase tracking-wide text-muted-fg">
                {strings.aboutAuthorLabel}
              </p>
              <p className="mt-0.5 font-display text-sm font-bold text-fg">
                {strings.aboutAuthorName}
              </p>
            </div>

            {cleanUrl && (
              <a
                href={cleanUrl}
                target="_blank"
                rel="noopener noreferrer"
                data-testid="about_modal_linkedin_link"
                className="inline-flex min-h-[40px] items-center gap-1.5 rounded-xl bg-primary px-3.5 text-xs font-semibold text-on-primary shadow-sm transition hover:opacity-95"
              >
                <span>{strings.aboutLinkedInCta}</span>
                <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
              </a>
            )}
          </div>
        </div>

        <div className="mt-4 flex items-center justify-between gap-3">
          <span className="text-xs text-muted-fg">
            © {new Date().getFullYear()} {strings.appName}
          </span>
          <button
            type="button"
            onClick={onClose}
            data-testid="about_modal_close_button"
            className="min-h-[44px] rounded-xl border border-border bg-surface-variant px-4 text-xs font-bold text-fg transition hover:bg-border/60"
          >
            {strings.aboutCloseAction}
          </button>
        </div>
      </div>
    </div>
  );
};
