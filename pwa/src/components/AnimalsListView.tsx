import React, { useEffect, useState } from 'react';
import {
  AlertTriangle,
  CalendarClock,
  Hash,
  Lock,
  MapPin,
  Plus,
  RotateCcw,
  User as UserIcon,
  Users
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import {
  STATUS_COLORS,
  formatAnimalAgeCompact,
  formatTimestamp,
  formatVolunteerDisplay
} from '../types/models';
import { PendingApprovalBanner, UnverifiedSubmissionBadge } from './Banners';
import { SearchFilterBar } from './SearchFilterBar';
import { BlobImage } from './BlobImage';
import { SexSymbolIcon } from './SexSymbolIcon';
import { InfoTooltip } from './InfoTooltip';

const PAGE_SIZE = 24;

export const AnimalsListView: React.FC<{
  onCreateAnimal: () => void;
}> = ({ onCreateAnimal }) => {
  const {
    filteredAnimals,
    animalsLoading,
    animalsError,
    isPending,
    canWrite,
    clearFilters,
    setSelectedAnimalId,
    teamsMap = new Map(),
    userTeamIds = [],
    catalogMode = 'all',
    setCatalogMode = () => {},
    myTeamAnimals = [],
    myTeamLoading = false,
    language,
    strings
  } = useApp();

  const [visibleCount, setVisibleCount] = useState(PAGE_SIZE);
  const isLoading = catalogMode === 'my_team' ? myTeamLoading : animalsLoading;
  const isMyTeamEmpty = catalogMode === 'my_team' && !myTeamLoading && myTeamAnimals.length === 0;

  useEffect(() => {
    setVisibleCount(PAGE_SIZE);
  }, [filteredAnimals.length]);

  const visibleAnimals = filteredAnimals.slice(0, visibleCount);

  if (isPending) {
    return (
      <div
        data-testid="pending_animals_empty_state"
        className="flex h-full flex-col overflow-y-auto bg-bg px-4 pb-24 pt-4"
      >
        <div className="mx-auto flex w-full max-w-xl flex-1 flex-col gap-4">
          <PendingApprovalBanner strings={strings} />
          <div className="flex flex-1 flex-col items-center justify-center rounded-3xl border border-border bg-surface px-6 py-10 text-center shadow-sm">
            <span className="text-4xl" aria-hidden="true">
              🐾
            </span>
            <h2 className="mt-3 font-display text-lg font-bold text-fg">
              {strings.pendingEmptyListTitle}
            </h2>
            <p className="mt-1.5 max-w-sm text-xs leading-relaxed text-muted-fg">
              {strings.pendingEmptyListSubtitle}
            </p>
            <button
              type="button"
              onClick={onCreateAnimal}
              data-testid="pending_submit_pet_cta"
              className="mt-5 inline-flex min-h-[48px] items-center gap-2 rounded-2xl bg-primary px-5 text-sm font-bold text-on-primary shadow-md transition hover:opacity-95 active:scale-[0.99]"
            >
              <Plus className="h-5 w-5" />
              <span>{strings.pendingSubmitPetCta}</span>
            </button>
          </div>
        </div>

        {canWrite && (
          <button
            type="button"
            onClick={onCreateAnimal}
            data-testid="list_add_animal_fab"
            aria-label={strings.addAnimal}
            className="fixed bottom-24 right-4 z-30 flex h-14 w-14 items-center justify-center rounded-2xl bg-primary text-on-primary shadow-xl transition hover:opacity-95 active:scale-95 md:bottom-6"
          >
            <Plus className="h-6 w-6" />
          </button>
        )}
      </div>
    );
  }

  return (
    <div className="flex h-full flex-col overflow-hidden bg-bg">
      <SearchFilterBar searchInputTestId="animals_search_input" />

      {userTeamIds.length >= 1 && (
        <div className="border-b border-border/60 bg-surface/80 px-4 py-2">
          <div
            role="tablist"
            aria-label={strings.teamLabel}
            data-testid="catalog_mode_tabs"
            className="mx-auto flex w-full max-w-xl gap-1.5 rounded-2xl bg-bg p-1"
          >
            <button
              type="button"
              role="tab"
              aria-selected={catalogMode === 'all'}
              data-testid="catalog_mode_all"
              onClick={() => setCatalogMode('all')}
              className={`min-h-[40px] flex-1 rounded-xl px-3 text-xs font-bold transition ${
                catalogMode === 'all'
                  ? 'bg-primary text-on-primary shadow-sm'
                  : 'text-muted-fg hover:text-fg'
              }`}
            >
              {strings.filter_all}
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={catalogMode === 'my_team'}
              data-testid="catalog_mode_my_team"
              onClick={() => setCatalogMode('my_team')}
              className={`min-h-[40px] flex-1 rounded-xl px-3 text-xs font-bold transition ${
                catalogMode === 'my_team'
                  ? 'bg-primary text-on-primary shadow-sm'
                  : 'text-muted-fg hover:text-fg'
              }`}
            >
              {strings.filter_my_team}
            </button>
          </div>
        </div>
      )}

      <div className="flex-1 overflow-y-auto px-4 pb-24 pt-3">
        <div className="mx-auto max-w-xl space-y-3">
          {animalsError && (
            <div
              role="alert"
              className="rounded-2xl border border-red-500/30 bg-red-500/10 p-4 text-sm text-red-700 dark:text-red-300"
            >
              {animalsError}
            </div>
          )}

          {isLoading && (
            <div className="space-y-3">
              {[1, 2, 3, 4].map((i) => (
                <div
                  key={i}
                  className="h-28 animate-pulse rounded-2xl border border-border bg-surface"
                />
              ))}
            </div>
          )}

          {!isLoading && isMyTeamEmpty && (
            <div
              data-testid="my_team_empty_state"
              className="flex flex-col items-center rounded-3xl border border-border bg-surface px-6 py-10 text-center"
            >
              <Users className="h-9 w-9 text-primary/70" aria-hidden="true" />
              <p className="mt-3 max-w-sm text-sm font-medium leading-relaxed text-muted-fg">
                {strings.my_team_empty}
              </p>
            </div>
          )}

          {!isLoading && !isMyTeamEmpty && filteredAnimals.length === 0 && (
            <div
              data-testid="animals_empty_state"
              className="flex flex-col items-center rounded-3xl border border-border bg-surface px-6 py-10 text-center"
            >
              <span className="text-4xl" aria-hidden="true">
                🐾
              </span>
              <h2 className="mt-3 font-display text-base font-bold text-fg">
                {strings.noAnimalsFound}
              </h2>
              <p className="mt-1 text-xs text-muted-fg">{strings.noAnimalsSub}</p>
              <button
                type="button"
                onClick={clearFilters}
                className="mt-4 inline-flex min-h-[44px] items-center gap-1.5 rounded-xl bg-primary px-4 text-xs font-semibold text-on-primary"
              >
                <RotateCcw className="h-3.5 w-3.5" />
                <span>{strings.clearFilters}</span>
              </button>
            </div>
          )}

          {!isLoading &&
            visibleAnimals.map((animal) => (
              <div
                key={animal.id}
                role="button"
                tabIndex={0}
                data-testid={`animal_card_${animal.id}`}
                onClick={() => setSelectedAnimalId(animal.id)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' || e.key === ' ') {
                    e.preventDefault();
                    setSelectedAnimalId(animal.id);
                  }
                }}
                className="flex w-full cursor-pointer items-start gap-3.5 rounded-2xl border border-border bg-surface p-3.5 text-left shadow-sm transition hover:border-primary/50 active:scale-[0.99]"
              >
                {animal.coverPhotoBase64 ? (
                  <BlobImage
                    base64={animal.coverPhotoBase64}
                    alt={animal.name}
                    className="h-20 w-20 shrink-0 rounded-xl object-cover"
                  />
                ) : (
                  <div className="flex h-20 w-20 shrink-0 items-center justify-center rounded-xl bg-surface-variant text-3xl">
                    {animal.species === 'CAT' ? '🐱' : '🐶'}
                  </div>
                )}

                <div className="min-w-0 flex-1">
                  <div className="flex items-start justify-between gap-2">
                    <h3 className="truncate font-display text-base font-bold text-fg">
                      {animal.name}
                    </h3>
                    {animal.urgentAdoption && (
                      <span className="inline-flex shrink-0 items-center gap-1 rounded-full bg-secondary px-2 py-0.5 text-[10px] font-bold text-white">
                        <AlertTriangle className="h-3 w-3" />
                        {strings.urgentBadge}
                      </span>
                    )}
                  </div>

                  <div className="mt-1 flex flex-wrap items-center gap-1.5 text-xs">
                    <span
                      className="rounded-full px-2.5 py-0.5 font-semibold text-white"
                      style={{ backgroundColor: STATUS_COLORS[animal.status] }}
                    >
                      {strings.statusLabels[animal.status]}
                    </span>
                    <span
                      data-testid={`sex_badge_${animal.sex.toLowerCase()}`}
                      className={`inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-[11px] font-semibold ${
                        animal.sex === 'MALE'
                          ? 'border-sky-600/30 bg-sky-500/15 text-sky-700 dark:text-sky-300'
                          : animal.sex === 'FEMALE'
                            ? 'border-rose-600/30 bg-rose-500/15 text-rose-700 dark:text-rose-300'
                            : 'border-border bg-surface-variant text-muted-fg'
                      }`}
                    >
                      <SexSymbolIcon sex={animal.sex} className="h-3 w-3 shrink-0" />
                      <span>{strings.sexLabels[animal.sex]}</span>
                    </span>
                    <span
                      data-testid={`sterilization_badge_${animal.sterilizationStatus}`}
                      className={`rounded-full border px-2 py-0.5 text-[11px] font-semibold ${
                        animal.sterilizationStatus === 'sterilized'
                          ? 'border-emerald-600/30 bg-emerald-500/15 text-emerald-700 dark:text-emerald-300'
                          : animal.sterilizationStatus === 'not_sterilized'
                            ? 'border-amber-600/30 bg-amber-500/15 text-amber-700 dark:text-amber-300'
                            : 'border-border bg-surface-variant text-muted-fg'
                      }`}
                    >
                      {strings.sterilizationLabels[animal.sterilizationStatus]}
                    </span>
                    <span
                      data-testid={`animal_card_species_age_${animal.id}`}
                      className="text-muted-fg"
                    >
                      {strings.speciesLabels[animal.species]}
                      {formatAnimalAgeCompact(animal.age, strings.ageYearShort)
                        ? ` ${formatAnimalAgeCompact(animal.age, strings.ageYearShort)}`
                        : ''}
                    </span>
                  </div>

                  {(animal.teamId || animal.isPrivate) && (
                    <div className="mt-1.5 flex flex-wrap items-center gap-1.5">
                      {animal.teamId && (
                        <span
                          data-testid={`card_team_badge_${animal.id}`}
                          className="inline-flex items-center gap-1 rounded-full bg-primary-container/80 px-2 py-0.5 text-[11px] font-semibold text-primary"
                        >
                          <Users className="h-3 w-3 shrink-0" aria-hidden="true" />
                          <span>{teamsMap.get(animal.teamId)?.name ?? animal.teamId}</span>
                        </span>
                      )}
                      {animal.isPrivate && (
                        <InfoTooltip
                          text={strings.private_badge_tooltip}
                          triggerLabel={strings.private_badge_label}
                          triggerTestId={`card_private_badge_${animal.id}`}
                          tooltipTestId={`card_private_tooltip_${animal.id}`}
                          align="left"
                          stopPropagation={true}
                        >
                          <span className="inline-flex items-center gap-1 rounded-full border border-amber-500/40 bg-amber-500/15 px-2 py-0.5 text-[11px] font-semibold text-amber-800 dark:text-amber-200">
                            <Lock className="h-3 w-3 shrink-0" aria-hidden="true" />
                            <span>{strings.private_badge_label}</span>
                          </span>
                        </InfoTooltip>
                      )}
                    </div>
                  )}

                  {!animal.createdByApprovedUser && (
                    <div className="mt-1.5">
                      <UnverifiedSubmissionBadge strings={strings} />
                    </div>
                  )}

                  {(animal.locationLabel || animal.shelterName) && (
                    <p className="mt-1.5 flex items-center gap-1 truncate text-xs text-muted-fg">
                      <MapPin className="h-3.5 w-3.5 shrink-0 text-primary" />
                      <span className="truncate">
                        {animal.shelterName || animal.locationLabel}
                      </span>
                    </p>
                  )}

                  {animal.tags.length > 0 && (
                    <div className="mt-2 flex flex-wrap gap-1">
                      {animal.tags.slice(0, 4).map((tag) => (
                        <span
                          key={tag}
                          className="inline-flex items-center gap-0.5 rounded-full bg-primary-container/70 px-2 py-0.5 text-[11px] font-medium text-primary"
                        >
                          <Hash className="h-2.5 w-2.5" />
                          {tag}
                        </span>
                      ))}
                      {animal.tags.length > 4 && (
                        <span className="rounded-full bg-surface-variant px-2 py-0.5 text-[11px] text-muted-fg">
                          +{animal.tags.length - 4}
                        </span>
                      )}
                    </div>
                  )}

                  <div className="mt-2 flex flex-wrap items-center gap-x-3 gap-y-1 text-[11px] text-muted-fg">
                    <span className="inline-flex items-center gap-1">
                      <CalendarClock className="h-3 w-3 shrink-0" />
                      <span>
                        {formatTimestamp(animal.updatedAt ?? animal.createdAt, language)}
                      </span>
                    </span>
                    {formatVolunteerDisplay(animal.createdByName, animal.createdByEmail) && (
                      <span
                        data-testid={`animal_card_volunteer_${animal.id}`}
                        className="inline-flex max-w-full items-center gap-1 truncate font-medium text-fg/80"
                      >
                        <UserIcon className="h-3 w-3 shrink-0 text-primary" />
                        <span className="truncate">
                          {formatVolunteerDisplay(animal.createdByName, animal.createdByEmail)}
                        </span>
                      </span>
                    )}
                  </div>
                </div>
              </div>
            ))}

          {visibleCount < filteredAnimals.length && (
            <button
              type="button"
              onClick={() => setVisibleCount((prev) => prev + PAGE_SIZE)}
              className="min-h-[48px] w-full rounded-2xl border border-border bg-surface text-sm font-semibold text-primary hover:bg-surface-variant"
            >
              {strings.loadMore} ({filteredAnimals.length - visibleCount})
            </button>
          )}
        </div>
      </div>

      {canWrite && (
        <button
          type="button"
          onClick={onCreateAnimal}
          data-testid="list_add_animal_fab"
          aria-label={strings.addAnimal}
          className="fixed bottom-24 right-4 z-30 flex h-14 w-14 items-center justify-center rounded-2xl bg-primary text-on-primary shadow-xl transition hover:opacity-95 active:scale-95 md:bottom-6"
        >
          <Plus className="h-6 w-6" />
        </button>
      )}
    </div>
  );
};
