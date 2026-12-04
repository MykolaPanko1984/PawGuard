declare const __APP_VERSION__: string | undefined;

export const APP_VERSION =
  typeof __APP_VERSION__ === 'string' && __APP_VERSION__.trim() ? __APP_VERSION__.trim() : '5.1.0';

export const AUTHOR_NAME_EN = 'Mykola Panko';
export const AUTHOR_NAME_UK = 'Микола Панько';

export const DEFAULT_AUTHOR_PROFILE_URL =
  (import.meta.env.VITE_AUTHOR_PROFILE_URL ?? '').trim() ||
  'https://www.linkedin.com/in/mykola-panko-27116797/';

let isLogged = false;

export function logAuthorSignature(profileUrl: string = DEFAULT_AUTHOR_PROFILE_URL): void {
  if (isLogged || typeof window === 'undefined') return;
  isLogged = true;

  const cleanUrl = profileUrl.trim();
  const urlLine = cleanUrl ? `\n🔗 ${cleanUrl}` : '';

  console.log(
    `%c 🐾 PawGuard %c Built by ${AUTHOR_NAME_EN} %c${urlLine}`,
    'background: #0f172a; color: #38bdf8; font-weight: 700; padding: 4px 8px; border-radius: 4px 0 0 4px;',
    'background: #1e293b; color: #f8fafc; font-weight: 500; padding: 4px 8px; border-radius: 0 4px 4px 0;',
    'color: #64748b; font-size: 11px; margin-top: 4px;'
  );
}

/** @internal Exposed strictly for unit testing idempotency. */
export function resetAuthorSignatureForTest(): void {
  isLogged = false;
}
