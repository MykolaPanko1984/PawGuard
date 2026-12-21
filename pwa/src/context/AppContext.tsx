import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { User, onAuthStateChanged } from 'firebase/auth';
import {
  AccountAccessState,
  ActivityLog,
  AnimalFilterState,
  AnimalRecord,
  AppLanguage,
  INITIAL_FILTER_STATE,
  UserProfile,
  VolunteerOption,
  applyFilterToUrlSearchParams,
  canUserWriteAnimals,
  countActiveFilters,
  extractVolunteerOptions,
  filterAndSortAnimals,
  isActiveAdmin,
  parseFilterFromSearchParams
} from '../types/models';
import {
  FirebaseBundle,
  consumeGoogleRedirectPendingFlag,
  consumePendingRedirectResult,
  getFirebaseBundle,
  getIosStandaloneRedirectFallbackError,
  isEmulatorModeEnabled,
  mapEmailAuthError,
  mapGoogleAuthError,
  resolveFirebaseBundleAsync,
  sendPasswordResetForEmail,
  signInWithEmailPassword,
  signInWithEmulatorEmailPassword,
  signInWithGoogleSmart,
  signOutUser,
  signUpWithEmailPassword
} from '../firebase/config';
import {
  approveUser as approveUserRepo,
  blockUser as blockUserRepo,
  ensureUserProfileWithMeta,
  getCachedAnimals,
  isQuotaExceededError,
  observeActivityLogs,
  observeAllUsersForAdmin,
  observeAnimals,
  observeApprovedDirectoryUsers,
  observeUserProfile,
  unblockUser as unblockUserRepo,
  updateUserLanguage
} from '../firebase/repository';
import {
  DirectAnimalLookupResult,
  fetchMyTeamAnimals,
  fetchPublicAnimalsInArea,
  getAnimalById,
  loadTeamsDirectory
} from '../firebase/v1DataLayer';
import { DEFAULT_AREA_SEARCH_COOLDOWN_MS, TeamBadgeInfo, pawGuardV1Cache } from '../firebase/v1Cache';
import {
  INITIAL_WELCOME_VERIFICATION_MODAL_STATE,
  WelcomeVerificationModalState,
  hasCompletedVerificationEmailRequest,
  markVerificationEmailRequestCompleted,
  sendVerificationWelcomeEmail
} from '../firebase/welcomeEmail';
import { PwaStrings, getStrings } from '../i18n/strings';

export type AppTab = 'map' | 'animals' | 'admin' | 'alerts';
export type CatalogMode = 'all' | 'my_team';

export interface ToastAction {
  label: string;
  onClick: () => void | Promise<void>;
}

export type DirectAnimalState =
  | { status: 'idle'; animal: null }
  | { status: 'loading'; animal: null }
  | { status: 'ok'; animal: AnimalRecord }
  | { status: 'permission-denied'; animal: null; message: string }
  | { status: 'not-found'; animal: null; message: string }
  | { status: 'unavailable'; animal: null; message: string };

const LANG_STORAGE_KEY = 'pawguard_lang_v1';

