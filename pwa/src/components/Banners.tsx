import React, { useState } from 'react';
import {
  AlertTriangle,
  CloudUpload,
  Hourglass,
  RefreshCw,
  Share,
  ShieldCheck,
  Smartphone,
  X
} from 'lucide-react';
import { PwaStrings } from '../i18n/strings';
import { UserStatus } from '../types/models';
import {
  dismissInstallBanner,
  isInstallBannerDismissed,
  isIosSafariNotInstalled
} from '../utils/ios';

export const UpdatePromptBanner: React.FC<{
  needRefresh: boolean;
  onReload: () => void;
  strings: PwaStrings;
}> = ({ needRefresh, onReload, strings }) => {
  if (!needRefresh) return null;
  return (
    <div
      role="status"
      data-testid="pwa_update_banner"
      className="flex items-center justify-between gap-3 bg-primary px-4 py-2.5 text-on-primary shadow-sm"
    >
      <div className="flex items-center gap-2 text-sm font-medium">
        <RefreshCw className="h-4 w-4 shrink-0" aria-hidden="true" />
        <span>{strings.updateAvailableTitle}</span>
      </div>
      <button
        type="button"
        onClick={onReload}
        data-testid="pwa_update_reload_button"
        className="min-h-[40px] shrink-0 rounded-full bg-white/20 px-3.5 py-1.5 text-xs font-semibold text-on-primary backdrop-blur hover:bg-white/30 active:scale-[0.98]"
      >
        {strings.updateAvailableAction}
      </button>
    </div>
  );
};

export const PendingWritesWarningBanner: React.FC<{
  hasPendingWrites: boolean;
  isOnline: boolean;
  strings: PwaStrings;
}> = ({ hasPendingWrites, isOnline, strings }) => {
  if (!hasPendingWrites) return null;
  return (
    <div
      role="alert"
      data-testid="pending_writes_warning_banner"
      className="flex items-start gap-2.5 border-b border-amber-500/30 bg-amber-500/15 px-4 py-2.5 text-xs text-fg"
    >
      <CloudUpload
        className="mt-0.5 h-4 w-4 shrink-0 text-amber-700 dark:text-amber-300"
        aria-hidden="true"
      />
      <div className="min-w-0 flex-1">
        <p className="font-semibold text-amber-900 dark:text-amber-200">
          {strings.pendingWritesWarningTitle} {!isOnline ? `(${strings.syncOffline})` : ''}
        </p>
        <p className="mt-0.5 text-muted-fg">{strings.pendingWritesWarningBody}</p>
      </div>
    </div>
  );
};

export const QuotaExceededBanner: React.FC<{
  quotaExceeded: boolean;
  onRetry: () => void;
  strings: PwaStrings;
}> = ({ quotaExceeded, onRetry, strings }) => {
  if (!quotaExceeded) return null;
  return (
    <div
      role="alert"
      data-testid="quota_exceeded_banner"
      className="flex items-center justify-between gap-2.5 border-b border-amber-500/30 bg-amber-500/15 px-4 py-2 text-xs text-fg"
    >
      <div className="flex min-w-0 items-start gap-2">
        <AlertTriangle
          className="mt-0.5 h-4 w-4 shrink-0 text-amber-700 dark:text-amber-300"
          aria-hidden="true"
        />
        <p className="font-medium text-amber-900 dark:text-amber-200">
          {strings.quotaExceededBanner}
        </p>
      </div>
      <button
        type="button"
        onClick={onRetry}
        data-testid="quota_retry_button"
        className="min-h-[34px] shrink-0 rounded-lg border border-amber-600/30 bg-amber-500/20 px-3 py-1 text-xs font-bold text-amber-900 hover:bg-amber-500/30 dark:text-amber-100"
      >
        {strings.retry}
      </button>
    </div>
  );
};

