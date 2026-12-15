import React, { useMemo, useState } from 'react';
import { useRegisterSW } from 'virtual:pwa-register/react';
import {
  Bell,
  Cloud,
  CloudOff,
  CloudUpload,
  List,
  LogOut,
  Map as MapIcon,
  Shield
} from 'lucide-react';
import { AppProvider, AppTab, useApp } from './context/AppContext';
import { AnimalMedia, AnimalRecord } from './types/models';
import { AuthScreen } from './components/AuthScreen';
import { BlockedAccountView } from './components/BlockedAccountView';
import {
  IosInstallBanner,
  PendingWritesWarningBanner,
  QuotaExceededBanner,
  UpdatePromptBanner
} from './components/Banners';
import { RescueMapView } from './components/RescueMapView';
import { AnimalsListView } from './components/AnimalsListView';
import { AnimalDetailView } from './components/AnimalDetailView';
import { AnimalEditorModal } from './components/AnimalEditorModal';
import { AdminDashboardView } from './components/AdminDashboardView';
import { AlertsProfileView } from './components/AlertsProfileView';
import { AboutAppModal } from './components/AboutAppModal';
import { WelcomeVerificationModal } from './components/WelcomeVerificationModal';
import { resolveCatalogSyncState } from './utils/syncStatus';

interface EditorSession {
  animal: AnimalRecord | null;
  existingPhotos: AnimalMedia[];
  initialLat?: number;
  initialLng?: number;
}

