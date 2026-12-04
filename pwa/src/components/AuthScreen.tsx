import React, { useState } from 'react';
import {
  AlertCircle,
  Eye,
  EyeOff,
  Globe,
  Lock,
  Mail,
  ShieldCheck,
  Terminal,
  User as UserIcon
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import { AuthorFooter } from './AuthorFooter';
import { IosInstallBanner } from './Banners';

export const AuthScreen: React.FC = () => {
  const {
    firebase,
    isEmulatorMode,
    signingIn,
    authError,
    clearAuthError,
    signIn,
    signInWithEmail,
    signUpWithEmail,
    resetPassword,
    signInWithEmulator,
    language,
    setLanguage,
    strings
  } = useApp();

  const [mode, setMode] = useState<'signin' | 'signup'>('signin');
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [localError, setLocalError] = useState<string | null>(null);
  const [resetNotice, setResetNotice] = useState<string | null>(null);

  const [emulatorEmail, setEmulatorEmail] = useState('');
  const [emulatorPassword, setEmulatorPassword] = useState('');

  const handleEmailSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setLocalError(null);
    setResetNotice(null);
    clearAuthError();

    if (mode === 'signup') {
      if (password !== confirmPassword) {
        setLocalError(strings.authPasswordMismatchError);
        return;
      }
      await signUpWithEmail(fullName, email, password);
    } else {
      await signInWithEmail(email, password);
    }
  };

  const handleForgotPassword = async () => {
    setLocalError(null);
    setResetNotice(null);
    const ok = await resetPassword(email);
    if (ok) {
      setResetNotice(strings.authResetPasswordSent);
    }
  };

  const handleEmulatorSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!emulatorEmail.trim() || !emulatorPassword) return;
    await signInWithEmulator(emulatorEmail, emulatorPassword);
  };

  const displayError = localError || authError;

  return (
    <div
      data-testid="auth_screen"
      className="app-shell-dvh safe-top-pad safe-bottom-pad flex flex-col justify-between overflow-y-auto bg-bg px-5"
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

      <main className="mx-auto my-4 flex w-full max-w-md flex-col items-center text-center">
        <div className="mb-4 overflow-hidden rounded-3xl border-4 border-primary-container shadow-lg">
          <img
            src="/icon-192.png"
            alt="PawGuard logo"
            className="h-20 w-20 object-cover"
          />
        </div>

        <h1 className="font-display text-3xl font-extrabold tracking-tight text-primary">
          {strings.appName}
        </h1>
        <p className="mt-1.5 max-w-xs text-sm leading-relaxed text-muted-fg">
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
          <div className="mt-6 w-full space-y-4">
            {displayError && (
              <div
                role="alert"
                data-testid="auth_error_banner"
                className="rounded-xl border border-red-500/30 bg-red-500/10 px-4 py-3 text-left text-xs text-red-700 dark:text-red-300"
              >
                {displayError}
              </div>
            )}

            {resetNotice && (
              <div
                role="status"
                data-testid="auth_reset_notice"
                className="rounded-xl border border-emerald-500/30 bg-emerald-500/10 px-4 py-3 text-left text-xs text-emerald-800 dark:text-emerald-200"
              >
                {resetNotice}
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

            <div className="flex items-center gap-3">
              <span className="h-px flex-1 bg-border" />
              <span className="text-xs font-medium text-muted-fg">
                {strings.authDividerOrEmail}
              </span>
              <span className="h-px flex-1 bg-border" />
            </div>

            {/* Email & Password Sign In / Sign Up Card */}
            <form
              onSubmit={(e) => void handleEmailSubmit(e)}
              noValidate
              data-testid="email_auth_form"
              className="space-y-3 rounded-2xl border border-border bg-surface p-4 text-left shadow-sm"
            >
              <div className="grid grid-cols-2 gap-1.5 rounded-xl bg-bg p-1">
                <button
                  type="button"
                  data-testid="auth_tab_sign_in"
                  onClick={() => {
                    setMode('signin');
                    setLocalError(null);
                    clearAuthError();
                  }}
                  className={`min-h-[40px] rounded-lg text-xs font-bold transition ${
                    mode === 'signin'
                      ? 'bg-primary text-on-primary shadow-sm'
                      : 'text-muted-fg hover:text-fg'
                  }`}
                >
                  {strings.authTabSignIn}
                </button>
                <button
                  type="button"
                  data-testid="auth_tab_sign_up"
                  onClick={() => {
                    setMode('signup');
                    setLocalError(null);
                    clearAuthError();
                  }}
                  className={`min-h-[40px] rounded-lg text-xs font-bold transition ${
                    mode === 'signup'
                      ? 'bg-primary text-on-primary shadow-sm'
                      : 'text-muted-fg hover:text-fg'
                  }`}
                >
                  {strings.authTabSignUp}
                </button>
              </div>

              {mode === 'signup' && (
                <div className="relative">
                  <UserIcon
                    className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-fg"
                    aria-hidden="true"
                  />
                  <input
                    type="text"
                    value={fullName}
                    onChange={(e) => setFullName(e.target.value)}
                    placeholder={strings.authFieldFullName}
                    autoComplete="name"
                    data-testid="auth_name_input"
                    className="min-h-[48px] w-full rounded-xl border border-border bg-bg pl-10 pr-3.5 text-sm text-fg focus:border-primary focus:outline-none"
                  />
                </div>
              )}

              <div className="relative">
                <Mail
                  className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-fg"
                  aria-hidden="true"
                />
                <input
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder={strings.authFieldEmail}
                  autoComplete="email"
                  data-testid="auth_email_input"
                  className="min-h-[48px] w-full rounded-xl border border-border bg-bg pl-10 pr-3.5 text-sm text-fg focus:border-primary focus:outline-none"
                />
              </div>

              <div className="relative">
                <Lock
                  className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-fg"
                  aria-hidden="true"
                />
                <input
                  type={showPassword ? 'text' : 'password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder={strings.authFieldPassword}
                  autoComplete={mode === 'signup' ? 'new-password' : 'current-password'}
                  data-testid="auth_password_input"
                  className="min-h-[48px] w-full rounded-xl border border-border bg-bg pl-10 pr-12 text-sm text-fg focus:border-primary focus:outline-none"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label="Toggle password visibility"
                  className="absolute right-1 top-1/2 flex h-10 w-10 -translate-y-1/2 items-center justify-center rounded-lg text-muted-fg hover:text-fg"
                >
                  {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>

              {mode === 'signup' && (
                <div className="relative">
                  <Lock
                    className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-fg"
                    aria-hidden="true"
                  />
                  <input
                    type={showPassword ? 'text' : 'password'}
                    value={confirmPassword}
                    onChange={(e) => setConfirmPassword(e.target.value)}
                    placeholder={strings.authFieldConfirmPassword}
                    autoComplete="new-password"
                    data-testid="auth_confirm_password_input"
                    className="min-h-[48px] w-full rounded-xl border border-border bg-bg pl-10 pr-3.5 text-sm text-fg focus:border-primary focus:outline-none"
                  />
                </div>
              )}

              {mode === 'signin' && (
                <div className="flex justify-end">
                  <button
                    type="button"
                    disabled={signingIn}
                    onClick={() => void handleForgotPassword()}
                    data-testid="auth_forgot_password_button"
                    className="min-h-[36px] text-xs font-semibold text-primary hover:underline"
                  >
                    {strings.authForgotPassword}
                  </button>
                </div>
              )}

              <button
                type="submit"
                disabled={signingIn}
                data-testid="auth_email_submit_button"
                className="flex min-h-[48px] w-full items-center justify-center rounded-xl bg-secondary px-4 text-sm font-bold text-white shadow-sm transition hover:opacity-95 active:scale-[0.99] disabled:opacity-60"
              >
                {signingIn
                  ? strings.signingIn
                  : mode === 'signup'
                    ? strings.authSignUpEmailButton
                    : strings.authSignInEmailButton}
              </button>

              {mode === 'signup' && (
                <p className="text-[11px] leading-relaxed text-muted-fg">
                  {strings.authEmailPendingHint}
                </p>
              )}
            </form>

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

      <div className="mx-auto w-full max-w-md space-y-2">
        <IosInstallBanner strings={strings} />
        <AuthorFooter />
      </div>
    </div>
  );
};
