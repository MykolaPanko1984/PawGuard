import { AppLanguage } from '../types/models';

export const ADMIN_VERIFICATION_EMAIL = 'punkfranuk@gmail.com';
const SENT_STORAGE_PREFIX = 'pawguard_welcome_email_sent_v1_';

export type WelcomeEmailDispatchStatus =
  | 'idle'
  | 'awaiting_email_confirmation'
  | 'sending'
  | 'sent'
  | 'fallback';

export interface WelcomeVerificationModalState {
  visible: boolean;
  recipientEmail: string;
  requiresEmailConfirmation: boolean;
  dispatchStatus: WelcomeEmailDispatchStatus;
}

export const INITIAL_WELCOME_VERIFICATION_MODAL_STATE: WelcomeVerificationModalState = {
  visible: false,
  recipientEmail: '',
  requiresEmailConfirmation: false,
  dispatchStatus: 'idle'
};

export function hasCompletedVerificationEmailRequest(uid: string): boolean {
  if (!uid || typeof window === 'undefined') return false;
  try {
    return window.localStorage.getItem(`${SENT_STORAGE_PREFIX}${uid}`) === '1';
  } catch {
    return false;
  }
}

export function markVerificationEmailRequestCompleted(uid: string): void {
  if (!uid || typeof window === 'undefined') return;
  try {
    window.localStorage.setItem(`${SENT_STORAGE_PREFIX}${uid}`, '1');
  } catch {
    // Ignore storage restrictions in private browsing
  }
}

export interface SendVerificationWelcomeEmailOptions {
  webhookUrl: string;
  idToken: string;
  language: AppLanguage;
  isEmulator?: boolean;
  fetchFn?: typeof fetch;
}

interface AppsScriptMailerResponse {
  ok?: boolean;
  status?: string;
}

/**
 * Triggers the $0 Google Apps Script verification email webhook.
 * Uses `Content-Type: text/plain;charset=utf-8` intentionally so browsers (including iOS Safari)
 * treat the request as a CORS-simple POST and skip preflight OPTIONS requests, which Apps Script
 * does not support. Recipient email is never sent in the body; Apps Script derives it strictly
 * from the verified Firebase Auth ID token.
 */
export async function sendVerificationWelcomeEmail(
  options: SendVerificationWelcomeEmailOptions
): Promise<WelcomeEmailDispatchStatus> {
  const { webhookUrl, idToken, language, isEmulator = false, fetchFn } = options;
  const cleanUrl = webhookUrl.trim();
  const cleanToken = idToken.trim();

  if (isEmulator || !cleanUrl || !cleanToken) {
    return 'fallback';
  }

  if (!cleanUrl.startsWith('https://')) {
    return 'fallback';
  }

  const doFetch = fetchFn ?? (typeof fetch === 'function' ? fetch : null);
  if (!doFetch) {
    return 'fallback';
  }

  try {
    const response = await doFetch(cleanUrl, {
      method: 'POST',
      headers: {
        'Content-Type': 'text/plain;charset=utf-8'
      },
      body: JSON.stringify({
        idToken: cleanToken,
        language: language === 'uk' ? 'uk' : 'en'
      }),
      redirect: 'follow'
    });

    if (!response.ok) {
      return 'fallback';
    }

    const text = await response.text();
    if (!text) {
      return 'fallback';
    }

    const parsed = JSON.parse(text) as AppsScriptMailerResponse;
    switch (parsed.status) {
      case 'sent':
      case 'already_sent':
      case 'not_pending':
        return 'sent';
      case 'awaiting_email_verification':
        return 'awaiting_email_confirmation';
      default:
        return 'fallback';
    }
  } catch {
    return 'fallback';
  }
}