export const IosInstallBanner: React.FC<{
  strings: PwaStrings;
  forceShow?: boolean;
}> = ({ strings, forceShow = false }) => {
  const [visible, setVisible] = useState<boolean>(
    () => forceShow || (isIosSafariNotInstalled() && !isInstallBannerDismissed())
  );

  if (!visible) return null;

  return (
    <div
      data-testid="ios_install_banner"
      className="mx-3 mt-2 flex items-start gap-3 rounded-2xl border border-primary/20 bg-primary-container/70 p-3 text-xs text-fg shadow-sm"
    >
      <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-primary text-on-primary">
        <Smartphone className="h-5 w-5" aria-hidden="true" />
      </div>
      <div className="min-w-0 flex-1">
        <p className="font-display text-sm font-bold text-primary">{strings.iosInstallTitle}</p>
        <ol className="mt-1 space-y-0.5 text-muted-fg">
          <li className="flex items-center gap-1.5">
            <span>1.</span>
            <Share className="inline h-3.5 w-3.5 text-primary" aria-hidden="true" />
            <span>{strings.iosInstallStep1}</span>
          </li>
          <li>2. {strings.iosInstallStep2}</li>
        </ol>
      </div>
      <button
        type="button"
        aria-label={strings.dismiss}
        data-testid="ios_install_dismiss_button"
        onClick={() => {
          dismissInstallBanner();
          setVisible(false);
        }}
        className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-muted-fg hover:bg-black/5"
      >
        <X className="h-4 w-4" />
      </button>
    </div>
  );
};

export const PendingApprovalBanner: React.FC<{
  strings: PwaStrings;
  subtitle?: string;
}> = ({ strings, subtitle }) => (
  <div
    role="status"
    data-testid="pending_approval_banner"
    className="flex items-start gap-3 rounded-2xl border border-amber-500/40 bg-amber-500/15 p-3.5 text-left shadow-sm backdrop-blur-md"
  >
    <Hourglass
      className="mt-0.5 h-5 w-5 shrink-0 text-amber-700 dark:text-amber-300"
      aria-hidden="true"
    />
    <div className="min-w-0 flex-1">
      <p className="font-display text-sm font-bold text-amber-900 dark:text-amber-200">
        {strings.pendingApprovalTitle}
      </p>
      <p className="mt-0.5 text-xs leading-relaxed text-fg">
        {subtitle ?? strings.pendingApprovalSubtitle}
      </p>
    </div>
  </div>
);

export const UnverifiedSubmissionBadge: React.FC<{
  strings: PwaStrings;
}> = ({ strings }) => (
  <span
    data-testid="unverified_submission_badge"
    className="inline-flex items-center gap-1 rounded-full border border-amber-500/40 bg-amber-500/15 px-2.5 py-0.5 text-[11px] font-semibold text-amber-800 dark:text-amber-200"
  >
    <AlertTriangle className="h-3 w-3 shrink-0" aria-hidden="true" />
    <span>{strings.unverifiedSubmissionBadge}</span>
  </span>
);

export const AccountStatusPill: React.FC<{
  status: UserStatus;
  strings: PwaStrings;
}> = ({ status, strings }) => {
  const styles =
    status === 'approved'
      ? 'border-emerald-500/30 bg-emerald-500/15 text-emerald-800 dark:text-emerald-200'
      : status === 'blocked'
        ? 'border-red-500/30 bg-red-500/15 text-red-700 dark:text-red-300'
        : 'border-amber-500/40 bg-amber-500/15 text-amber-800 dark:text-amber-200';
  const label =
    status === 'approved'
      ? strings.accountStatusApproved
      : status === 'blocked'
        ? strings.accountStatusBlocked
        : strings.accountStatusPending;

  return (
    <span
      data-testid={`account_status_pill_${status}`}
      className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-[11px] font-bold ${styles}`}
    >
      {status === 'approved' && <ShieldCheck className="h-3 w-3 shrink-0" aria-hidden="true" />}
      <span>{label}</span>
    </span>
  );
};
