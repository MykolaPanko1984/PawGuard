import React from 'react';
import { LogOut, ShieldAlert } from 'lucide-react';
import { useApp } from '../context/AppContext';

export const BlockedAccountView: React.FC = () => {
  const { profile, language, setLanguage, signOut, strings } = useApp();

  return (
    <div
      data-testid="blocked_account_screen"
      className="app-shell-dvh safe-top-pad safe-bottom-pad flex flex-col justify-between bg-bg px-5"
    >
      <div className="mx-auto flex w-full max-w-md items-center justify-end">
        <div className="inline-flex rounded-full border border-border bg-surface p-1 shadow-sm">
          <button
            type="button"
            onClick={() => void setLanguage('en')}
            className={`min-h-[36px] rounded-full px-3 text-xs font-semibold transition ${
              language === 'en' ? 'bg-primary text-on-primary' : 'text-muted-fg'
            }`}
          >
            EN
          </button>
          <button
            type="button"
            onClick={() => void setLanguage('uk')}
            className={`min-h-[36px] rounded-full px-3 text-xs font-semibold transition ${
              language === 'uk' ? 'bg-primary text-on-primary' : 'text-muted-fg'
            }`}
          >
            УКР
          </button>
        </div>
      </div>

      <main className="mx-auto flex w-full max-w-md flex-col items-center text-center">
        <div className="flex h-20 w-20 items-center justify-center rounded-3xl border border-red-500/30 bg-red-500/10 text-red-600 shadow-sm dark:text-red-300">
          <ShieldAlert className="h-10 w-10" aria-hidden="true" />
        </div>

        <h1 className="mt-5 font-display text-2xl font-extrabold text-fg">
          {strings.blockedAccountTitle}
        </h1>
        <p className="mt-2 text-sm leading-relaxed text-muted-fg">
          {strings.blockedAccountSubtitle}
        </p>

        {profile?.email && (
          <span className="mt-4 rounded-full border border-border bg-surface px-3.5 py-1.5 text-xs font-semibold text-fg">
            {profile.email}
          </span>
        )}

        {profile?.blockReason && (
          <div
            data-testid="blocked_reason_box"
            className="mt-5 w-full rounded-2xl border border-red-500/30 bg-red-500/10 p-4 text-left"
          >
            <p className="text-xs font-bold uppercase tracking-wide text-red-700 dark:text-red-300">
              {strings.blockedReasonLabel}
            </p>
            <p className="mt-1 text-sm text-fg">{profile.blockReason}</p>
          </div>
        )}

        <p className="mt-5 text-xs text-muted-fg">{strings.blockedContactAdminHint}</p>

        <button
          type="button"
          onClick={() => void signOut()}
          data-testid="blocked_logout_button"
          className="mt-6 flex min-h-[52px] w-full items-center justify-center gap-2 rounded-2xl bg-red-600 px-5 text-sm font-bold text-white shadow-md transition hover:bg-red-700 active:scale-[0.99]"
        >
          <LogOut className="h-5 w-5" aria-hidden="true" />
          <span>{strings.signOut}</span>
        </button>
      </main>

      <div className="h-4" />
    </div>
  );
};
