import { afterEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { WelcomeVerificationModal } from '../components/WelcomeVerificationModal';
import {
  ADMIN_VERIFICATION_EMAIL,
  hasCompletedVerificationEmailRequest,
  markVerificationEmailRequestCompleted,
  sendVerificationWelcomeEmail
} from '../firebase/welcomeEmail';
import { EN_STRINGS, UK_STRINGS } from '../i18n/strings';

describe('WelcomeVerificationModal and $0 Apps Script verification email client', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    window.localStorage.clear();
  });

  it('renders localized Ukrainian modal for verified first login and dismisses cleanly', () => {
    const onDismiss = vi.fn();
    render(
      <WelcomeVerificationModal
        state={{
          visible: true,
          recipientEmail: 'olena@example.com',
          requiresEmailConfirmation: false,
          dispatchStatus: 'sent'
        }}
        onDismiss={onDismiss}
        strings={UK_STRINGS}
      />
    );

    const modal = screen.getByTestId('welcome_verification_modal');
    expect(modal).toBeInTheDocument();
    expect(modal).toHaveTextContent(UK_STRINGS.welcomeVerificationTitle);
    expect(screen.getByTestId('welcome_verification_email')).toHaveTextContent('olena@example.com');
    expect(screen.getByTestId('welcome_verification_status_pill')).toHaveTextContent(
      UK_STRINGS.welcomeVerificationStatusSent
    );
    expect(modal).toHaveTextContent('задля безпеки тварин');
    expect(modal).toHaveTextContent(ADMIN_VERIFICATION_EMAIL);

    fireEvent.keyDown(window, { key: 'Escape' });
    expect(onDismiss).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByTestId('welcome_verification_dismiss_button'));
    expect(onDismiss).toHaveBeenCalledTimes(2);
  });

  it('renders English unverified email-signup guidance when link confirmation is required first', () => {
    render(
      <WelcomeVerificationModal
        state={{
          visible: true,
          recipientEmail: 'new.volunteer@example.com',
          requiresEmailConfirmation: true,
          dispatchStatus: 'awaiting_email_confirmation'
        }}
        onDismiss={vi.fn()}
        strings={EN_STRINGS}
      />
    );

    const modal = screen.getByTestId('welcome_verification_modal');
    expect(modal).toHaveTextContent(EN_STRINGS.welcomeVerificationTitle);
    expect(modal).toHaveTextContent('First, please confirm new.volunteer@example.com');
    expect(screen.getByTestId('welcome_verification_status_pill')).toHaveTextContent(
      EN_STRINGS.welcomeVerificationStatusConfirmFirst
    );
  });

  it('does not render when visible is false', () => {
    render(
      <WelcomeVerificationModal
        state={{
          visible: false,
          recipientEmail: 'hidden@example.com',
          requiresEmailConfirmation: false,
          dispatchStatus: 'idle'
        }}
        onDismiss={vi.fn()}
        strings={EN_STRINGS}
      />
    );
    expect(screen.queryByTestId('welcome_verification_modal')).not.toBeInTheDocument();
  });

  it('posts CORS-simple text/plain JSON with only idToken and language to Apps Script', async () => {
    const mockFetch = vi.fn().mockResolvedValue({
      ok: true,
      text: async () => JSON.stringify({ ok: true, status: 'sent', language: 'uk' })
    }) as unknown as typeof fetch;

    const status = await sendVerificationWelcomeEmail({
      webhookUrl: 'https://script.google.com/macros/s/AKfycb123/exec',
      idToken: 'firebase-id-token-abc12345678901234567890',
      language: 'uk',
      isEmulator: false,
      fetchFn: mockFetch
    });

    expect(status).toBe('sent');
    expect(mockFetch).toHaveBeenCalledTimes(1);
    const [url, init] = (mockFetch as unknown as ReturnType<typeof vi.fn>).mock.calls[0] as [
      string,
      RequestInit
    ];
    expect(url).toBe('https://script.google.com/macros/s/AKfycb123/exec');
    expect(init.method).toBe('POST');
    expect(init.redirect).toBe('follow');
    expect(init.headers).toEqual({ 'Content-Type': 'text/plain;charset=utf-8' });
    const parsedBody = JSON.parse(String(init.body)) as Record<string, unknown>;
    expect(parsedBody).toEqual({
      idToken: 'firebase-id-token-abc12345678901234567890',
      language: 'uk'
    });
    expect(parsedBody).not.toHaveProperty('email');
  });

  it('maps already_sent, awaiting_email_verification, rate_limited, and network errors safely', async () => {
    const alreadySentFetch = vi.fn().mockResolvedValue({
      ok: true,
      text: async () => JSON.stringify({ ok: true, status: 'already_sent' })
    }) as unknown as typeof fetch;
    expect(
      await sendVerificationWelcomeEmail({
        webhookUrl: 'https://script.google.com/macros/s/test/exec',
        idToken: 'token-12345678901234567890123456789012',
        language: 'en',
        fetchFn: alreadySentFetch
      })
    ).toBe('sent');

    const awaitingFetch = vi.fn().mockResolvedValue({
      ok: true,
      text: async () => JSON.stringify({ ok: true, status: 'awaiting_email_verification' })
    }) as unknown as typeof fetch;
    expect(
      await sendVerificationWelcomeEmail({
        webhookUrl: 'https://script.google.com/macros/s/test/exec',
        idToken: 'token-12345678901234567890123456789012',
        language: 'en',
        fetchFn: awaitingFetch
      })
    ).toBe('awaiting_email_confirmation');

    const rateLimitedFetch = vi.fn().mockResolvedValue({
      ok: true,
      text: async () => JSON.stringify({ ok: false, status: 'rate_limited' })
    }) as unknown as typeof fetch;
    expect(
      await sendVerificationWelcomeEmail({
        webhookUrl: 'https://script.google.com/macros/s/test/exec',
        idToken: 'token-12345678901234567890123456789012',
        language: 'uk',
        fetchFn: rateLimitedFetch
      })
    ).toBe('fallback');

    const failedFetch = vi.fn().mockRejectedValue(new Error('offline')) as unknown as typeof fetch;
    expect(
      await sendVerificationWelcomeEmail({
        webhookUrl: 'https://script.google.com/macros/s/test/exec',
        idToken: 'token-12345678901234567890123456789012',
        language: 'uk',
        fetchFn: failedFetch
      })
    ).toBe('fallback');
  });

  it('skips webhook calls in emulator mode or with blank/non-https URLs', async () => {
    const spyFetch = vi.fn() as unknown as typeof fetch;
    expect(
      await sendVerificationWelcomeEmail({
        webhookUrl: 'https://script.google.com/macros/s/test/exec',
        idToken: 'token-12345678901234567890123456789012',
        language: 'uk',
        isEmulator: true,
        fetchFn: spyFetch
      })
    ).toBe('fallback');

    expect(
      await sendVerificationWelcomeEmail({
        webhookUrl: 'http://insecure.example.com/exec',
        idToken: 'token-12345678901234567890123456789012',
        language: 'uk',
        fetchFn: spyFetch
      })
    ).toBe('fallback');

    expect(spyFetch).not.toHaveBeenCalled();
  });

  it('persists per-UID completion markers in localStorage', () => {
    expect(hasCompletedVerificationEmailRequest('uid-1')).toBe(false);
    markVerificationEmailRequestCompleted('uid-1');
    expect(hasCompletedVerificationEmailRequest('uid-1')).toBe(true);
    expect(hasCompletedVerificationEmailRequest('uid-2')).toBe(false);
  });

  it('ships Google Apps Script mailer with verbatim Ukrainian/English copy and no hardcoded API keys', () => {
    const gsSource = readFileSync(
      resolve(__dirname, '../../../scripts/google-apps-script/pawguard-verification-mailer.gs'),
      'utf8'
    );
    expect(gsSource).toContain('Вітаю!');
    expect(gsSource).toContain('1. Хто ви та з якого ви міста?');
    expect(gsSource).toContain('4. Залиште, будь ласка, посилання на вашу активну сторінку в соцмережах');
    expect(gsSource).toContain('Адміністратор PawGuard');
    expect(gsSource).toContain('PawGuard — Volunteer Account Verification');
    expect(gsSource).toContain('PawGuard Administrator');
    expect(gsSource).toContain('MAX_EMAILS_PER_HOUR');
    expect(gsSource).toContain('MAX_EMAILS_PER_DAY');
    expect(gsSource).toContain('MIN_GMAIL_QUOTA_RESERVE');
    expect(gsSource).not.toMatch(/AIza[0-9A-Za-z_-]{20,}/);
  });
});
