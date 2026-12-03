import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { User, onAuthStateChanged } from 'firebase/auth';
import {
  ActivityLog,
  AnimalFilterState,
  AnimalRecord,
  AppLanguage,
  INITIAL_FILTER_STATE,
  UserProfile,
  canRoleWrite,
  matchesAnimalFilter
} from '../types/models';
import {
  FirebaseBundle,
  consumePendingRedirectResult,
  getFirebaseBundle,
  isEmulatorModeEnabled,
  resolveFirebaseBundleAsync,
  signInWithEmulatorEmailPassword,
  signInWithGoogleSmart,
  signOutUser
} from '../firebase/config';
import {
  ensureUserProfile,
  observeActivityLogs,
  observeAllUsersForAdmin,
  observeAnimals,
  observeUserProfile,
  updateUserLanguage
} from '../firebase/repository';
import { PwaStrings, getStrings } from '../i18n/strings';

export type AppTab = 'map' | 'animals' | 'admin' | 'alerts';

const LANG_STORAGE_KEY = 'pawguard_lang_v1';

interface AppContextValue {
  firebase: FirebaseBundle | null;
  authReady: boolean;
  signingIn: boolean;
  authError: string | null;
  user: User | null;
  profile: UserProfile | null;
  canWrite: boolean;
  isAdmin: boolean;
  language: AppLanguage;
  strings: PwaStrings;
  setLanguage: (lang: AppLanguage) => Promise<void>;
  isEmulatorMode: boolean;
  signIn: () => Promise<void>;
  signInWithEmulator: (email: string, password: string) => Promise<void>;
  signOut: () => Promise<void>;
  activeTab: AppTab;
  setActiveTab: (tab: AppTab) => void;
  animals: AnimalRecord[];
  filteredAnimals: AnimalRecord[];
  animalsLoading: boolean;
  animalsError: string | null;
  isOnline: boolean;
  isFromCache: boolean;
  hasPendingWrites: boolean;
  filter: AnimalFilterState;
  setFilter: React.Dispatch<React.SetStateAction<AnimalFilterState>>;
  clearFilters: () => void;
  jumpToTagSearch: (tag: string) => void;
  selectedAnimalId: string | null;
  setSelectedAnimalId: (id: string | null) => void;
  activityLogs: ActivityLog[];
  allUsers: UserProfile[];
  toastMessage: string | null;
  showToast: (msg: string) => void;
}

const AppContext = createContext<AppContextValue | null>(null);

function detectInitialLanguage(): AppLanguage {
  try {
    const saved = window.localStorage.getItem(LANG_STORAGE_KEY);
    if (saved === 'uk' || saved === 'en') return saved;
  } catch {
    // Ignore
  }
  const navLang = typeof navigator !== 'undefined' ? navigator.language.toLowerCase() : 'en';
  return navLang.startsWith('uk') ? 'uk' : 'en';
}

function readAnimalQueryParam(): string | null {
  if (typeof window === 'undefined') return null;
  const params = new URLSearchParams(window.location.search);
  const id = params.get('animal')?.trim();
  return id ? id : null;
}

