import React, { useMemo } from 'react';
import { AlertTriangle, Bell, LogOut, UserCircle } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { STATUS_COLORS, formatTimestamp } from '../types/models';
import { AboutAppCard } from './AboutAppModal';
import { AuthorFooter } from './AuthorFooter';
import { AccountStatusPill, IosInstallBanner, PendingApprovalBanner } from './Banners';

export const AlertsProfileView: React.FC = () => {
  const {
    profile,
    isPending,
    animals,
    activityLogs,
    language,
    setLanguage,
    signOut,
    setSelectedAnimalId,
    strings
  } = useApp();

  const urgentAnimals = useMemo(
    () => animals.filter((a) => a.urgentAdoption && a.status !== 'PLACED'),
    [animals]
  );

  return (
    <div
      data-testid="alerts_profile_view"
      className="h-full overflow-y-auto bg-bg px-4 pb-24 pt-4"
    >
      <div className="mx-auto max-w-xl space-y-4">
        <h1 className="font-display text-xl font-extrabold text-fg">{strings.alertsTitle}</h1>

        <IosInstallBanner strings={strings} />

        {/* Account & Preferences */}
        <section className="rounded-2xl border border-border bg-surface p-4 shadow-sm">
          <div className="flex items-center gap-3">
            <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-primary-container text-primary">
              <UserCircle className="h-7 w-7" />
            </div>
            <div className="min-w-0 flex-1">
              <p className="truncate font-display text-base font-bold text-fg">
                {profile?.displayName ?? 'Rescuer'}
              </p>
              <p data-testid="profile_user_email" className="truncate text-xs text-muted-fg">
                {profile?.email}
              </p>
            </div>
            {profile && (
              <div className="flex flex-col items-end gap-1">
                <div className="flex flex-wrap items-center justify-end gap-1">
                  <span className="rounded-full bg-primary-container px-3 py-1 text-xs font-bold text-primary">
                    {strings.roleLabels[profile.role]}
                  </span>
                  {profile.role === 'admin' && (
                    <span className="rounded-full border border-primary/30 bg-primary-container/50 px-2.5 py-1 text-[11px] font-semibold text-primary">
                      + {strings.roleLabels.volunteer}
                    </span>
                  )}
                </div>
                <AccountStatusPill status={profile.status} strings={strings} />
              </div>
            )}
          </div>

          {isPending && (
            <div className="mt-3">
              <PendingApprovalBanner strings={strings} />
            </div>
          )}

          <div className="mt-4 flex items-center justify-between border-t border-border pt-3">
            <span className="text-xs font-semibold uppercase tracking-wide text-muted-fg">
              {strings.languageLabel}
            </span>
            <div className="inline-flex rounded-full border border-border bg-bg p-1">
              <button
                type="button"
                onClick={() => void setLanguage('en')}
                className={`min-h-[36px] rounded-full px-3 text-xs font-semibold ${
                  language === 'en' ? 'bg-primary text-on-primary' : 'text-muted-fg'
                }`}
              >
                English
              </button>
              <button
                type="button"
                onClick={() => void setLanguage('uk')}
                className={`min-h-[36px] rounded-full px-3 text-xs font-semibold ${
                  language === 'uk' ? 'bg-primary text-on-primary' : 'text-muted-fg'
                }`}
              >
                Українська
              </button>
            </div>
          </div>

          <button
            type="button"
            onClick={() => void signOut()}
            data-testid="sign_out_button"
            className="mt-4 flex min-h-[48px] w-full items-center justify-center gap-2 rounded-xl border border-red-500/30 bg-red-500/10 text-sm font-semibold text-red-700 dark:text-red-300"
          >
            <LogOut className="h-4 w-4" />
            <span>{strings.signOut}</span>
          </button>
        </section>

        {/* Urgent Rescue Feed */}
        <section className="rounded-2xl border border-border bg-surface p-4 shadow-sm">
          <h2 className="flex items-center gap-1.5 font-display text-sm font-bold text-secondary">
            <AlertTriangle className="h-4 w-4" />
            <span>
              {strings.urgentRescuesTitle} ({urgentAnimals.length})
            </span>
          </h2>

          {urgentAnimals.length === 0 ? (
            <p className="mt-2 text-xs text-muted-fg">{strings.noUrgentRescues}</p>
          ) : (
            <div className="mt-3 space-y-2">
              {urgentAnimals.map((animal) => (
                <button
                  key={animal.id}
                  type="button"
                  onClick={() => setSelectedAnimalId(animal.id)}
                  className="flex min-h-[48px] w-full items-center justify-between gap-2 rounded-xl border border-secondary/30 bg-secondary/5 p-3 text-left"
                >
                  <div className="min-w-0">
                    <p className="truncate font-semibold text-fg">{animal.name}</p>
                    <p className="truncate text-xs text-muted-fg">
                      {animal.urgentReason || animal.locationLabel}
                    </p>
                  </div>
                  <span
                    className="shrink-0 rounded-full px-2.5 py-0.5 text-[11px] font-bold text-white"
                    style={{ backgroundColor: STATUS_COLORS[animal.status] }}
                  >
                    {strings.statusLabels[animal.status]}
                  </span>
                </button>
              ))}
            </div>
          )}
        </section>

        {/* Recent Activity */}
        <section className="rounded-2xl border border-border bg-surface p-4 shadow-sm">
          <h2 className="flex items-center gap-1.5 font-display text-sm font-bold text-fg">
            <Bell className="h-4 w-4 text-primary" />
            <span>{strings.myActivityTitle}</span>
          </h2>

          {activityLogs.length === 0 ? (
            <p className="mt-2 text-xs text-muted-fg">{strings.noActivityYet}</p>
          ) : (
            <div className="mt-3 space-y-2">
              {activityLogs.slice(0, 15).map((log) => (
                <div key={log.id} className="rounded-xl bg-bg p-2.5 text-xs">
                  <div className="flex items-center justify-between">
                    <span className="font-semibold text-primary">{log.action}</span>
                    <span className="text-[11px] text-muted-fg">
                      {formatTimestamp(log.createdAt, language)}
                    </span>
                  </div>
                  <p className="mt-0.5 font-medium text-fg">{log.targetName}</p>
                  {log.details && <p className="mt-0.5 text-muted-fg">{log.details}</p>}
                </div>
              ))}
            </div>
          )}
        </section>

        {/* About App */}
        <AboutAppCard strings={strings} />

        <AuthorFooter className="pt-1" />
      </div>
    </div>
  );
};
