import React from 'react';
import { Globe, ShieldCheck, AlertCircle } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { IosInstallBanner } from './Banners';

export const AuthScreen: React.FC = () => {
  const { firebase, signingIn, authError, signIn, language, setLanguage, strings } = useApp();

  return (
    <div className="app-shell-dvh safe-top safe-bottom flex flex-col justify-between bg-bg px-5 py-6">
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
        <div className="mb-5 overflow-hidden rounded-3xl border-4 border-primary-container shadow-lg">
          <img
            src="/icon-192.png"
            alt="PawGuard logo"
            className="h-24 w-24 object-cover"
          />
        </div>

        <h1 className="font-display text-3xl font-extrabold tracking-tight text-primary">
          {strings.appName}
        </h1>
        <p className="mt-2 max-w-xs text-sm leading-relaxed text-muted-fg">
          {strings.tagline}
        </p>

        {!firebase ? (
          <div
            data-testid="firebase_config_missing_card"
            className="mt-6 w-full rounded-2xl border border-amber-500/40 bg-amber-500/10 p-4 text-left"
          >
            <div className="flex items-center gap-2 font-display text-sm font-bold text-amber-900 dark:text-amber-200">
              <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{strings.configMissingTitle}</span>
            </div>
            <p className="mt-2 text-xs leading-relaxed text-muted-fg">
              {strings.configMissingBody}
            </p>
            <code className="mt-3 block overflow-x-auto rounded-xl bg-surface p-2.5 text-[11px] text-fg">
              VITE_FIREBASE_API_KEY, VITE_FIREBASE_APP_ID, VITE_FIREBASE_MESSAGING_SENDER_ID
            </code>
          </div>
        ) : (
          <div className="mt-8 w-full space-y-3">
            {authError && (
              <div
                role="alert"
                className="rounded-xl border border-red-500/30 bg-red-500/10 px-4 py-3 text-left text-xs text-red-700 dark:text-red-300"
              >
                {authError}
              </div>
            )}

            <button
              type="button"
              disabled={signingIn}
              onClick={() => void signIn()}
              data-testid="google_sign_in_button"
              className="flex min-h-[52px] w-full items-center justify-center gap-3 rounded-2xl bg-primary px-5 text-base font-semibold text-on-primary shadow-md transition hover:opacity-95 active:scale-[0.99] disabled:opacity-60"
            >
              <Globe className="h-5 w-5" aria-hidden="true" />
              <span>{signingIn ? strings.signingIn : strings.signInWithGoogle}</span>
            </button>

            <div className="flex items-center justify-center gap-1.5 text-xs text-muted-fg">
              <ShieldCheck className="h-4 w-4 text-primary" aria-hidden="true" />
              <span>Shared real-time Firestore rescue registry</span>
            </div>
          </div>
        )}
      </main>

      <div className="mx-auto w-full max-w-md">
        <IosInstallBanner strings={strings} />
      </div>
    </div>
  );
};
