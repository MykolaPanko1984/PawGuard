import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertTriangle,
  ArrowUpDown,
  ChevronDown,
  Hash,
  Heart,
  RotateCcw,
  Search,
  ShieldCheck,
  User,
  X
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import {
  AnimalSortOption,
  AnimalSpecies,
  AnimalStatus,
  SearchScope,
  STATUS_COLORS,
  SterilizationFilter,
  extractPopularTags
} from '../types/models';

const SCOPES: SearchScope[] = ['ALL', 'TAG', 'NAME', 'LOCATION'];
const STATUSES: Array<AnimalStatus | 'ALL'> = [
  'ALL',
  'ON_STREET',
  'IN_SHELTER',
  'IN_FOSTER',
  'PLACED'
];
const SPECIES_OPTIONS: Array<AnimalSpecies | 'ALL'> = ['ALL', 'DOG', 'CAT'];
const STERILIZATION_FILTERS: SterilizationFilter[] = [
  'ALL',
  'sterilized',
  'not_sterilized',
  'unknown'
];
const SORT_OPTIONS: AnimalSortOption[] = [
  'newest',
  'oldest',
  'volunteer_asc',
  'volunteer_desc'
];

export const SearchFilterBar: React.FC<{
  compact?: boolean;
  searchInputTestId?: string;
}> = ({ compact = false, searchInputTestId = 'animals_search_input' }) => {
  const {
    animals,
    filteredAnimals,
    availableVolunteers,
    activeFilterCount,
    isPending,
    filter,
    setFilter,
    clearFilters,
    strings
  } = useApp();

  const [volunteerOpen, setVolunteerOpen] = useState(false);
  const pickerRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!volunteerOpen) return;
    const handleOutsideClick = (event: MouseEvent) => {
      if (pickerRef.current && !pickerRef.current.contains(event.target as Node)) {
        setVolunteerOpen(false);
      }
    };
    const handleEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setVolunteerOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutsideClick);
    document.addEventListener('keydown', handleEscape);
    return () => {
      document.removeEventListener('mousedown', handleOutsideClick);
      document.removeEventListener('keydown', handleEscape);
    };
  }, [volunteerOpen]);

  const popularTags = useMemo(() => extractPopularTags(animals, 8), [animals]);

  const selectedVolunteer = useMemo(
    () =>
      filter.selectedVolunteerUid
        ? availableVolunteers.find((v) => v.uid === filter.selectedVolunteerUid) ?? null
        : null,
    [availableVolunteers, filter.selectedVolunteerUid]
  );

  const matchingVolunteers = useMemo(() => {
    const q = filter.volunteerQuery.trim().toLowerCase();
    if (!q) return availableVolunteers;
    return availableVolunteers.filter(
      (v) =>
        v.displayName.toLowerCase().includes(q) ||
        v.email.toLowerCase().includes(q) ||
        v.formattedLabel.toLowerCase().includes(q)
    );
  }, [availableVolunteers, filter.volunteerQuery]);

  // Strict RBAC guard: pending users never see catalog/volunteer filter controls
  if (isPending) {
    return null;
  }

  const hasAnyActiveFilterOrSort =
    activeFilterCount > 0 || filter.sortBy !== 'newest';

  const volunteerButtonLabel = selectedVolunteer
    ? selectedVolunteer.formattedLabel
    : filter.volunteerQuery.trim()
      ? `${strings.volunteerFilterLabel}: ${filter.volunteerQuery.trim()}`
      : strings.volunteerFilterLabel;

  const volunteerActive =
    Boolean(filter.selectedVolunteerUid) || filter.volunteerQuery.trim().length > 0;

  return (
    <div
      data-testid="unified_search_bar"
      className={`space-y-2 ${
        compact
          ? 'rounded-2xl border border-border/80 bg-surface/95 p-3 shadow-md backdrop-blur-md'
          : 'border-b border-border bg-surface px-4 py-3'
      }`}
    >
      {/* Search Input */}
      <div className="flex items-center gap-2">
        <div className="relative flex-1">
          <Search
            className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-fg"
            aria-hidden="true"
          />
          <input
            type="search"
            value={filter.searchQuery}
            onChange={(e) =>
              setFilter((prev) => ({
                ...prev,
                searchQuery: e.target.value,
                selectedTag: e.target.value ? prev.selectedTag : null
              }))
            }
            placeholder={strings.searchPlaceholder}
            aria-label={strings.searchPlaceholder}
            data-testid={searchInputTestId}
            className="min-h-[48px] w-full rounded-xl border border-border bg-bg pl-10 pr-10 text-base text-fg placeholder:text-muted-fg focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/20"
          />
          {filter.searchQuery && (
            <button
              type="button"
              aria-label={strings.clearFilters}
              onClick={() =>
                setFilter((prev) => ({ ...prev, searchQuery: '', selectedTag: null }))
              }
              className="absolute right-1 top-1/2 flex h-10 w-10 -translate-y-1/2 items-center justify-center rounded-full text-muted-fg hover:bg-surface-variant"
            >
              <X className="h-4 w-4" />
            </button>
          )}
        </div>

        {hasAnyActiveFilterOrSort && (
          <button
            type="button"
            onClick={clearFilters}
            data-testid="clear_filters_button"
            className="flex min-h-[48px] shrink-0 items-center gap-1.5 rounded-xl border border-border bg-surface-variant px-3 text-xs font-semibold text-fg hover:bg-border/60"
          >
            <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
            <span className="hidden sm:inline">{strings.resetFiltersAction}</span>
          </button>
        )}
      </div>

      {/* Volunteer Picker + My Pets + Sort Row */}
      <div className="flex flex-wrap items-center gap-2">
        {/* Searchable Volunteer Selector */}
        <div ref={pickerRef} className="relative min-w-0">
          <button
            type="button"
            data-testid="volunteer_filter_button"
            aria-expanded={volunteerOpen}
            aria-haspopup="listbox"
            onClick={() => setVolunteerOpen((prev) => !prev)}
            className={`flex min-h-[38px] max-w-[240px] items-center gap-1.5 rounded-xl border px-3 text-xs font-semibold transition ${
              volunteerActive
                ? 'border-primary bg-primary-container text-primary shadow-sm'
                : 'border-border bg-bg text-fg hover:bg-surface-variant'
            }`}
          >
            <User className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            <span className="truncate">{volunteerButtonLabel}</span>
            <ChevronDown
              className={`h-3.5 w-3.5 shrink-0 transition-transform ${
                volunteerOpen ? 'rotate-180' : ''
              }`}
              aria-hidden="true"
            />
          </button>

          {volunteerOpen && (
            <div
              data-testid="volunteer_picker_popover"
              className="absolute left-0 top-full z-[520] mt-1.5 w-72 max-w-[calc(100vw-2rem)] rounded-2xl border border-border bg-surface p-2.5 shadow-xl"
            >
              <div className="relative">
                <Search
                  className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-muted-fg"
                  aria-hidden="true"
                />
                <input
                  type="search"
                  value={filter.volunteerQuery}
                  onChange={(e) => {
                    const nextVal = e.target.value;
                    setFilter((prev) => ({
                      ...prev,
                      volunteerQuery: nextVal,
                      selectedVolunteerUid: null,
                      myPetsOnly: false
                    }));
                  }}
                  placeholder={strings.volunteerSearchPlaceholder}
                  aria-label={strings.volunteerSearchPlaceholder}
                  data-testid="volunteer_search_input"
                  className="min-h-[40px] w-full rounded-xl border border-border bg-bg pl-8 pr-8 text-xs text-fg placeholder:text-muted-fg focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/20"
                />
                {filter.volunteerQuery && (
                  <button
                    type="button"
                    aria-label={strings.clearFilters}
                    onClick={() =>
                      setFilter((prev) => ({
                        ...prev,
                        volunteerQuery: '',
                        selectedVolunteerUid: null
                      }))
                    }
                    className="absolute right-1 top-1/2 flex h-8 w-8 -translate-y-1/2 items-center justify-center rounded-full text-muted-fg hover:bg-surface-variant"
                  >
                    <X className="h-3.5 w-3.5" />
                  </button>
                )}
              </div>

              <div className="mt-2 max-h-56 space-y-1 overflow-y-auto">
                <button
                  type="button"
                  data-testid="volunteer_option_all"
                  onClick={() => {
                    setFilter((prev) => ({
                      ...prev,
                      selectedVolunteerUid: null,
                      volunteerQuery: '',
                      myPetsOnly: false
                    }));
                    setVolunteerOpen(false);
                  }}
                  className={`flex min-h-[40px] w-full items-center justify-between rounded-xl px-3 py-1.5 text-left text-xs font-medium transition ${
                    !filter.selectedVolunteerUid && !filter.volunteerQuery.trim()
                      ? 'bg-primary-container font-semibold text-primary'
                      : 'text-fg hover:bg-surface-variant'
                  }`}
                >
                  <span>{strings.allVolunteersOption}</span>
                  <span className="rounded-full bg-surface-variant px-2 py-0.5 text-[10px] font-semibold text-muted-fg">
                    {animals.length}
                  </span>
                </button>

                {matchingVolunteers.length === 0 ? (
                  <p className="px-3 py-4 text-center text-xs text-muted-fg">
                    {strings.noVolunteersFound}
                  </p>
                ) : (
                  matchingVolunteers.map((v) => {
                    const active = filter.selectedVolunteerUid === v.uid;
                    return (
                      <button
                        key={v.uid}
                        type="button"
                        data-testid={`volunteer_option_${v.uid}`}
                        onClick={() => {
                          setFilter((prev) => ({
                            ...prev,
                            selectedVolunteerUid: v.uid,
                            volunteerQuery: '',
                            myPetsOnly: false
                          }));
                          setVolunteerOpen(false);
                        }}
                        className={`flex min-h-[40px] w-full items-center justify-between gap-2 rounded-xl px-3 py-1.5 text-left text-xs transition ${
                          active
                            ? 'bg-primary text-on-primary font-semibold'
                            : 'text-fg hover:bg-surface-variant'
                        }`}
                      >
                        <span className="truncate">{v.formattedLabel}</span>
                        <span
                          className={`shrink-0 rounded-full px-2 py-0.5 text-[10px] font-semibold ${
                            active
                              ? 'bg-white/20 text-on-primary'
                              : 'bg-surface-variant text-muted-fg'
                          }`}
                        >
                          {v.petCount}
                        </span>
                      </button>
                    );
                  })
                )}
              </div>
            </div>
          )}
        </div>

        {/* Quick My Pets Toggle */}
        <button
          type="button"
          data-testid="my_pets_filter_chip"
          onClick={() =>
            setFilter((prev) => {
              const next = !prev.myPetsOnly;
              return {
                ...prev,
                myPetsOnly: next,
                selectedVolunteerUid: next ? null : prev.selectedVolunteerUid,
                volunteerQuery: next ? '' : prev.volunteerQuery
              };
            })
          }
          className={`flex min-h-[38px] shrink-0 items-center gap-1.5 rounded-xl border px-3 text-xs font-semibold transition ${
            filter.myPetsOnly
              ? 'border-primary bg-primary text-on-primary shadow-sm'
              : 'border-border bg-bg text-fg hover:bg-surface-variant'
          }`}
        >
          <Heart className="h-3.5 w-3.5" aria-hidden="true" />
          <span>{strings.myPetsToggle}</span>
        </button>

        {/* Sort Selector */}
        <label className="relative ml-auto flex min-h-[38px] shrink-0 items-center gap-1.5 rounded-xl border border-border bg-bg px-2.5 text-xs font-semibold text-fg">
          <ArrowUpDown className="h-3.5 w-3.5 shrink-0 text-primary" aria-hidden="true" />
          <span className="sr-only">{strings.sortLabel}</span>
          <select
            data-testid="sort_select"
            aria-label={strings.sortLabel}
            value={filter.sortBy}
            onChange={(e) =>
              setFilter((prev) => ({
                ...prev,
                sortBy: e.target.value as AnimalSortOption
              }))
            }
            className="min-h-[36px] bg-transparent pr-1 text-xs font-semibold text-fg focus:outline-none"
          >
            {SORT_OPTIONS.map((opt) => (
              <option key={opt} value={opt}>
                {strings.sortLabels[opt]}
              </option>
            ))}
          </select>
        </label>
      </div>

      {/* Sterilization 4-way Filter Strip */}
      <div className="no-scrollbar flex items-center gap-1.5 overflow-x-auto pb-0.5">
        <span className="inline-flex shrink-0 items-center gap-1 text-[11px] font-semibold text-muted-fg">
          <ShieldCheck className="h-3.5 w-3.5 text-primary" aria-hidden="true" />
          <span className="hidden sm:inline">{strings.sterilizationLabel}:</span>
        </span>
        {STERILIZATION_FILTERS.map((st) => {
          const active = filter.sterilizationStatus === st;
          const activeStyle =
            st === 'sterilized'
              ? 'border-emerald-600 bg-emerald-600 text-white'
              : st === 'not_sterilized'
                ? 'border-amber-600 bg-amber-600 text-white'
                : st === 'unknown'
                  ? 'border-slate-600 bg-slate-600 text-white'
                  : 'border-primary bg-primary text-on-primary';
          return (
            <button
              key={st}
              type="button"
              data-testid={`sterilization_filter_${st.toLowerCase()}`}
              onClick={() =>
                setFilter((prev) => ({
                  ...prev,
                  sterilizationStatus: st
                }))
              }
              className={`min-h-[34px] shrink-0 rounded-full border px-3 text-xs font-semibold transition ${
                active
                  ? `${activeStyle} shadow-sm`
                  : 'border-border bg-bg text-muted-fg hover:text-fg'
              }`}
            >
              {strings.sterilizationFilterLabels[st]}
            </button>
          );
        })}
      </div>

      {/* Scope chips + Urgent + Unverified + Species */}
      <div className="no-scrollbar flex items-center gap-1.5 overflow-x-auto pb-0.5">
        {SCOPES.map((scope) => {
          const active = filter.searchScope === scope;
          return (
            <button
              key={scope}
              type="button"
              data-testid={`scope_chip_${scope.toLowerCase()}`}
              onClick={() => setFilter((prev) => ({ ...prev, searchScope: scope }))}
              className={`min-h-[36px] shrink-0 rounded-full px-3 text-xs font-semibold transition ${
                active
                  ? 'bg-primary text-on-primary shadow-sm'
                  : 'bg-surface-variant text-muted-fg hover:text-fg'
              }`}
            >
              {strings.scopeLabels[scope]}
            </button>
          );
        })}

        <span className="mx-1 h-4 w-px shrink-0 bg-border" aria-hidden="true" />

        {/* Urgent toggle */}
        <button
          type="button"
          data-testid="urgent_filter_chip"
          onClick={() => setFilter((prev) => ({ ...prev, urgentOnly: !prev.urgentOnly }))}
          className={`flex min-h-[36px] shrink-0 items-center gap-1 rounded-full px-3 text-xs font-semibold transition ${
            filter.urgentOnly
              ? 'bg-secondary text-white shadow-sm'
              : 'bg-surface-variant text-muted-fg hover:text-fg'
          }`}
        >
          <AlertTriangle className="h-3.5 w-3.5" aria-hidden="true" />
          <span>{strings.urgentOnly}</span>
        </button>

        {/* Unverified toggle */}
        <button
          type="button"
          data-testid="unverified_filter_chip"
          onClick={() =>
            setFilter((prev) => ({ ...prev, unverifiedOnly: !prev.unverifiedOnly }))
          }
          className={`flex min-h-[36px] shrink-0 items-center gap-1 rounded-full px-3 text-xs font-semibold transition ${
            filter.unverifiedOnly
              ? 'bg-amber-600 text-white shadow-sm'
              : 'bg-surface-variant text-muted-fg hover:text-fg'
          }`}
        >
          <AlertTriangle className="h-3.5 w-3.5" aria-hidden="true" />
          <span>{strings.unverifiedOnlyFilter}</span>
        </button>

        {/* Species filter */}
        {SPECIES_OPTIONS.filter((s) => s !== 'ALL').map((sp) => {
          const active = filter.species === sp;
          return (
            <button
              key={sp}
              type="button"
              onClick={() =>
                setFilter((prev) => ({ ...prev, species: prev.species === sp ? 'ALL' : sp }))
              }
              className={`min-h-[36px] shrink-0 rounded-full px-3 text-xs font-semibold transition ${
                active
                  ? 'bg-primary-container text-primary ring-1 ring-primary'
                  : 'bg-surface-variant text-muted-fg hover:text-fg'
              }`}
            >
              {strings.speciesLabels[sp]}
            </button>
          );
        })}
      </div>

      {/* Status chips */}
      <div className="no-scrollbar flex items-center gap-1.5 overflow-x-auto pb-0.5">
        {STATUSES.map((st) => {
          const active = filter.status === st;
          return (
            <button
              key={st}
              type="button"
              onClick={() => setFilter((prev) => ({ ...prev, status: st }))}
              className={`flex min-h-[34px] shrink-0 items-center gap-1.5 rounded-full border px-3 text-xs font-medium transition ${
                active
                  ? 'border-primary bg-primary-container/80 font-semibold text-primary'
                  : 'border-border bg-bg text-muted-fg hover:text-fg'
              }`}
            >
              {st !== 'ALL' && (
                <span
                  className="h-2 w-2 rounded-full"
                  style={{ backgroundColor: STATUS_COLORS[st] }}
                  aria-hidden="true"
                />
              )}
              <span>{st === 'ALL' ? strings.filterAll : strings.statusLabels[st]}</span>
            </button>
          );
        })}
      </div>

      {/* Popular #tag chips */}
      {popularTags.length > 0 && (
        <div className="no-scrollbar flex items-center gap-1.5 overflow-x-auto pt-0.5">
          {popularTags.map((tag) => {
            const active = filter.selectedTag?.toLowerCase() === tag.toLowerCase();
            return (
              <button
                key={tag}
                type="button"
                data-testid={`popular_tag_${tag.toLowerCase().replace(/\s+/g, '_')}`}
                onClick={() =>
                  setFilter((prev) => ({
                    ...prev,
                    selectedTag: active ? null : tag,
                    searchScope: active ? prev.searchScope : 'TAG',
                    searchQuery: active ? '' : tag
                  }))
                }
                className={`flex min-h-[32px] shrink-0 items-center gap-1 rounded-full px-2.5 text-xs font-medium transition ${
                  active
                    ? 'bg-primary text-on-primary'
                    : 'bg-primary-container/50 text-primary hover:bg-primary-container'
                }`}
              >
                <Hash className="h-3 w-3" aria-hidden="true" />
                <span>{tag}</span>
              </button>
            );
          })}
        </div>
      )}

      {/* Synchronized Result Counter + Active Filter Badges */}
      <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border/60 pt-1.5 text-[11px] text-muted-fg">
        <span data-testid="filter_results_count" className="font-semibold text-fg">
          {strings.showingResultsPrefix} {filteredAnimals.length} {strings.showingResultsOf}{' '}
          {animals.length}
        </span>

        <div className="flex flex-wrap items-center gap-1.5">
          {selectedVolunteer && (
            <button
              type="button"
              onClick={() =>
                setFilter((prev) => ({
                  ...prev,
                  selectedVolunteerUid: null,
                  volunteerQuery: ''
                }))
              }
              className="inline-flex items-center gap-1 rounded-full bg-primary-container px-2 py-0.5 text-[11px] font-semibold text-primary"
            >
              <span className="max-w-[160px] truncate">{selectedVolunteer.formattedLabel}</span>
              <X className="h-3 w-3" />
            </button>
          )}
          {filter.myPetsOnly && (
            <button
              type="button"
              onClick={() => setFilter((prev) => ({ ...prev, myPetsOnly: false }))}
              className="inline-flex items-center gap-1 rounded-full bg-primary-container px-2 py-0.5 text-[11px] font-semibold text-primary"
            >
              <span>{strings.myPetsToggle}</span>
              <X className="h-3 w-3" />
            </button>
          )}
          {filter.sterilizationStatus !== 'ALL' && (
            <button
              type="button"
              onClick={() =>
                setFilter((prev) => ({ ...prev, sterilizationStatus: 'ALL' }))
              }
              className="inline-flex items-center gap-1 rounded-full bg-emerald-100 px-2 py-0.5 text-[11px] font-semibold text-emerald-800 dark:bg-emerald-950/60 dark:text-emerald-200"
            >
              <span>{strings.sterilizationFilterLabels[filter.sterilizationStatus]}</span>
              <X className="h-3 w-3" />
            </button>
          )}
        </div>
      </div>
    </div>
  );
};
