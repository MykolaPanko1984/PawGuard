import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import type { Auth } from 'firebase/auth';

const authMocks = vi.hoisted(() => ({
  signInWithPopup: vi.fn(),
  signInWithRedirect: vi.fn(),
  getRedirectResult: vi.fn(),
  setCustomParameters: vi.fn()
}));

vi.mock('firebase/auth', async (importOriginal) => {
  const actual = await importOriginal<typeof import('firebase/auth')>();
  class MockGoogleAuthProvider {
    setCustomParameters = authMocks.setCustomParameters;
  }
  return {
    ...actual,
    GoogleAuthProvider: MockGoogleAuthProvider,
    signInWithPopup: authMocks.signInWithPopup,
    signInWithRedirect: authMocks.signInWithRedirect,
    getRedirectResult: authMocks.getRedirectResult
  };
});

import {
  GOOGLE_REDIRECT_PENDING_KEY,
  consumeGoogleRedirectPendingFlag,
  consumePendingRedirectResult,
  getIosStandaloneRedirectFallbackError,
  mapEmailAuthError,
  mapGoogleAuthError,
  resolveSameOriginAuthDomain,
  signInWithGoogleSmart
} from '../firebase/config';
import { EN_STRINGS, UK_STRINGS } from '../i18n/strings';
import {
  INITIAL_FILTER_STATE,
  REGISTRY_SCOPE_PUBLIC,
  UserProfile,
  VolunteerOption,
  extractVolunteerOptions
} from '../types/models';

const IPHONE_SAFARI_UA =
  'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1';