interface AppContextValue {
  firebase: FirebaseBundle | null;
  authReady: boolean;
  signingIn: boolean;
  authError: string | null;
  clearAuthError: () => void;
  user: User | null;
  profile: UserProfile | null;
  accountStatus: AccountAccessState;
  isPending: boolean;
  isBlocked: boolean;
  isApproved: boolean;
  canWrite: boolean;
  isAdmin: boolean;
  language: AppLanguage;
  strings: PwaStrings;
  setLanguage: (lang: AppLanguage) => Promise<void>;
  isEmulatorMode: boolean;
  signIn: () => Promise<void>;
  signInWithEmail: (email: string, password: string) => Promise<void>;
  signUpWithEmail: (displayName: string, email: string, password: string) => Promise<void>;
  resetPassword: (email: string) => Promise<boolean>;
  signInWithEmulator: (email: string, password: string) => Promise<void>;
  signOut: () => Promise<void>;
  approveUser: (target: UserProfile) => Promise<void>;
  blockUser: (target: UserProfile, reason: string) => Promise<void>;
  unblockUser: (target: UserProfile) => Promise<void>;
  activeTab: AppTab;
  setActiveTab: (tab: AppTab) => void;
  animals: AnimalRecord[];
  filteredAnimals: AnimalRecord[];
  availableVolunteers: VolunteerOption[];
  activeFilterCount: number;
  animalsLoading: boolean;
  animalsError: string | null;
  isOnline: boolean;
  isFromCache: boolean;
  hasPendingWrites: boolean;
  quotaExceeded: boolean;
  retrySync: () => void;
  filter: AnimalFilterState;
  setFilter: React.Dispatch<React.SetStateAction<AnimalFilterState>>;
  clearFilters: () => void;
  jumpToTagSearch: (tag: string) => void;
  selectedAnimalId: string | null;
  setSelectedAnimalId: (id: string | null) => void;
  directAnimalState: DirectAnimalState;
  retryDirectAnimalLookup: () => void;
  teamsMap: ReadonlyMap<string, TeamBadgeInfo>;
  teamsList: TeamBadgeInfo[];
  activeTeams: TeamBadgeInfo[];
  userTeamIds: string[];
  userActiveTeams: TeamBadgeInfo[];
  refreshTeamsDirectory: (forceRefresh?: boolean) => Promise<void>;
  catalogMode: CatalogMode;
  setCatalogMode: (mode: CatalogMode) => void;
  myTeamAnimals: AnimalRecord[];
  myTeamLoading: boolean;
  refreshMyTeamAnimals: (forceRefresh?: boolean) => Promise<void>;
  areaAnimals: AnimalRecord[] | null;
  isAreaTruncated: boolean;
  areaSearchLoading: boolean;
  areaSearchCooldownUntil: number;
  searchPublicArea: (lat: number, lng: number, radiusMeters: number, forceRefresh?: boolean) => Promise<void>;
  clearAreaSearch: () => void;
  activityLogs: ActivityLog[];
  allUsers: UserProfile[];
  toastMessage: string | null;
  toastAction: ToastAction | null;
  showToast: (msg: string, action?: ToastAction | null) => void;
  dismissToast: () => void;
  welcomeVerificationModal: WelcomeVerificationModalState;
  dismissWelcomeVerificationModal: () => void;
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
  const [activeTab, setActiveTab] = useState<AppTab>(() => {
    if (typeof window === 'undefined') return 'map';
    const rawView = new URLSearchParams(window.location.search).get('view')?.toLowerCase();
    if (rawView === 'animals' || rawView === 'list') return 'animals';
    return 'map';
  });

  const [animals, setAnimals] = useState<AnimalRecord[]>([]);
  const [animalsLoading, setAnimalsLoading] = useState(true);
  const [animalsError, setAnimalsError] = useState<string | null>(null);
  const [isFromCache, setIsFromCache] = useState(false);
  const [hasPendingWrites, setHasPendingWrites] = useState(false);
  const [quotaExceeded, setQuotaExceeded] = useState(false);
  const [retryTick, setRetryTick] = useState(0);
  const [activityLogsEnabled, setActivityLogsEnabled] = useState(false);
  const [isOnline, setIsOnline] = useState(
    typeof navigator !== 'undefined' ? navigator.onLine : true
  );

  const [filter, setFilter] = useState<AnimalFilterState>(() => {
    if (typeof window === 'undefined') return INITIAL_FILTER_STATE;
    return parseFilterFromSearchParams(window.location.search);
  });
  const [selectedAnimalId, setSelectedAnimalIdState] = useState<string | null>(
    readAnimalQueryParam
  );
  const [directAnimalState, setDirectAnimalState] = useState<DirectAnimalState>({
    status: 'idle',
    animal: null
  });
  const [directLookupTick, setDirectLookupTick] = useState(0);
  const [teamsMap, setTeamsMap] = useState<ReadonlyMap<string, TeamBadgeInfo>>(new Map());
  const [catalogMode, setCatalogModeState] = useState<CatalogMode>('all');
  const [myTeamAnimals, setMyTeamAnimals] = useState<AnimalRecord[]>([]);
  const [myTeamLoading, setMyTeamLoading] = useState(false);
  const [areaAnimals, setAreaAnimals] = useState<AnimalRecord[] | null>(null);
  const [isAreaTruncated, setIsAreaTruncated] = useState(false);
  const [areaSearchLoading, setAreaSearchLoading] = useState(false);
  const [areaSearchCooldownUntil, setAreaSearchCooldownUntil] = useState(0);
  const [activityLogs, setActivityLogs] = useState<ActivityLog[]>([]);
  const [allUsers, setAllUsers] = useState<UserProfile[]>([]);
  const [approvedDirectoryUsers, setApprovedDirectoryUsers] = useState<UserProfile[]>([]);
  const [toastMessage, setToastMessage] = useState<string | null>(null);
  const [toastAction, setToastAction] = useState<ToastAction | null>(null);
  const [welcomeVerificationModal, setWelcomeVerificationModal] =
    useState<WelcomeVerificationModalState>(INITIAL_WELCOME_VERIFICATION_MODAL_STATE);