export const AppProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [firebase, setFirebase] = useState<FirebaseBundle | null>(() => getFirebaseBundle());
  const [configResolved, setConfigResolved] = useState<boolean>(() => getFirebaseBundle() !== null);
  const [authReady, setAuthReady] = useState(false);
  const [signingIn, setSigningIn] = useState(false);
  const [authError, setAuthError] = useState<string | null>(null);
  const [user, setUser] = useState<User | null>(null);
  const [profile, setProfile] = useState<UserProfile | null>(null);
  const [language, setLanguageState] = useState<AppLanguage>(detectInitialLanguage);
  const [activeTab, setActiveTab] = useState<AppTab>('map');

  const [animals, setAnimals] = useState<AnimalRecord[]>([]);
  const [animalsLoading, setAnimalsLoading] = useState(true);
  const [animalsError, setAnimalsError] = useState<string | null>(null);
  const [isFromCache, setIsFromCache] = useState(false);
  const [hasPendingWrites, setHasPendingWrites] = useState(false);
  const [isOnline, setIsOnline] = useState(
    typeof navigator !== 'undefined' ? navigator.onLine : true
  );

  const [filter, setFilter] = useState<AnimalFilterState>(INITIAL_FILTER_STATE);
  const [selectedAnimalId, setSelectedAnimalIdState] = useState<string | null>(
    readAnimalQueryParam
  );
  const [activityLogs, setActivityLogs] = useState<ActivityLog[]>([]);
  const [allUsers, setAllUsers] = useState<UserProfile[]>([]);
  const [toastMessage, setToastMessage] = useState<string | null>(null);

  const strings = useMemo(() => getStrings(language), [language]);
  const isAdmin = profile?.role === 'admin';
  const canWrite = canRoleWrite(profile?.role);

  const showToast = useCallback((msg: string) => {
    setToastMessage(msg);
  }, []);

  useEffect(() => {
    if (!toastMessage) return;
    const timer = window.setTimeout(() => setToastMessage(null), 3200);
    return () => window.clearTimeout(timer);
  }, [toastMessage]);

  useEffect(() => {
    const onOnline = () => setIsOnline(true);
    const onOffline = () => setIsOnline(false);
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);
    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    };
  }, []);

  // Resolve Firebase config via /__/firebase/init.json if not injected at build time
  useEffect(() => {
    if (firebase) {
      setConfigResolved(true);
      return;
    }
    let active = true;
    resolveFirebaseBundleAsync()
      .then((bundle) => {
        if (!active) return;
        setFirebase(bundle);
        setConfigResolved(true);
        if (!bundle) setAuthReady(true);
      })
      .catch(() => {
        if (!active) return;
        setConfigResolved(true);
        setAuthReady(true);
      });
    return () => {
      active = false;
    };
  }, [firebase]);

  // Auth listener + same-origin redirect result consumption
  useEffect(() => {
    if (!configResolved) return;
    if (!firebase) {
      setAuthReady(true);
      return;
    }
    void consumePendingRedirectResult(firebase.auth);
    const unsub = onAuthStateChanged(firebase.auth, (nextUser) => {
      setUser(nextUser);
      setAuthReady(true);
      if (!nextUser) {
        setProfile(null);
        setAnimals([]);
        setActivityLogs([]);
        setAllUsers([]);
        setAnimalsLoading(false);
      }
    });
    return unsub;
  }, [firebase, configResolved]);

  // Bootstrap & observe user profile
  useEffect(() => {
    if (!firebase || !user) return;
    let active = true;
    let unsubProfile: (() => void) | null = null;

    ensureUserProfile(firebase.db, user, language)
      .then((initialProfile) => {
        if (!active) return;
        setProfile(initialProfile);
        if (initialProfile.preferredLanguage !== language) {
          setLanguageState(initialProfile.preferredLanguage);
          try {
            window.localStorage.setItem(LANG_STORAGE_KEY, initialProfile.preferredLanguage);
          } catch {
            // Ignore
          }
        }
        unsubProfile = observeUserProfile(
          firebase.db,
          user.uid,
          (liveProfile) => {
            if (!active || !liveProfile) return;
            setProfile(liveProfile);
          },
          (err) => console.warn('Profile listener error:', err)
        );
      })
      .catch((err: Error) => {
        if (active) setAuthError(err.message);
      });

    return () => {
      active = false;
      unsubProfile?.();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [firebase, user?.uid]);

  // Live animals listener with offline metadata tracking
  useEffect(() => {
    if (!firebase || !user) return;
    setAnimalsLoading(true);
    setAnimalsError(null);
    const unsub = observeAnimals(
      firebase.db,
      (payload) => {
        setAnimals(payload.animals);
        setIsFromCache(payload.isFromCache);
        setHasPendingWrites(payload.hasPendingWrites);
        setAnimalsLoading(false);
        setAnimalsError(null);
      },
      (err) => {
        setAnimalsError(err.message);
        setAnimalsLoading(false);
      }
    );
    return unsub;
  }, [firebase, user]);

  // Role-scoped activity logs listener
  useEffect(() => {
    if (!firebase || !user || !profile) return;
    const unsub = observeActivityLogs(
      firebase.db,
      user.uid,
      profile.role === 'admin',
      setActivityLogs,
      (err) => console.warn('Activity logs listener warning:', err)
    );
    return unsub;
  }, [firebase, user, profile]);

  // Admin-only team users listener (never runs for volunteers/viewers)
  useEffect(() => {
    if (!firebase || !user || profile?.role !== 'admin') {
      setAllUsers([]);
      return;
    }
    const unsub = observeAllUsersForAdmin(firebase.db, setAllUsers, (err) =>
      console.warn('Admin users listener warning:', err)
    );
    return unsub;
  }, [firebase, user, profile?.role]);

  const setLanguage = useCallback(
    async (lang: AppLanguage) => {
      setLanguageState(lang);
      try {
        window.localStorage.setItem(LANG_STORAGE_KEY, lang);
      } catch {
        // Ignore
      }
      if (firebase && user) {
        try {
          await updateUserLanguage(firebase.db, user.uid, lang);
        } catch (err) {
          console.warn('Failed to persist language preference:', err);
        }
      }
    },
    [firebase, user]
  );

  const isEmulatorMode = isEmulatorModeEnabled();

  const signIn = useCallback(async () => {
    if (!firebase) return;
    setSigningIn(true);
    setAuthError(null);
    try {
      await signInWithGoogleSmart(firebase.auth);
    } catch (err: unknown) {
      setAuthError((err as { message?: string })?.message ?? 'Sign-in failed');
    } finally {
      setSigningIn(false);
    }
  }, [firebase]);

  const signInWithEmulator = useCallback(
    async (email: string, password: string) => {
      if (!firebase || !isEmulatorMode) return;
      setSigningIn(true);
      setAuthError(null);
      try {
        await signInWithEmulatorEmailPassword(firebase.auth, email, password);
      } catch (err: unknown) {
        setAuthError((err as { message?: string })?.message ?? 'Emulator sign-in failed');
      } finally {
        setSigningIn(false);
      }
    },
    [firebase, isEmulatorMode]
  );

  const signOut = useCallback(async () => {
    if (!firebase) return;
    await signOutUser(firebase.auth);
    setSelectedAnimalIdState(null);
  }, [firebase]);

  const setSelectedAnimalId = useCallback((id: string | null) => {
    setSelectedAnimalIdState(id);
    if (typeof window !== 'undefined') {
      const url = new URL(window.location.href);
      if (id) {
        url.searchParams.set('animal', id);
      } else {
        url.searchParams.delete('animal');
      }
      window.history.replaceState({}, '', url.toString());
    }
  }, []);

  const clearFilters = useCallback(() => {
    setFilter(INITIAL_FILTER_STATE);
  }, []);

  const jumpToTagSearch = useCallback(
    (tag: string) => {
      setFilter({
        ...INITIAL_FILTER_STATE,
        searchScope: 'TAG',
        selectedTag: tag,
        searchQuery: tag
      });
      setSelectedAnimalId(null);
      setActiveTab('animals');
    },
    [setSelectedAnimalId]
  );

  const filteredAnimals = useMemo(
    () => animals.filter((animal) => matchesAnimalFilter(animal, filter)),
    [animals, filter]
  );

  const value: AppContextValue = {
    firebase,
    authReady,
    signingIn,
    authError,
    user,
    profile,
    canWrite,
    isAdmin,
    language,
    strings,
    setLanguage,
    isEmulatorMode,
    signIn,
    signInWithEmulator,
    signOut,
    activeTab,
    setActiveTab,
    animals,
    filteredAnimals,
    animalsLoading,
    animalsError,
    isOnline,
    isFromCache,
    hasPendingWrites,
    filter,
    setFilter,
    clearFilters,
    jumpToTagSearch,
    selectedAnimalId,
    setSelectedAnimalId,
    activityLogs,
    allUsers,
    toastMessage,
    showToast
  };

  return <AppContext.Provider value={value}>{children}</AppContext.Provider>;
};

export function useApp(): AppContextValue {
  const ctx = useContext(AppContext);
  if (!ctx) throw new Error('useApp must be used inside AppProvider');
  return ctx;
}
