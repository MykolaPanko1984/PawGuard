import React, { useState } from 'react';
import { Globe, ShieldCheck, AlertCircle, Terminal } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { IosInstallBanner } from './Banners';

export const AuthScreen: React.FC = () => {
  const {
    firebase,
    isEmulatorMode,
    signingIn,
    authError,
    signIn,
    signInWithEmulator,
    language,
    setLanguage,
    strings
  } = useApp();

  const [emulatorEmail, setEmulatorEmail] = useState('');
  const [emulatorPassword, setEmulatorPassword] = useState('');

  const handleEmulatorSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!emulatorEmail.trim() || !emulatorPassword) return;
    await signInWithEmulator(emulatorEmail, emulatorPassword);
  };

  return (
    <div
      data-testid="auth_screen"
      className="app-shell-dvh safe-top safe-bottom flex flex-col justify-between bg-bg px-5 py-6"
    >
      <div className="mx-auto flex w-full max-w-md items-center justify-end">
        <div className="inline-flex rounded-full border border-border bg-surface p-1 shadow-sm">
          <button
            type="button"
            data-testid="auth_language_en_button"
            onClick={() => void setLanguage('en')}
            className={`min-h-[36px] rounded-full px-3 text-xs font-semibold transition ${
              language === 'en' ? 'bg-primary text-on-primary' : 'text-muted-fg'
            }`}
          >
            EN
          </button>
          <button
            type="button"
            data-testid="auth_language_uk_button"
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
                data-testid="auth_error_banner"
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

            {isEmulatorMode && (
              <form
                onSubmit={(e) => void handleEmulatorSubmit(e)}
                noValidate
                className="mt-4 space-y-2.5 rounded-2xl border border-dashed border-primary/40 bg-surface p-4 text-left"
              >
                <div className="flex items-center gap-1.5 text-xs font-bold uppercase tracking-wide text-primary">
                  <Terminal className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>Firebase Emulator CI Sign-In</span>
                </div>
                <input
                  type="email"
                  value={emulatorEmail}
                  onChange={(e) => setEmulatorEmail(e.target.value)}
                  placeholder="e2e-web@pawguard.test"
                  autoComplete="username"
                  data-testid="emulator_login_email_input"
                  className="min-h-[44px] w-full rounded-xl border border-border bg-bg px-3 text-sm text-fg"
                />
                <input
                  type="password"
                  value={emulatorPassword}
                  onChange={(e) => setEmulatorPassword(e.target.value)}
                  placeholder="Emulator password"
                  autoComplete="current-password"
                  data-testid="emulator_login_password_input"
                  className="min-h-[44px] w-full rounded-xl border border-border bg-bg px-3 text-sm text-fg"
                />
                <button
                  type="submit"
                  disabled={signingIn}
                  data-testid="emulator_login_submit_button"
                  className="min-h-[44px] w-full rounded-xl bg-secondary px-4 text-sm font-semibold text-white disabled:opacity-60"
                >
                  {signingIn ? strings.signingIn : 'Sign in (Emulator)'}
                </button>
              </form>
            )}
          </div>
        )}
      </main>

      <div className="mx-auto w-full max-w-md">
        <IosInstallBanner strings={strings} />
      </div>
    </div>
  );
};
