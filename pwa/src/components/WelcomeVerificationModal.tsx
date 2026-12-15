import React, { useEffect } from 'react';
import { CheckCircle2, Clock, Loader2, Mail, ShieldCheck, X } from 'lucide-react';
import { PwaStrings } from '../i18n/strings';
import {
  ADMIN_VERIFICATION_EMAIL,
  WelcomeVerificationModalState
} from '../firebase/welcomeEmail';

export interface WelcomeVerificationModalProps {
  state: WelcomeVerificationModalState;
  onDismiss: () => void;
  strings: PwaStrings;
}

function renderInterpolatedBody(template: string, email: string): React.ReactNode {
  const placeholder = '{email}';
  if (!email || !template.includes(placeholder)) {
    return template.replace(placeholder, email || '');
  }
  const [before, after] = template.split(placeholder);
  return (
    <>
      {before}
      <span className="font-semibold text-fg">{email}</span>
      {after}
    </>
  );
}

export const WelcomeVerificationModal: React.FC<WelcomeVerificationModalProps> = ({
  state,
  onDismiss,
  strings
}) => {
  useEffect(() => {
    if (!state.visible) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        onDismiss();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [state.visible, onDismiss]);

  if (!state.visible) return null;

  const isAwaitingConfirmation =
    state.requiresEmailConfirmation || state.dispatchStatus === 'awaiting_email_confirmation';

  const bodyTemplate = isAwaitingConfirmation
    ? strings.welcomeVerificationBodyUnverified
    : strings.welcomeVerificationBodyVerified;

  const renderStatusPill = () => {
    switch (state.dispatchStatus) {
      case 'sending':
        return (
          <div
            data-testid="welcome_verification_status_pill"
            className="inline-flex items-center gap-2 rounded-full border border-primary/25 bg-primary-container/70 px-3 py-1.5 text-xs font-semibold text-primary"
          >
            <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
            <span>{strings.welcomeVerificationStatusSending}</span>
          </div>
        );
      case 'sent':
        return (
          <div
            data-testid="welcome_verification_status_pill"
            className="inline-flex items-center gap-2 rounded-full border border-primary/30 bg-primary-container px-3 py-1.5 text-xs font-semibold text-primary"
          >
            <CheckCircle2 className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            <span>{strings.welcomeVerificationStatusSent}</span>
          </div>
        );
      case 'awaiting_email_confirmation':
        return (
          <div
            data-testid="welcome_verification_status_pill"
            className="inline-flex items-center gap-2 rounded-full border border-amber-500/35 bg-amber-500/10 px-3 py-1.5 text-xs font-semibold text-amber-800 dark:text-amber-300"
          >
            <Clock className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            <span>{strings.welcomeVerificationStatusConfirmFirst}</span>
          </div>
        );
      case 'fallback':
        return (
          <div
            data-testid="welcome_verification_status_pill"
            className="inline-flex items-center gap-2 rounded-full border border-amber-500/35 bg-amber-500/10 px-3 py-1.5 text-xs font-semibold text-amber-800 dark:text-amber-300"
          >
            <Mail className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            <span>{strings.welcomeVerificationStatusFallback}</span>
          </div>
        );
      default:
        return null;
    }
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="welcome-verification-modal-title"
      data-testid="welcome_verification_modal"
      className="fixed inset-0 z-[1150] flex items-center justify-center bg-black/55 p-4 backdrop-blur-sm"
      onClick={onDismiss}
    >
      <div
        className="w-full max-w-md rounded-3xl border border-border bg-surface p-5 shadow-2xl sm:p-6"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="flex items-start justify-between gap-3">
          <div className="flex items-center gap-3">
            <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-2xl bg-primary-container text-primary shadow-sm">
              <ShieldCheck className="h-6 w-6" aria-hidden="true" />
            </div>
            <h2
              id="welcome-verification-modal-title"
              className="font-display text-lg font-extrabold leading-snug tracking-tight text-fg"
            >
              {strings.welcomeVerificationTitle}
            </h2>
          </div>

          <button
            type="button"
            onClick={onDismiss}
            aria-label={strings.welcomeVerificationDismissCta}
            data-testid="welcome_verification_close_icon"
            className="flex h-12 w-12 shrink-0 items-center justify-center rounded-full text-muted-fg transition hover:bg-surface-variant hover:text-fg"
          >
            <X className="h-5 w-5" aria-hidden="true" />
          </button>
        </div>

        {/* Status pill */}
        <div className="mt-3.5 flex flex-wrap items-center gap-2">
          {renderStatusPill()}
        </div>

        {/* Recipient email highlight chip */}
        {state.recipientEmail && (
          <div className="mt-3.5 flex items-center gap-2 rounded-2xl border border-border bg-bg px-3.5 py-2.5 text-xs">
            <Mail className="h-4 w-4 shrink-0 text-primary" aria-hidden="true" />
            <span className="truncate font-semibold text-fg" data-testid="welcome_verification_email">
              {state.recipientEmail}
            </span>
          </div>
        )}

        {/* Main reassuring body */}
        <p className="mt-3.5 text-sm leading-relaxed text-muted-fg">
          {renderInterpolatedBody(bodyTemplate, state.recipientEmail)}
        </p>

        {/* Helper hint & direct reply address */}
        <div className="mt-4 rounded-2xl border border-border/80 bg-surface-variant/60 p-3.5 text-xs leading-relaxed text-muted-fg">
          <p>{strings.welcomeVerificationHelperHint}</p>
          <a
            href={`mailto:${ADMIN_VERIFICATION_EMAIL}`}
            className="mt-1.5 inline-flex items-center gap-1.5 font-semibold text-primary underline decoration-primary/40 underline-offset-2 hover:decoration-primary"
          >
            <Mail className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{ADMIN_VERIFICATION_EMAIL}</span>
          </a>
        </div>

        {/* Primary CTA */}
        <div className="mt-5">
          <button
            type="button"
            onClick={onDismiss}
            data-testid="welcome_verification_dismiss_button"
            className="flex min-h-[48px] w-full items-center justify-center rounded-2xl bg-primary px-5 text-sm font-bold text-on-primary shadow-sm transition hover:opacity-95 active:scale-[0.99]"
          >
            {strings.welcomeVerificationDismissCta}
          </button>
        </div>
      </div>
    </div>
  );
};