describe('iPhone Google & Email Auth Regression Safeguards', () => {
  const originalUserAgent = navigator.userAgent;

  beforeEach(() => {
    vi.clearAllMocks();
    window.sessionStorage.clear();
    Object.defineProperty(window.navigator, 'userAgent', {
      value: IPHONE_SAFARI_UA,
      configurable: true
    });
  });

  afterEach(() => {
    Object.defineProperty(window.navigator, 'userAgent', {
      value: originalUserAgent,
      configurable: true
    });
  });

  it('uses signInWithPopup FIRST on iPhone Safari/PWA instead of forcing redirect', async () => {
    authMocks.signInWithPopup.mockResolvedValueOnce({ user: { uid: 'ios_user_1' } });
    const fakeAuth = { currentUser: null } as unknown as Auth;

    await signInWithGoogleSmart(fakeAuth);

    expect(authMocks.setCustomParameters).toHaveBeenCalledWith({ prompt: 'select_account' });
    expect(authMocks.signInWithPopup).toHaveBeenCalledTimes(1);
    expect(authMocks.signInWithRedirect).not.toHaveBeenCalled();
    expect(window.sessionStorage.getItem(GOOGLE_REDIRECT_PENDING_KEY)).toBeNull();
  });

  it('falls back to signInWithRedirect and records pending flag ONLY when popup is blocked or unsupported', async () => {
    authMocks.signInWithPopup.mockRejectedValueOnce({ code: 'auth/popup-blocked' });
    authMocks.signInWithRedirect.mockResolvedValueOnce(undefined);
    const fakeAuth = { currentUser: null } as unknown as Auth;

    await signInWithGoogleSmart(fakeAuth);

    expect(authMocks.signInWithPopup).toHaveBeenCalledTimes(1);
    expect(authMocks.signInWithRedirect).toHaveBeenCalledTimes(1);
    expect(window.sessionStorage.getItem(GOOGLE_REDIRECT_PENDING_KEY)).not.toBeNull();
    expect(consumeGoogleRedirectPendingFlag()).toBe(true);
    // Consuming a second time returns false
    expect(consumeGoogleRedirectPendingFlag()).toBe(false);
  });

  it('does NOT silently fall back to redirect when user cancels Google popup', async () => {
    const popupClosedErr = { code: 'auth/popup-closed-by-user' };
    authMocks.signInWithPopup.mockRejectedValueOnce(popupClosedErr);
    const fakeAuth = { currentUser: null } as unknown as Auth;

    await expect(signInWithGoogleSmart(fakeAuth)).rejects.toEqual(popupClosedErr);
    expect(authMocks.signInWithRedirect).not.toHaveBeenCalled();
    expect(window.sessionStorage.getItem(GOOGLE_REDIRECT_PENDING_KEY)).toBeNull();
  });

  it('expires stale redirect pending flags older than 10 minutes', () => {
    const elevenMinutesAgo = Date.now() - 11 * 60 * 1000;
    window.sessionStorage.setItem(GOOGLE_REDIRECT_PENDING_KEY, String(elevenMinutesAgo));
    expect(consumeGoogleRedirectPendingFlag()).toBe(false);
  });

  it('keeps authDomain on authorized *.firebaseapp.com when hosted on *.web.app to prevent redirect_uri_mismatch', () => {
    const configured = 'gen-lang-client-0542576536.firebaseapp.com';
    expect(
      resolveSameOriginAuthDomain(configured, false, 'gen-lang-client-0542576536.web.app')
    ).toBe('gen-lang-client-0542576536.firebaseapp.com');
    expect(
      resolveSameOriginAuthDomain(configured, false, 'gen-lang-client-0542576536.firebaseapp.com')
    ).toBe('gen-lang-client-0542576536.firebaseapp.com');
    expect(resolveSameOriginAuthDomain(configured, true, '127.0.0.1:4173')).toBe(configured);
  });

  it('consumes redirect result cleanly and maps auth errors in both English and Ukrainian', async () => {
    authMocks.getRedirectResult.mockResolvedValueOnce({ user: { uid: 'u1' } });
    const fakeAuth = { currentUser: null } as unknown as Auth;
    await expect(consumePendingRedirectResult(fakeAuth, 'uk')).resolves.toEqual({
      signedIn: true,
      error: null
    });

    authMocks.getRedirectResult.mockRejectedValueOnce({ code: 'auth/unauthorized-domain' });
    const failed = await consumePendingRedirectResult(fakeAuth, 'uk');
    expect(failed.signedIn).toBe(false);
    expect(failed.error).toContain('Authorized domains');

    expect(mapEmailAuthError({ code: 'auth/operation-not-allowed' }, 'en')).toContain(
      'Sign in with Google'
    );
    expect(mapEmailAuthError({ code: 'auth/operation-not-allowed' }, 'uk')).toContain(
      'Увійти через Google'
    );
    expect(mapGoogleAuthError({ code: 'auth/popup-closed-by-user' }, 'uk')).toContain('Google');
    expect(getIosStandaloneRedirectFallbackError('uk')).toContain('iPhone');
    expect(getIosStandaloneRedirectFallbackError('en')).toContain('iOS');
  });
});

// Component-level verification for SearchFilterBar volunteer dropdown with 0-pet users
const mockUseApp = vi.fn();

vi.mock('../context/AppContext', () => ({
  useApp: () => mockUseApp()
}));

import { SearchFilterBar } from '../components/SearchFilterBar';
import { AuthScreen } from '../components/AuthScreen';

