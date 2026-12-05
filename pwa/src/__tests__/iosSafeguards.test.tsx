import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { Timestamp } from 'firebase/firestore';
import { EN_STRINGS, UK_STRINGS } from '../i18n/strings';
import {
  IosInstallBanner,
  PendingWritesWarningBanner,
  UpdatePromptBanner
} from '../components/Banners';
import { OfflineMapFallbackOverlay } from '../components/RescueMapView';
import { isIosSafariNotInstalled, isIosUserAgent } from '../utils/ios';
import { AnimalRecord, REGISTRY_SCOPE_PUBLIC } from '../types/models';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

describe('iOS Safari PWA safeguards', () => {
  it('detects iPhone Safari vs non-Safari browsers accurately', () => {
    const iphoneSafariUa =
      'Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1';
    const iphoneChromeUa =
      'Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) CriOS/126.0.6478.108 Mobile/15E148 Safari/604.1';
    const desktopChromeUa =
      'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Chrome/126.0.0.0 Safari/537.36';

    expect(isIosUserAgent(iphoneSafariUa)).toBe(true);
    expect(isIosSafariNotInstalled(iphoneSafariUa)).toBe(true);
    expect(isIosSafariNotInstalled(iphoneChromeUa)).toBe(false);
    expect(isIosSafariNotInstalled(desktopChromeUa)).toBe(false);
  });

  it('shows persistent PendingWritesWarningBanner when hasPendingWrites is true', () => {
    const { rerender } = render(
      <PendingWritesWarningBanner hasPendingWrites={false} isOnline={true} strings={EN_STRINGS} />
    );
    expect(screen.queryByTestId('pending_writes_warning_banner')).not.toBeInTheDocument();

    rerender(
      <PendingWritesWarningBanner hasPendingWrites={true} isOnline={false} strings={UK_STRINGS} />
    );
    const banner = screen.getByTestId('pending_writes_warning_banner');
    expect(banner).toBeInTheDocument();
    expect(banner).toHaveTextContent(UK_STRINGS.pendingWritesWarningTitle);
    expect(banner).toHaveTextContent(UK_STRINGS.pendingWritesWarningBody);
  });

  it('shows UpdatePromptBanner and triggers reload handler on tap', () => {
    const onReload = vi.fn();
    render(<UpdatePromptBanner needRefresh={true} onReload={onReload} strings={EN_STRINGS} />);
    const btn = screen.getByTestId('pwa_update_reload_button');
    fireEvent.click(btn);
    expect(onReload).toHaveBeenCalledTimes(1);
  });

  it('renders and dismisses IosInstallBanner cleanly', () => {
    render(<IosInstallBanner strings={EN_STRINGS} forceShow={true} />);
    expect(screen.getByTestId('ios_install_banner')).toBeInTheDocument();
    fireEvent.click(screen.getByTestId('ios_install_dismiss_button'));
    expect(screen.queryByTestId('ios_install_banner')).not.toBeInTheDocument();
  });

  it('renders OfflineMapFallbackOverlay with GPS coordinates and clickable animals', () => {
    const onSelect = vi.fn();
    const sample: AnimalRecord = {
      id: 'animal_offline_1',
      registryScope: REGISTRY_SCOPE_PUBLIC,
      name: 'Bim',
      species: 'DOG',
      status: 'ON_STREET',
      shelterName: '',
      adopterName: '',
      adopterPhone: '',
      adopterAddress: '',
      fosterName: '',
      fosterPhone: '',
      fosterAddress: '',
      age: '2y',
      sex: 'MALE',
      sterilizationStatus: 'unknown',
      tagNumber: '',
      tags: ['friendly'],
      healthNotes: '',
      vaccinations: [],
      urgentAdoption: false,
      urgentReason: '',
      latitude: 50.4501,
      longitude: 30.5234,
      locationLabel: 'Maidan Square',
      medicalCardName: null,
      medicalCardMimeType: null,
      medicalCardSummary: null,
      coverPhotoBase64: null,
      photoCount: 0,
      videoCount: 0,
      videoLink: null,
      createdByUid: 'u1',
      createdByName: 'Olena',
      createdByEmail: 'olena@pawguard.test',
      createdByApprovedUser: true,
      updatedByUid: 'u1',
      updatedByName: 'Olena',
      createdAt: Timestamp.now(),
      updatedAt: Timestamp.now(),
      updateHistory: []
    };

    render(
      <OfflineMapFallbackOverlay
        lat={50.4501}
        lng={30.5234}
        animals={[sample]}
        onSelectAnimal={onSelect}
        strings={EN_STRINGS}
      />
    );

    const overlay = screen.getByTestId('offline_map_fallback_overlay');
    expect(overlay).toHaveTextContent('50.45010, 30.52340');
    fireEvent.click(screen.getByText('Bim'));
    expect(onSelect).toHaveBeenCalledWith('animal_offline_1');
  });

  it('enforces Workbox /__/auth denylist, prompt registerType, and no capture attribute on photo input', () => {
    const viteCfg = readFileSync(resolve(__dirname, '../../vite.config.ts'), 'utf8');
    expect(viteCfg).toContain("registerType: 'prompt'");
    expect(viteCfg).toContain('navigateFallbackDenylist: [/^\\/__/]');

    const editorSrc = readFileSync(
      resolve(__dirname, '../components/AnimalEditorModal.tsx'),
      'utf8'
    );
    expect(editorSrc).toContain('accept="image/*"');
    expect(editorSrc).not.toMatch(/capture=/);

    const firebaseCfgSrc = readFileSync(resolve(__dirname, '../firebase/config.ts'), 'utf8');
    expect(firebaseCfgSrc).toContain('popupRedirectResolver: browserPopupRedirectResolver');
    expect(firebaseCfgSrc).toContain('Emulator sign-in is disabled outside emulator mode.');
    expect(firebaseCfgSrc).toContain('[browserLocalPersistence, indexedDBLocalPersistence]');
    expect(firebaseCfgSrc).not.toContain('preferRedirect');

    const authSrc = readFileSync(resolve(__dirname, '../components/AuthScreen.tsx'), 'utf8');
    expect(authSrc).toContain('{isEmulatorMode && (');
    expect(authSrc).toContain('data-testid="google_sign_in_button"');
    expect(authSrc).toContain('safe-top-pad safe-bottom-pad');

    expect(editorSrc).toContain('noValidate');
    expect(editorSrc).toContain('data-testid="editor_name_error"');
    expect(editorSrc).toContain('data-testid="editor_microchip_input"');
    expect(editorSrc).toContain('data-testid="editor_custom_tag_input"');
  });
});