const PawGuardShell: React.FC = () => {
  const {
    authReady,
    user,
    accountStatus,
    isPending,
    isBlocked,
    isAdmin,
    signOut,
    activeTab,
    setActiveTab,
    animals,
    selectedAnimalId,
    setSelectedAnimalId,
    isOnline,
    isFromCache,
    hasPendingWrites,
    quotaExceeded,
    retrySync,
    animalsLoading,
    language,
    setLanguage,
    strings,
    toastMessage,
    showToast,
    welcomeVerificationModal,
    dismissWelcomeVerificationModal
  } = useApp();

  const {
    needRefresh: [needRefresh],
    updateServiceWorker
  } = useRegisterSW({
    onRegisterError(error) {
      console.warn('Service worker registration error:', error);
    }
  });

  const [editorSession, setEditorSession] = useState<EditorSession | null>(null);
  const [showAboutModal, setShowAboutModal] = useState(false);

  const selectedAnimal = useMemo(
    () => (selectedAnimalId ? animals.find((a) => a.id === selectedAnimalId) ?? null : null),
    [animals, selectedAnimalId]
  );

  const urgentCount = useMemo(
    () => animals.filter((a) => a.urgentAdoption && a.status !== 'PLACED').length,
    [animals]
  );

  if (!authReady) {
    return (
      <div className="app-shell-dvh flex items-center justify-center bg-bg">
        <div className="flex flex-col items-center gap-3">
          <img
            src="/icon-192.png"
            alt="PawGuard"
            className="h-16 w-16 animate-pulse rounded-2xl"
          />
          <p className="font-display text-sm font-bold text-primary">{strings.appName}</p>
        </div>
      </div>
    );
  }

  if (!user) {
    return (
      <>
        <UpdatePromptBanner
          needRefresh={needRefresh}
          onReload={() => void updateServiceWorker(true)}
          strings={strings}
        />
        <AuthScreen />
      </>
    );
  }

  if (accountStatus === 'loading') {
    return (
      <div className="app-shell-dvh flex items-center justify-center bg-bg">
        <div className="flex flex-col items-center gap-3">
          <img
            src="/icon-192.png"
            alt="PawGuard"
            className="h-16 w-16 animate-pulse rounded-2xl"
          />
          <p className="font-display text-sm font-bold text-primary">{strings.appName}</p>
        </div>
      </div>
    );
  }

  if (isBlocked) {
    return <BlockedAccountView />;
  }

  const navItems: Array<{ id: AppTab; label: string; icon: React.ReactNode; badge?: number }> = [
    { id: 'map', label: strings.tabMap, icon: <MapIcon className="h-5 w-5" /> },
    { id: 'animals', label: strings.tabAnimals, icon: <List className="h-5 w-5" /> },
    ...(isAdmin
      ? [{ id: 'admin' as AppTab, label: strings.tabAdmin, icon: <Shield className="h-5 w-5" /> }]
      : []),
    {
      id: 'alerts',
      label: strings.tabAlerts,
      icon: <Bell className="h-5 w-5" />,
      badge: urgentCount > 0 ? urgentCount : undefined
    }
  ];

  const catalogSyncState = resolveCatalogSyncState({
    isOnline,
    isFromCache,
    hasPendingWrites,
    accountStatus,
    animalsLoading
  });
  const syncLabel =
    catalogSyncState === 'offline'
      ? strings.syncOffline
      : catalogSyncState === 'syncing'
        ? strings.syncSyncing
        : strings.syncSynced;

  const SyncIcon =
    catalogSyncState === 'offline'
      ? CloudOff
      : catalogSyncState === 'syncing'
        ? CloudUpload
        : Cloud;

  return (
    <div className="app-shell-dvh flex flex-col overflow-hidden bg-bg md:flex-row">
      {/* Adaptive Side Navigation Rail on Tablets / Desktops */}
      <aside className="hidden w-20 shrink-0 flex-col items-center border-r border-border bg-surface py-4 md:flex">
        <button
          type="button"
          onClick={() => setShowAboutModal(true)}
          data-testid="rail_about_app_button"
          aria-label={strings.aboutIconTooltip}
          title={strings.aboutIconTooltip}
          className="mb-6 flex h-12 w-12 items-center justify-center rounded-2xl transition hover:scale-105 hover:ring-2 hover:ring-primary/30 active:scale-95"
        >
          <img
            src="/icon-192.png"
            alt="PawGuard"
            className="h-10 w-10 rounded-xl shadow-sm"
          />
        </button>
        <nav className="flex flex-1 flex-col items-center gap-2" aria-label="Main navigation">
          {navItems.map((item) => {
            const active = activeTab === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => setActiveTab(item.id)}
                className={`relative flex h-14 w-14 flex-col items-center justify-center rounded-2xl text-[10px] font-semibold transition ${
                  active
                    ? 'bg-primary-container text-primary'
                    : 'text-muted-fg hover:bg-surface-variant hover:text-fg'
                }`}
              >
                {item.icon}
                <span className="mt-0.5">{item.label}</span>
                {item.badge && (
                  <span className="absolute right-1.5 top-1.5 rounded-full bg-secondary px-1.5 text-[9px] font-bold text-white">
                    {item.badge}
                  </span>
                )}
              </button>
            );
          })}
        </nav>
      </aside>

      {/* Main viewport column (uses 100dvh so bottom nav doesn't jump on iOS keyboard open) */}
      <div className="flex min-h-0 flex-1 flex-col overflow-hidden">
        {/* Top app bar */}
        <header className="safe-top shrink-0 border-b border-border bg-surface/95 backdrop-blur">
          <div className="flex items-center justify-between gap-1.5 px-2.5 py-2 sm:gap-2 sm:px-4 sm:py-2.5">
            <button
              type="button"
              onClick={() => setShowAboutModal(true)}
              data-testid="topbar_about_app_button"
              aria-label={strings.aboutIconTooltip}
              title={strings.aboutIconTooltip}
              className="flex min-h-[38px] min-w-0 items-center gap-1.5 rounded-xl px-1 py-0.5 text-left transition hover:bg-surface-variant/80 active:scale-[0.98] sm:gap-2"
            >
              <img
                src="/icon-192.png"
                alt="PawGuard"
                className="h-7 w-7 shrink-0 rounded-lg sm:h-8 sm:w-8 md:hidden"
              />
              <span
                data-testid="topbar_app_title"
                className="truncate font-display text-[15px] font-extrabold tracking-tight text-primary sm:text-lg"
              >
                {strings.appName}
              </span>
            </button>

            <div className="flex shrink-0 items-center gap-1.5 sm:gap-2">
              <div
                data-testid="topbar_language_switcher"
                role="group"
                aria-label={strings.languageLabel}
                className="inline-flex shrink-0 items-center rounded-full border border-border bg-bg p-0.5"
              >
                <button
                  type="button"
                  data-testid="topbar_language_en_button"
                  aria-pressed={language === 'en'}
                  onClick={() => void setLanguage('en')}
                  className={`h-7 rounded-full px-1.5 text-[10px] font-bold transition sm:px-2.5 sm:text-xs ${
                    language === 'en'
                      ? 'bg-primary text-on-primary shadow-sm'
                      : 'text-muted-fg hover:text-fg'
                  }`}
                >
                  EN
                </button>
                <button
                  type="button"
                  data-testid="topbar_language_uk_button"
                  aria-pressed={language === 'uk'}
                  onClick={() => void setLanguage('uk')}
                  className={`h-7 rounded-full px-1.5 text-[10px] font-bold transition sm:px-2.5 sm:text-xs ${
                    language === 'uk'
                      ? 'bg-primary text-on-primary shadow-sm'
                      : 'text-muted-fg hover:text-fg'
                  }`}
                >
                  УКР
                </button>
              </div>

              {accountStatus === 'approved' && (
                <div
                  data-testid="sync_status_pill"
                  className={`inline-flex shrink-0 items-center gap-1 rounded-full px-2 py-1 text-[10px] font-semibold sm:gap-1.5 sm:px-3 sm:text-xs                   ${
                    catalogSyncState === 'offline'
                      ? 'bg-amber-500/15 text-amber-800 dark:text-amber-200'
                      : catalogSyncState === 'syncing'
                        ? 'bg-secondary/15 text-secondary'
                        : 'bg-primary-container/80 text-primary'
                  }`}
                >
                  <SyncIcon className="h-3 w-3 shrink-0 sm:h-3.5 sm:w-3.5" />
                  <span>{syncLabel}</span>
                </div>
              )}

              <button
                type="button"
                onClick={() => void signOut()}
                data-testid="topbar_logout_button"
                aria-label={strings.topBarLogoutLabel}
                title={strings.topBarLogoutLabel}
                className="inline-flex h-9 w-9 shrink-0 items-center justify-center gap-1.5 rounded-xl border border-border bg-bg text-xs font-semibold text-fg transition hover:border-red-500/40 hover:bg-red-500/10 hover:text-red-700 active:scale-95 dark:hover:text-red-300 sm:h-10 sm:w-auto sm:px-2.5"
              >
                <LogOut className="h-4 w-4" aria-hidden="true" />
                <span className="hidden sm:inline">{strings.topBarLogoutLabel}</span>
              </button>
            </div>
          </div>

          <UpdatePromptBanner
            needRefresh={needRefresh}
            onReload={() => void updateServiceWorker(true)}
            strings={strings}
          />
          <PendingWritesWarningBanner
            hasPendingWrites={hasPendingWrites}
            isOnline={isOnline}
            strings={strings}
          />
          <QuotaExceededBanner
            quotaExceeded={quotaExceeded}
            onRetry={retrySync}
            strings={strings}
          />
        </header>

        {activeTab !== 'map' && activeTab !== 'alerts' && <IosInstallBanner strings={strings} />}

        {/* Active screen (isolated stacking context so Leaflet z-400 panes never overlap modals) */}
        <main className="relative isolate min-h-0 flex-1 overflow-hidden">
          {activeTab === 'map' && (
            <RescueMapView
              onCreateAtLocation={(lat, lng) =>
                setEditorSession({
                  animal: null,
                  existingPhotos: [],
                  initialLat: lat,
                  initialLng: lng
                })
              }
            />
          )}
          {activeTab === 'animals' && (
            <AnimalsListView
              onCreateAnimal={() =>
                setEditorSession({ animal: null, existingPhotos: [] })
              }
            />
          )}
          {activeTab === 'admin' && <AdminDashboardView />}
          {activeTab === 'alerts' && <AlertsProfileView />}
        </main>

        {/* Bottom Navigation Bar (Mobile / iPhone) */}
        <nav
          aria-label="Bottom navigation"
          className="safe-bottom shrink-0 border-t border-border bg-surface/95 backdrop-blur md:hidden"
        >
          <div className="grid grid-flow-col auto-cols-fr px-2 py-1.5">
            {navItems.map((item) => {
              const active = activeTab === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  data-testid={`nav_tab_${item.id}`}
                  onClick={() => setActiveTab(item.id)}
                  className={`relative flex min-h-[48px] flex-col items-center justify-center rounded-xl text-[11px] font-semibold transition ${
                    active ? 'text-primary' : 'text-muted-fg'
                  }`}
                >
                  <span
                    className={`flex h-7 w-12 items-center justify-center rounded-full transition ${
                      active ? 'bg-primary-container' : ''
                    }`}
                  >
                    {item.icon}
                  </span>
                  <span className="mt-0.5">{item.label}</span>
                  {item.badge && (
                    <span className="absolute right-4 top-0.5 rounded-full bg-secondary px-1.5 text-[9px] font-bold text-white">
                      {item.badge}
                    </span>
                  )}
                </button>
              );
            })}
          </div>
        </nav>
      </div>

      {/* Animal Detail Overlay (approved users only) */}
      {!isPending && selectedAnimal && !editorSession && (
        <AnimalDetailView
          animal={selectedAnimal}
          onClose={() => setSelectedAnimalId(null)}
          onEdit={(animal, existingPhotos) =>
            setEditorSession({ animal, existingPhotos })
          }
        />
      )}

      {/* Animal Editor Modal */}
      {editorSession && (
        <AnimalEditorModal
          existingAnimal={editorSession.animal}
          existingPhotos={editorSession.existingPhotos}
          initialLat={editorSession.initialLat}
          initialLng={editorSession.initialLng}
          onClose={() => setEditorSession(null)}
          onSaved={(savedId) => {
            setEditorSession(null);
            if (isPending) {
              setSelectedAnimalId(null);
              showToast(strings.pendingDropSavedMessage);
            } else {
              setSelectedAnimalId(savedId);
              showToast(isOnline ? strings.savedSyncedMessage : strings.savedOfflineMessage);
            }
          }}
        />
      )}

      {/* About PawGuard Modal */}
      <AboutAppModal
        open={showAboutModal}
        onClose={() => setShowAboutModal(false)}
        strings={strings}
      />

      {/* First-Signup Verification Email Modal */}
      <WelcomeVerificationModal
        state={welcomeVerificationModal}
        onDismiss={dismissWelcomeVerificationModal}
        strings={strings}
      />

      {/* Toast */}
      {toastMessage && (
        <div
          role="status"
          data-testid="app_toast"
          className="fixed bottom-24 left-1/2 z-[1200] -translate-x-1/2 rounded-full bg-fg px-4 py-2.5 text-xs font-semibold text-bg shadow-xl md:bottom-6"
        >
          {toastMessage}
        </div>
      )}
    </div>
  );
};

export const App: React.FC = () => (
  <AppProvider>
    <PawGuardShell />
  </AppProvider>
);

export default App;
