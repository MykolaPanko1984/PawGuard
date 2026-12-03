const INSTALL_DISMISS_KEY = 'pawguard_ios_install_dismissed_v1';
const DRAFT_PREFIX = 'pawguard_editor_draft_v1_';

export function isIosUserAgent(userAgent: string = navigator.userAgent): boolean {
  const ua = userAgent || '';
  const isClassicIos = /iPhone|iPad|iPod/i.test(ua);
  const isIpadOsDesktopUa =
    typeof navigator !== 'undefined' &&
    navigator.platform === 'MacIntel' &&
    navigator.maxTouchPoints > 1;
  return isClassicIos || isIpadOsDesktopUa;
}

export function isStandaloneDisplayMode(): boolean {
  if (typeof window === 'undefined') return false;
  const nav = navigator as Navigator & { standalone?: boolean };
  const iosStandalone = nav.standalone === true;
  const mediaStandalone =
    typeof window.matchMedia === 'function' &&
    window.matchMedia('(display-mode: standalone)').matches;
  return iosStandalone || mediaStandalone;
}

export function isIosSafariNotInstalled(
  userAgent: string = typeof navigator !== 'undefined' ? navigator.userAgent : ''
): boolean {
  if (!isIosUserAgent(userAgent)) return false;
  if (isStandaloneDisplayMode()) return false;
  // Exclude Chrome/Firefox/Edge on iOS since only Safari supports Add to Home Screen cleanly on older iOS
  const isCriOSOrFxiOS = /CriOS|FxiOS|EdgiOS/i.test(userAgent);
  return !isCriOSOrFxiOS;
}

export function isInstallBannerDismissed(): boolean {
  try {
    return window.localStorage.getItem(INSTALL_DISMISS_KEY) === '1';
  } catch {
    return false;
  }
}

export function dismissInstallBanner(): void {
  try {
    window.localStorage.setItem(INSTALL_DISMISS_KEY, '1');
  } catch {
    // Ignore storage quota errors in Private Browsing
  }
}

export function buildExternalMapsUrl(lat: number, lng: number, label: string): string {
  const encodedLabel = encodeURIComponent(label || 'PawGuard Rescue');
  if (isIosUserAgent()) {
    return `https://maps.apple.com/?ll=${lat},${lng}&q=${encodedLabel}`;
  }
  return `https://www.google.com/maps/search/?api=1&query=${lat},${lng}`;
}

export function saveEditorDraft<T>(draftKey: string, value: T): void {
  try {
    window.sessionStorage.setItem(`${DRAFT_PREFIX}${draftKey}`, JSON.stringify(value));
  } catch {
    // Ignore private mode / quota errors
  }
}

export function loadEditorDraft<T>(draftKey: string): T | null {
  try {
    const raw = window.sessionStorage.getItem(`${DRAFT_PREFIX}${draftKey}`);
    if (!raw) return null;
    return JSON.parse(raw) as T;
  } catch {
    return null;
  }
}

export function clearEditorDraft(draftKey: string, expectedValue?: unknown): void {
  try {
    const storageKey = `${DRAFT_PREFIX}${draftKey}`;
    if (
      expectedValue !== undefined &&
      window.sessionStorage.getItem(storageKey) !== JSON.stringify(expectedValue)
    ) {
      return;
    }
    window.sessionStorage.removeItem(storageKey);
  } catch {
    // Ignore
  }
}

/**
 * Converts a raw base64 JPEG string into an object URL for lower DOM memory overhead on iOS Safari.
 */
export function base64ToBlobUrl(base64: string, mimeType = 'image/jpeg'): string {
  const clean = base64.replace(/^data:[^;]+;base64,/, '');
  const binary = atob(clean);
  const len = binary.length;
  const bytes = new Uint8Array(len);
  for (let i = 0; i < len; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  const blob = new Blob([bytes], { type: mimeType });
  return URL.createObjectURL(blob);
}