describe('Map SearchFilterBar volunteer dropdown & AuthScreen iPhone layout', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('displays all approved admins and 0-pet volunteers in the dropdown and filters them by name or email', () => {
    const setFilter = vi.fn();
    const makeProfile = (
      uid: string,
      displayName: string,
      email: string,
      role: UserProfile['role'],
      status: UserProfile['status']
    ): UserProfile => ({
      id: uid,
      uid,
      displayName,
      email,
      role,
      status,
      statusUpdatedBy: null,
      statusUpdatedAt: null,
      blockReason: null,
      preferredLanguage: 'uk',
      createdAt: null,
      updatedAt: null
    });

    const directory: UserProfile[] = [
      makeProfile('u_admin_1', 'Nick Panko', 'punkfranuk@gmail.com', 'admin', 'approved'),
      makeProfile('u_admin_2', 'Nick Panko', 'testtraveler23@gmail.com', 'admin', 'approved'),
      makeProfile('u_vol_oleh', 'Oleh Brylkovsky', 'olehbr29@gmail.com', 'volunteer', 'approved'),
      makeProfile('u_vol_tetiana', 'Tetiana', 'testuserchet@gmail.com', 'volunteer', 'approved'),
      makeProfile('u_pending', 'Pending Newcomer', 'pending@example.com', 'volunteer', 'pending'),
      makeProfile('u_blocked', 'Blocked User', 'blocked@example.com', 'volunteer', 'blocked')
    ];

    const availableVolunteers: VolunteerOption[] = extractVolunteerOptions(
      [
        {
          id: 'pet_1',
          registryScope: REGISTRY_SCOPE_PUBLIC,
          name: 'Murka',
          species: 'CAT',
          status: 'ON_STREET',
          shelterName: '',
          adopterName: '',
          adopterPhone: '',
          adopterAddress: '',
          fosterName: '',
          fosterPhone: '',
          fosterAddress: '',
          age: '1y',
          sex: 'FEMALE',
          sterilizationStatus: 'unknown',
          tagNumber: '',
          tags: [],
          healthNotes: '',
          vaccinations: [],
          urgentAdoption: false,
          urgentReason: '',
          latitude: 48.9226,
          longitude: 24.7111,
          locationLabel: 'Ivano-Frankivsk',
          medicalCardName: null,
          medicalCardMimeType: null,
          medicalCardSummary: null,
          coverPhotoBase64: null,
          photoCount: 0,
          videoCount: 0,
          videoLink: null,
          createdByUid: 'u_admin_1',
          createdByName: 'Nick Panko',
          createdByEmail: '',
          createdByApprovedUser: true,
          updatedByUid: 'u_admin_1',
          updatedByName: 'Nick Panko',
          createdAt: null,
          updatedAt: null,
          updateHistory: []
        }
      ],
      directory[0],
      directory
    );

    mockUseApp.mockReturnValue({
      animals: [],
      filteredAnimals: [],
      availableVolunteers,
      activeFilterCount: 0,
      isPending: false,
      filter: INITIAL_FILTER_STATE,
      setFilter,
      clearFilters: vi.fn(),
      strings: UK_STRINGS
    });

    render(<SearchFilterBar compact searchInputTestId="map_search_input" />);

    // Map filter window starts minimized by default; tap extend arrow to open filters
    expect(screen.queryByTestId('map_filters_panel')).not.toBeInTheDocument();
    fireEvent.click(screen.getByTestId('map_filters_toggle_btn'));
    expect(screen.getByTestId('map_filters_panel')).toBeInTheDocument();

    fireEvent.click(screen.getByTestId('volunteer_filter_button'));
    expect(screen.getByTestId('volunteer_picker_popover')).toBeInTheDocument();

    // Both admins + both 0-pet approved volunteers MUST be visible with composite Name (email)
    expect(screen.getByTestId('volunteer_option_u_admin_1')).toHaveTextContent(
      'Nick Panko (punkfranuk@gmail.com)'
    );
    expect(screen.getByTestId('volunteer_option_u_admin_2')).toHaveTextContent(
      'Nick Panko (testtraveler23@gmail.com)'
    );
    expect(screen.getByTestId('volunteer_option_u_vol_oleh')).toHaveTextContent(
      'Oleh Brylkovsky (olehbr29@gmail.com)'
    );
    expect(screen.getByTestId('volunteer_option_u_vol_tetiana')).toHaveTextContent(
      'Tetiana (testuserchet@gmail.com)'
    );

    // Pending & blocked accounts must never leak into the picker
    expect(screen.queryByTestId('volunteer_option_u_pending')).not.toBeInTheDocument();
    expect(screen.queryByTestId('volunteer_option_u_blocked')).not.toBeInTheDocument();

    // Selecting a 0-pet volunteer updates selectedVolunteerUid
    fireEvent.click(screen.getByTestId('volunteer_option_u_vol_oleh'));
    expect(setFilter).toHaveBeenCalled();
  });

  it('renders AuthScreen with iPhone safe-top-pad and localized error banner without clipping', () => {
    const signIn = vi.fn().mockResolvedValue(undefined);
    mockUseApp.mockReturnValue({
      firebase: { app: {}, auth: {}, db: {}, env: {} },
      signIn,
      signInWithEmail: vi.fn().mockResolvedValue(undefined),
      signUpWithEmail: vi.fn().mockResolvedValue(undefined),
      resetPassword: vi.fn().mockResolvedValue(true),
      signInWithEmulator: vi.fn().mockResolvedValue(undefined),
      signingIn: false,
      authError: mapEmailAuthError({ code: 'auth/operation-not-allowed' }, 'uk'),
      clearAuthError: vi.fn(),
      isEmulatorMode: false,
      language: 'uk',
      setLanguage: vi.fn().mockResolvedValue(undefined),
      strings: EN_STRINGS
    });

    render(<AuthScreen />);
    const authRoot = screen.getByTestId('auth_screen');
    expect(authRoot.className).toContain('safe-top-pad');
    expect(authRoot.className).toContain('safe-bottom-pad');
    expect(authRoot.className).not.toMatch(/\bpy-6\b/);

    const banner = screen.getByTestId('auth_error_banner');
    expect(banner).toHaveTextContent('Увійти через Google');

    fireEvent.click(screen.getByTestId('google_sign_in_button'));
    expect(signIn).toHaveBeenCalledTimes(1);
  });

  it('starts minimized by default on Map with active filter badge and extends full wrapped panel on arrow click', () => {
    mockUseApp.mockReturnValue({
      animals: [],
      filteredAnimals: [],
      availableVolunteers: [],
      activeFilterCount: 2,
      isPending: false,
      filter: {
        ...INITIAL_FILTER_STATE,
        urgentOnly: true,
        sterilizationStatus: 'sterilized'
      },
      setFilter: vi.fn(),
      clearFilters: vi.fn(),
      strings: UK_STRINGS
    });

    render(<SearchFilterBar compact searchInputTestId="map_search_input" />);

    // Default state: minimized with active filter count badge visible
    const toggleBtn = screen.getByTestId('map_filters_toggle_btn');
    expect(toggleBtn).toHaveAttribute('aria-expanded', 'false');
    expect(screen.queryByTestId('map_filters_panel')).not.toBeInTheDocument();
    expect(screen.getByTestId('map_filters_active_badge')).toHaveTextContent('2');

    // Click extend arrow -> full panel opens with all filter controls visible
    fireEvent.click(toggleBtn);
    expect(toggleBtn).toHaveAttribute('aria-expanded', 'true');
    expect(screen.getByTestId('map_filters_panel')).toBeInTheDocument();
    expect(screen.getByTestId('volunteer_filter_button')).toBeInTheDocument();
    expect(screen.getByTestId('sterilization_filter_sterilized')).toBeInTheDocument();
    expect(screen.getByTestId('sort_select')).toBeInTheDocument();
    expect(screen.queryByTestId('map_filters_active_badge')).not.toBeInTheDocument();

    // Click collapse arrow -> panel minimizes again
    fireEvent.click(toggleBtn);
    expect(toggleBtn).toHaveAttribute('aria-expanded', 'false');
    expect(screen.queryByTestId('map_filters_panel')).not.toBeInTheDocument();
    expect(screen.getByTestId('map_filters_active_badge')).toHaveTextContent('2');
  });
});