  const dismissWelcomeVerificationModal = useCallback(() => {
    setWelcomeVerificationModal((prev) => ({ ...prev, visible: false }));
  }, []);

  const retrySync = useCallback(() => {
    setQuotaExceeded(false);
    setAnimalsError(null);
    setRetryTick((t) => t + 1);
  }, []);

  useEffect(() => {
    if (activeTab === 'admin' || activeTab === 'alerts') {
      setActivityLogsEnabled(true);
    }
  }, [activeTab]);

  const strings = useMemo(() => getStrings(language), [language]);
  const accountStatus: AccountAccessState = useMemo(() => {
    if (!user) return 'loading';
    if (!profile || profile.uid !== user.uid) return 'loading';
    return profile.status;
  }, [user, profile]);
  const isPending = accountStatus === 'pending';
  const isBlocked = accountStatus === 'blocked';
  const isApproved = accountStatus === 'approved';
  const isAdmin = useMemo(() => isActiveAdmin(profile), [profile]);
  const canWrite = useMemo(() => canUserWriteAnimals(profile), [profile]);

  const clearAuthError = useCallback(() => setAuthError(null), []);

  const dismissToast = useCallback(() => {
    setToastMessage(null);
    setToastAction(null);
  }, []);

  const showToast = useCallback((msg: string, action?: ToastAction | null) => {
    setToastMessage(msg);
    setToastAction(action ?? null);
  }, []);

  useEffect(() => {
    if (!toastMessage) return;
    const duration = toastAction ? 6500 : 3200;
    const timer = window.setTimeout(() => {
      setToastMessage(null);
      setToastAction(null);
    }, duration);
    return () => window.clearTimeout(timer);
  }, [toastMessage, toastAction]);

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

  // Auth listener + redirect result consumption without startup race condition
  useEffect(() => {
    if (!configResolved) return;
    if (!firebase) {
      setAuthReady(true);
      return;
    }
    let active = true;
    const hadPendingRedirect = consumeGoogleRedirectPendingFlag();
    let redirectDone = !hadPendingRedirect;
    let authSeen = false;
    const initialLang = detectInitialLanguage();

    const maybeFinishAuthBoot = () => {
      if (active && redirectDone && authSeen) {
        setAuthReady(true);
      }
    };

    const redirectCheck = Promise.race([
      consumePendingRedirectResult(firebase.auth, initialLang),
      new Promise<{ signedIn: boolean; error: string | null }>((resolve) =>
        window.setTimeout(
          () => resolve({ signedIn: Boolean(firebase.auth.currentUser), error: null }),
          4000
        )
      )
    ]);

    void redirectCheck.then(({ signedIn, error }) => {
      if (!active) return;
      if (error) {
        setAuthError(error);
      } else if (hadPendingRedirect && !signedIn && !firebase.auth.currentUser) {
        setAuthError(getIosStandaloneRedirectFallbackError(initialLang));
      }
      redirectDone = true;
      maybeFinishAuthBoot();
    });

    const unsub = onAuthStateChanged(firebase.auth, (nextUser) => {
      if (!active) return;
      setUser(nextUser);
      if (nextUser) {
        setAuthError(null);
      } else {
        setProfile(null);
        setAnimals([]);
        setActivityLogs([]);
        setAllUsers([]);
        setApprovedDirectoryUsers([]);
        setTeamsMap(new Map());
        setCatalogModeState('all');
        setMyTeamAnimals([]);
        setAreaAnimals(null);
        setIsAreaTruncated(false);
        setDirectAnimalState({ status: 'idle', animal: null });
        pawGuardV1Cache.clearAll();
        setAnimalsLoading(false);
        setQuotaExceeded(false);
        setActivityLogsEnabled(false);
        setWelcomeVerificationModal(INITIAL_WELCOME_VERIFICATION_MODAL_STATE);
      }
      authSeen = true;
      maybeFinishAuthBoot();
    });

    return () => {
      active = false;
      unsub();
    };
  }, [firebase, configResolved]);

  // Bootstrap & observe user profile
  useEffect(() => {
    if (!firebase || !user) return;
    let active = true;
    let unsubProfile: (() => void) | null = null;

    ensureUserProfileWithMeta(firebase.db, user, language)
      .then(({ profile: initialProfile, isNewUser }) => {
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

        const effectiveLang = initialProfile.preferredLanguage;
        const recipientEmail = initialProfile.email || user.email || '';
        const webhookUrl = firebase.env.welcomeEmailWebhookUrl;
        const canCallWebhook = !firebase.env.useEmulator && Boolean(webhookUrl);

        if (isNewUser && initialProfile.status === 'pending') {
          if (user.emailVerified) {
            setWelcomeVerificationModal({
              visible: true,
              recipientEmail,
              requiresEmailConfirmation: false,
              dispatchStatus: canCallWebhook ? 'sending' : 'fallback'
            });
            if (canCallWebhook) {
              void user
                .getIdToken()
                .then((idToken) =>
                  sendVerificationWelcomeEmail({
                    webhookUrl,
                    idToken,
                    language: effectiveLang,
                    isEmulator: firebase.env.useEmulator
                  })
                )
                .then((status) => {
                  if (!active) return;
                  if (status === 'sent') {
                    markVerificationEmailRequestCompleted(user.uid);
                  }
                  setWelcomeVerificationModal((prev) => ({
                    ...prev,
                    dispatchStatus: status,
                    requiresEmailConfirmation: status === 'awaiting_email_confirmation'
                  }));
                })
                .catch(() => {
                  if (!active) return;
                  setWelcomeVerificationModal((prev) => ({
                    ...prev,
                    dispatchStatus: 'fallback'
                  }));
                });
            }
          } else {
            setWelcomeVerificationModal({
              visible: true,
              recipientEmail,
              requiresEmailConfirmation: true,
              dispatchStatus: 'awaiting_email_confirmation'
            });
          }
        } else if (
          !isNewUser &&
          initialProfile.status === 'pending' &&
          user.emailVerified &&
          canCallWebhook &&
          !hasCompletedVerificationEmailRequest(user.uid)
        ) {
          void user
            .getIdToken()
            .then((idToken) =>
              sendVerificationWelcomeEmail({
                webhookUrl,
                idToken,
                language: effectiveLang,
                isEmulator: firebase.env.useEmulator
              })
            )
            .then((status) => {
              if (status === 'sent') {
                markVerificationEmailRequestCompleted(user.uid);
              }
            })
            .catch(() => {
              // Silent background retry next verified session
            });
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

  const userUid = user?.uid ?? null;

  // Live animals listener — STRICTLY gated to approved users only (pending/blocked never read /animals)
  useEffect(() => {
    if (!firebase || !userUid || accountStatus !== 'approved') {
      setAnimals([]);
      setAnimalsLoading(false);
      setAnimalsError(null);
      setQuotaExceeded(false);
      setIsFromCache(false);
      setHasPendingWrites(false);
      if (accountStatus === 'blocked' || accountStatus === 'pending') {
        setSelectedAnimalIdState(null);
      }
      return;
    }
    let active = true;
    setAnimalsLoading(true);
    setAnimalsError(null);
    const unsub = observeAnimals(
      firebase.db,
      (payload) => {
        if (!active) return;
        setAnimals(payload.animals);
        setIsFromCache(payload.isFromCache);
        setHasPendingWrites(payload.hasPendingWrites);
        setQuotaExceeded(false);
        setAnimalsLoading(false);
        setAnimalsError(null);
      },
      (err) => {
        if (!active) return;
        if (isQuotaExceededError(err)) {
          setQuotaExceeded(true);
          setIsFromCache(true);
          setAnimalsError(null);
          void getCachedAnimals(firebase.db, { includePrivate: isAdmin }).then((cached) => {
            if (!active) return;
            if (cached.length > 0) {
              setAnimals(cached);
            }
            setAnimalsLoading(false);
          });
        } else {
          setAnimalsError(err.message);
          setAnimalsLoading(false);
        }
      },
      { includePrivate: isAdmin }
    );
    return () => {
      active = false;
      unsub();
    };
  }, [firebase, userUid, accountStatus, isAdmin, retryTick]);

  // Role-scoped activity logs listener — lazy-loaded when visiting Admin/Alerts to conserve daily read quota
  useEffect(() => {
    if (
      !firebase ||
      !userUid ||
      !activityLogsEnabled ||
      accountStatus === 'blocked' ||
      accountStatus === 'loading'
    ) {
      if (accountStatus === 'blocked' || !userUid) {
        setActivityLogs([]);
      }
      return;
    }
    const unsub = observeActivityLogs(
      firebase.db,
      userUid,
      isAdmin,
      setActivityLogs,
      (err) => {
        if (isQuotaExceededError(err)) {
          setQuotaExceeded(true);
        }
        console.warn('Activity logs listener warning:', err);
      }
    );
    return unsub;
  }, [firebase, userUid, accountStatus, isAdmin, activityLogsEnabled, retryTick]);

  // Admin-only team users listener (never runs for volunteers/viewers/pending/blocked)
  useEffect(() => {
    if (!firebase || !userUid || !isAdmin) {
      setAllUsers([]);
      return;
    }
    const unsub = observeAllUsersForAdmin(firebase.db, setAllUsers, (err) => {
      if (isQuotaExceededError(err)) {
        setQuotaExceeded(true);
      }
      console.warn('Admin users listener warning:', err);
    });
    return unsub;
  }, [firebase, userUid, isAdmin, retryTick]);

  // Approved non-admin directory listener (admins reuse allUsers; pending/blocked never subscribe)
  useEffect(() => {
    if (!firebase || !userUid || accountStatus !== 'approved' || isAdmin) {
      setApprovedDirectoryUsers([]);
      return;
    }
    const unsub = observeApprovedDirectoryUsers(firebase.db, setApprovedDirectoryUsers, (err) => {
      if (isQuotaExceededError(err)) {
        setQuotaExceeded(true);
      }
      console.warn('Approved directory listener warning:', err);
    });
    return unsub;
  }, [firebase, userUid, accountStatus, isAdmin, retryTick]);

  const userTeamIds = useMemo(() => profile?.teamIds ?? [], [profile?.teamIds]);

  const teamsList = useMemo(
    () => Array.from(teamsMap.values()).sort((a, b) => a.name.localeCompare(b.name)),
    [teamsMap]
  );

  const activeTeams = useMemo(
    () => teamsList.filter((t) => t.isActive),
    [teamsList]
  );

  const userActiveTeams = useMemo(() => {
    if (isAdmin) return activeTeams;
    const idSet = new Set(userTeamIds);
    return activeTeams.filter((t) => idSet.has(t.id));
  }, [activeTeams, userTeamIds, isAdmin]);

  const refreshTeamsDirectory = useCallback(
    async (forceRefresh = true) => {
      if (!firebase || !userUid || accountStatus !== 'approved') return;
      try {
        const map = await loadTeamsDirectory(firebase.db, {
          session: { uid: userUid, teamIds: userTeamIds },
          forceRefresh
        });
        setTeamsMap(new Map(map));
      } catch (err) {
        console.warn('Teams directory load warning:', err);
      }
    },
    [firebase, userUid, accountStatus, userTeamIds]
  );

  // Load teams directory ONCE per session when approved
  useEffect(() => {
    if (!firebase || !userUid || accountStatus !== 'approved') {
      setTeamsMap(new Map());
      return;
    }
    let active = true;
    void loadTeamsDirectory(firebase.db, {
      session: { uid: userUid, teamIds: userTeamIds },
      forceRefresh: false
    })
      .then((map) => {
        if (active) setTeamsMap(new Map(map));
      })
      .catch((err) => console.warn('Teams directory init warning:', err));
    return () => {
      active = false;
    };
  }, [firebase, userUid, accountStatus, retryTick]);

  // Reset catalogMode back to 'all' if user loses all teams, or refresh teams directory when userTeamIds changes
  const userTeamIdsKey = userTeamIds.join(',');
  useEffect(() => {
    if (userTeamIds.length === 0) {
      setCatalogModeState('all');
      setMyTeamAnimals([]);
      return;
    }
    if (accountStatus === 'approved') {
      void refreshTeamsDirectory(true);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [userTeamIdsKey, accountStatus]);

  const refreshMyTeamAnimals = useCallback(
    async (forceRefresh = true) => {
      if (!firebase || !userUid || accountStatus !== 'approved' || userTeamIds.length === 0) {
        setMyTeamAnimals([]);
        return;
      }
      setMyTeamLoading(true);
      try {
        const res = await fetchMyTeamAnimals(firebase.db, userTeamIds, {
          session: { uid: userUid, teamIds: userTeamIds },
          forceRefresh
        });
        setMyTeamAnimals(res.animals);
      } catch (err) {
        console.warn('My team animals load warning:', err);
      } finally {
        setMyTeamLoading(false);
      }
    },
    [firebase, userUid, accountStatus, userTeamIds]
  );

  const setCatalogMode = useCallback(
    (mode: CatalogMode) => {
      if (mode === 'my_team' && userTeamIds.length === 0) {
        setCatalogModeState('all');
        return;
      }
      setCatalogModeState(mode);
      if (mode === 'my_team') {
        void refreshMyTeamAnimals(false);
      }
    },
    [userTeamIds.length, refreshMyTeamAnimals]
  );

  // Auto-refresh My Team when teamIds change while on my_team tab
  const teamIdsSignature = useMemo(() => [...userTeamIds].sort().join(','), [userTeamIds]);
  useEffect(() => {
    if (catalogMode === 'my_team' && userTeamIds.length > 0) {
      void refreshMyTeamAnimals(true);
    }
  }, [catalogMode, teamIdsSignature, refreshMyTeamAnimals, userTeamIds.length]);

  const searchPublicArea = useCallback(
    async (lat: number, lng: number, radiusMeters: number, forceRefresh = false) => {
      if (!firebase || !userUid || accountStatus !== 'approved') return;
      setAreaSearchLoading(true);
      try {
        const res = await fetchPublicAnimalsInArea(firebase.db, lat, lng, radiusMeters, {
          session: { uid: userUid, teamIds: userTeamIds },
          forceRefresh,
          respectCooldown: true,
          includePrivate: isAdmin
        });
        if (res.throttled) {
          setAreaSearchCooldownUntil(Date.now() + res.retryAfterMs);
          return;
        }
        setAreaAnimals(res.animals);
        setIsAreaTruncated(res.isTruncated);
        if (!res.fromCache) {
          setAreaSearchCooldownUntil(Date.now() + DEFAULT_AREA_SEARCH_COOLDOWN_MS);
        }
      } catch (err) {
        console.warn('Area search warning:', err);
      } finally {
        setAreaSearchLoading(false);
      }
    },
    [firebase, userUid, accountStatus, userTeamIds, isAdmin]
  );

  const clearAreaSearch = useCallback(() => {
    setAreaAnimals(null);
    setIsAreaTruncated(false);
  }, []);

  const retryDirectAnimalLookup = useCallback(() => {
    setDirectLookupTick((t) => t + 1);
  }, []);

  // Direct card lookup ALWAYS goes to Firestore server (`getDocFromServer`), never list cache
  useEffect(() => {
    if (!selectedAnimalId || !firebase || !userUid || accountStatus !== 'approved') {
      setDirectAnimalState({ status: 'idle', animal: null });
      return;
    }
    let active = true;
    setDirectAnimalState({ status: 'loading', animal: null });
    void getAnimalById(firebase.db, selectedAnimalId).then((res: DirectAnimalLookupResult) => {
      if (!active) return;
      if (res.status === 'ok') {
        setDirectAnimalState({ status: 'ok', animal: res.animal });
      } else if (res.status === 'permission-denied') {
        setDirectAnimalState({
          status: 'permission-denied',
          animal: null,
          message: res.message
        });
      } else if (res.status === 'not-found') {
        setDirectAnimalState({ status: 'not-found', animal: null, message: res.message });
      } else {
        setDirectAnimalState({ status: 'unavailable', animal: null, message: res.message });
      }
    });
    return () => {
      active = false;
    };
  }, [selectedAnimalId, firebase, userUid, accountStatus, directLookupTick, teamIdsSignature]);

  // Keep directAnimalState refreshed in-place when live animals snapshot updates the same card
  useEffect(() => {
    if (!selectedAnimalId || directAnimalState.status !== 'ok') return;
    const liveMatch = animals.find((a) => a.id === selectedAnimalId);
    if (liveMatch && liveMatch !== directAnimalState.animal) {
      setDirectAnimalState({ status: 'ok', animal: liveMatch });
    }
  }, [animals, selectedAnimalId, directAnimalState.status, directAnimalState.animal]);

  // If an active admin loses admin tab eligibility, switch back to map
  useEffect(() => {
    if (activeTab === 'admin' && !isAdmin) {
      setActiveTab('map');
    }
  }, [activeTab, isAdmin]);

  // Synchronize filter + sort + catalog view state to URL query params (preserving ?animal=) for approved users
  useEffect(() => {
    if (typeof window === 'undefined') return;
    if (!user || accountStatus !== 'approved') return;
    const url = new URL(window.location.href);
    applyFilterToUrlSearchParams(url.searchParams, filter);
    if (activeTab === 'animals') {
      url.searchParams.set('view', 'animals');
    } else if (activeTab === 'map') {
      url.searchParams.delete('view');
    }
    const nextSearch = url.searchParams.toString();
    const nextUrl = `${url.pathname}${nextSearch ? `?${nextSearch}` : ''}${url.hash}`;
    const currentUrl = `${window.location.pathname}${window.location.search}${window.location.hash}`;
    if (nextUrl !== currentUrl) {
      window.history.replaceState({}, '', nextUrl);
    }
  }, [filter, activeTab, user, accountStatus]);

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
      setAuthError(mapGoogleAuthError(err, language));
    } finally {
      setSigningIn(false);
    }
  }, [firebase, language]);

  const signInWithEmail = useCallback(
    async (email: string, password: string) => {
      if (!firebase) return;
      setSigningIn(true);
      setAuthError(null);
      try {
        await signInWithEmailPassword(firebase.auth, email, password);
      } catch (err: unknown) {
        setAuthError(mapEmailAuthError(err, language));
      } finally {
        setSigningIn(false);
      }
    },
    [firebase, language]
  );

  const signUpWithEmail = useCallback(
    async (displayName: string, email: string, password: string) => {
      if (!firebase) return;
      setSigningIn(true);
      setAuthError(null);
      try {
        await signUpWithEmailPassword(firebase.auth, displayName, email, password);
      } catch (err: unknown) {
        setAuthError(mapEmailAuthError(err, language));
      } finally {
        setSigningIn(false);
      }
    },
    [firebase, language]
  );

  const resetPassword = useCallback(
    async (email: string): Promise<boolean> => {
      if (!firebase) return false;
      setSigningIn(true);
      setAuthError(null);
      try {
        await sendPasswordResetForEmail(firebase.auth, email);
        showToast(strings.authResetPasswordSent);
        return true;
      } catch (err: unknown) {
        setAuthError(mapEmailAuthError(err, language));
        return false;
      } finally {
        setSigningIn(false);
      }
    },
    [firebase, language, showToast, strings.authResetPasswordSent]
  );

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
    try {
      const { waitForPendingWrites } = await import('firebase/firestore');
      await Promise.race([
        waitForPendingWrites(firebase.db),
        new Promise<void>((resolve) => setTimeout(resolve, 3000))
      ]);
    } catch {
      // Best-effort flush; proceed with sign-out even if offline or disconnected
    }
    await signOutUser(firebase.auth);
    setProfile(null);
    setAnimals([]);
    setActivityLogs([]);
    setAllUsers([]);
    setApprovedDirectoryUsers([]);
    setFilter(INITIAL_FILTER_STATE);
    setSelectedAnimalIdState(null);
    setActiveTab('map');
    setAuthError(null);
    if (typeof window !== 'undefined') {
      const url = new URL(window.location.href);
      url.searchParams.delete('animal');
      url.searchParams.delete('view');
      applyFilterToUrlSearchParams(url.searchParams, INITIAL_FILTER_STATE);
      const nextSearch = url.searchParams.toString();
      window.history.replaceState({}, '', `${url.pathname}${nextSearch ? `?${nextSearch}` : ''}${url.hash}`);
    }
  }, [firebase]);

  const approveUser = useCallback(
    async (target: UserProfile) => {
      if (!firebase || !profile || !isAdmin) return;
      await approveUserRepo(firebase.db, profile, target);
      showToast(`${target.displayName} → ${strings.accountStatusApproved}`);
    },
    [firebase, profile, isAdmin, showToast, strings.accountStatusApproved]
  );

  const blockUser = useCallback(
    async (target: UserProfile, reason: string) => {
      if (!firebase || !profile || !isAdmin) return;
      await blockUserRepo(firebase.db, profile, target, reason);
      showToast(`${target.displayName} → ${strings.accountStatusBlocked}`);
    },
    [firebase, profile, isAdmin, showToast, strings.accountStatusBlocked]
  );

  const unblockUser = useCallback(
    async (target: UserProfile) => {
      if (!firebase || !profile || !isAdmin) return;
      await unblockUserRepo(firebase.db, profile, target);
      showToast(`${target.displayName} → ${strings.accountStatusApproved}`);
    },
    [firebase, profile, isAdmin, showToast, strings.accountStatusApproved]
  );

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

  const volunteerDirectory = useMemo(
    () => (accountStatus === 'approved' ? (isAdmin ? allUsers : approvedDirectoryUsers) : []),
    [accountStatus, isAdmin, allUsers, approvedDirectoryUsers]
  );

  const availableVolunteers = useMemo(
    () =>
      accountStatus === 'approved'
        ? extractVolunteerOptions(animals, profile, volunteerDirectory)
        : [],
    [accountStatus, animals, profile, volunteerDirectory]
  );

  const volunteerLookup = useMemo(() => {
    const map = new Map<string, VolunteerOption>();
    for (const v of availableVolunteers) {
      map.set(v.uid, v);
    }
    return map;
  }, [availableVolunteers]);

  const displayedBaseAnimals = useMemo(() => {
    if (catalogMode === 'my_team') {
      return myTeamAnimals.filter((a) => !a.isArchived);
    }
    if (areaAnimals !== null) {
      return areaAnimals.filter((a) => !a.isArchived);
    }
    return animals.filter((a) => !a.isArchived);
  }, [catalogMode, myTeamAnimals, areaAnimals, animals]);

  const activeFilterCount = useMemo(() => countActiveFilters(filter), [filter]);

  const filteredAnimals = useMemo(
    () => filterAndSortAnimals(displayedBaseAnimals, filter, user?.uid, volunteerLookup),
    [displayedBaseAnimals, filter, user?.uid, volunteerLookup]
  );

  const value: AppContextValue = {
    firebase,
    authReady,
    signingIn,
    authError,
    clearAuthError,
    user,
    profile,
    accountStatus,
    isPending,
    isBlocked,
    isApproved,
    canWrite,
    isAdmin,
    language,
    strings,
    setLanguage,
    isEmulatorMode,
    signIn,
    signInWithEmail,
    signUpWithEmail,
    resetPassword,
    signInWithEmulator,
    signOut,
    approveUser,
    blockUser,
    unblockUser,
    activeTab,
    setActiveTab,
    animals,
    filteredAnimals,
    availableVolunteers,
    activeFilterCount,
    animalsLoading,
    animalsError,
    isOnline,
    isFromCache,
    hasPendingWrites,
    quotaExceeded,
    retrySync,
    filter,
    setFilter,
    clearFilters,
    jumpToTagSearch,
    selectedAnimalId,
    setSelectedAnimalId,
    directAnimalState,
    retryDirectAnimalLookup,
    teamsMap,
    teamsList,
    activeTeams,
    userTeamIds,
    userActiveTeams,
    refreshTeamsDirectory,
    catalogMode,
    setCatalogMode,
    myTeamAnimals,
    myTeamLoading,
    refreshMyTeamAnimals,
    areaAnimals,
    isAreaTruncated,
    areaSearchLoading,
    areaSearchCooldownUntil,
    searchPublicArea,
    clearAreaSearch,
    activityLogs,
    allUsers,
    toastMessage,
    toastAction,
    showToast,
    dismissToast,
    welcomeVerificationModal,
    dismissWelcomeVerificationModal
  };

  return <AppContext.Provider value={value}>{children}</AppContext.Provider>;
};

export function useApp(): AppContextValue {
  const ctx = useContext(AppContext);
  if (!ctx) throw new Error('useApp must be used inside AppProvider');
  return ctx;
}
