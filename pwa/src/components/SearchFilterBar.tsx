import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertTriangle,
  ArrowUpDown,
  ChevronDown,
  ChevronUp,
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
  AnimalSex,
  AnimalSortOption,
  AnimalSpecies,
  AnimalStatus,
  SearchScope,
  STATUS_COLORS,
  SterilizationFilter,
  extractPopularTags
} from '../types/models';
import { SexSymbolIcon } from './SexSymbolIcon';

const SCOPES: SearchScope[] = ['ALL', 'TAG', 'NAME', 'LOCATION'];
const STATUSES: Array<AnimalStatus | 'ALL'> = [
  'ALL',
  'ON_STREET',
  'IN_SHELTER',
  'IN_FOSTER',
  'PLACED'
];
const SPECIES_OPTIONS: Array<AnimalSpecies | 'ALL'> = ['ALL', 'DOG', 'CAT'];
const SEX_OPTIONS: AnimalSex[] = ['MALE', 'FEMALE', 'UNKNOWN'];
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
  // Start minimized by default on both Map and Animals list so the map and pet list stay unobstructed until user taps the extend arrow.
  const [filtersExpanded, setFiltersExpanded] = useState(false);
  const volunteerTriggerRef = useRef<HTMLButtonElement | null>(null);
  const volunteerPopoverRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!volunteerOpen) return;
    const handleOutsideClick = (event: MouseEvent) => {
      const target = event.target as Node;
      const inTrigger = volunteerTriggerRef.current?.contains(target) ?? false;
      const inPopover = volunteerPopoverRef.current?.contains(target) ?? false;
      if (!inTrigger && !inPopover) {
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

  const showFilterRows = filtersExpanded;
  const chipRowClass = compact
    ? 'flex flex-wrap items-center gap-1.5'
    : 'no-scrollbar flex items-center gap-1.5 overflow-x-auto pb-0.5';

  const stopMapGesturePropagation = compact
    ? {
        onTouchStart: (e: React.TouchEvent) => e.stopPropagation(),
        onMouseDown: (e: React.MouseEvent) => e.stopPropagation(),
        onWheel: (e: React.WheelEvent) => e.stopPropagation()
      }
    : {};

  return (
    <div
      data-testid="unified_search_bar"
      {...stopMapGesturePropagation}
      className={`space-y-2 ${
        compact
          ? 'relative rounded-2xl border border-border/80 bg-surface/95 p-2.5 shadow-md backdrop-blur-md'
          : 'border-b border-border bg-surface px-3 py-2.5 sm:px-4 sm:py-3'
      }`}
    >
      {/* Search Input + Reset + Collapse/Expand Filter Arrow */}
      <div className="flex min-w-0 items-center gap-2">
        <div className="relative min-w-0 flex-1">
          <Search
            className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-fg"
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
            className={`${
              compact ? 'h-[42px] pl-9 pr-9 text-[16px] sm:text-sm' : 'min-h-[48px] pl-10 pr-10 text-base'
            } w-full rounded-xl border border-border bg-bg text-fg placeholder:text-xs placeholder:text-muted-fg focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/20 sm:placeholder:text-sm`}
          />
          {filter.searchQuery && (
            <button
              type="button"
              aria-label={strings.clearFilters}
              onClick={() =>
                setFilter((prev) => ({ ...prev, searchQuery: '', selectedTag: null }))
              }
              className="absolute right-1 top-1/2 flex h-8 w-8 -translate-y-1/2 items-center justify-center rounded-full text-muted-fg hover:bg-surface-variant"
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
            aria-label={strings.resetFiltersAction}
            title={strings.resetFiltersAction}
            className={`flex ${
              compact ? 'h-[42px] px-2.5' : 'min-h-[48px] px-3'
            } shrink-0 items-center gap-1.5 rounded-xl border border-border bg-surface-variant text-xs font-semibold text-fg hover:bg-border/60`}
          >
            <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
            <span className="hidden sm:inline">{strings.resetFiltersAction}</span>
          </button>
        )}

        <button
          type="button"
          data-testid={compact ? 'map_filters_toggle_btn' : 'list_filters_toggle_btn'}
          aria-expanded={filtersExpanded}
          aria-label={strings.toggleFiltersLabel}
          title={strings.toggleFiltersLabel}
          onClick={() => {
            setFiltersExpanded((prev) => {
              if (prev) setVolunteerOpen(false);
              return !prev;
            });
          }}
          className={`flex ${
            compact ? 'h-[42px]' : 'min-h-[48px]'
          } shrink-0 items-center justify-center gap-1 rounded-xl border px-2.5 text-xs font-bold transition ${
            filtersExpanded || activeFilterCount > 0
              ? 'border-primary/40 bg-primary-container text-primary'
              : 'border-border bg-bg text-fg hover:bg-surface-variant'
          }`}
        >
          {!filtersExpanded && activeFilterCount > 0 && (
            <span
              data-testid={compact ? 'map_filters_active_badge' : 'list_filters_active_badge'}
              className="rounded-full bg-primary px-1.5 py-0.5 text-[10px] font-bold leading-none text-on-primary"
            >
              {activeFilterCount}
            </span>
          )}
          {filtersExpanded ? (
            <ChevronUp className="h-4 w-4" aria-hidden="true" />
          ) : (
            <ChevronDown className="h-4 w-4" aria-hidden="true" />
          )}
        </button>
      </div>

      {/* Collapsible Filter Rows (minimized by default on both Map and Animals list) */}
      {showFilterRows && (
        <div
          data-testid={compact ? 'map_filters_panel' : 'list_filters_panel'}
          className={`space-y-2 ${
            volunteerOpen
              ? 'overflow-visible pt-0.5'
              : compact
                ? 'max-h-[56dvh] overflow-y-auto overscroll-contain pt-0.5'
                : 'max-h-[46dvh] overflow-y-auto overscroll-contain pt-0.5'
          }`}
        >
          {/* Volunteer Picker + My Pets + Sort — strictly one compact row */}
          <div
            data-testid="volunteer_mypets_sort_row"
            className="flex min-w-0 flex-nowrap items-center gap-1.5"
          >
            {/* Searchable Volunteer Selector */}
            <div className="relative min-w-0 flex-1">
              <button
                ref={volunteerTriggerRef}
                type="button"
                data-testid="volunteer_filter_button"
                aria-expanded={volunteerOpen}
                aria-haspopup="listbox"
                onClick={() => setVolunteerOpen((prev) => !prev)}
                className={`flex min-h-[38px] w-full min-w-0 items-center justify-between gap-1 rounded-xl border px-2 text-[11px] font-semibold transition sm:px-3 sm:text-xs ${
                  volunteerActive
                    ? 'border-primary bg-primary-container text-primary shadow-sm'
                    : 'border-border bg-bg text-fg hover:bg-surface-variant'
                }`}
              >
                <User className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                <span className="min-w-0 flex-1 truncate text-left">{volunteerButtonLabel}</span>
                <ChevronDown
                  className={`h-3.5 w-3.5 shrink-0 transition-transform ${
                    volunteerOpen ? 'rotate-180' : ''
                  }`}
                  aria-hidden="true"
                />
              </button>

              {volunteerOpen && (
                <div
                  ref={volunteerPopoverRef}
                  data-testid="volunteer_picker_popover"
                  className="absolute left-0 top-full z-[520] mt-1.5 w-72 max-w-[calc(100vw-2rem)] rounded-2xl border border-border bg-surface p-2.5 shadow-xl"
                >
                  <div className="relative">
                    <Search
                      className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-muted-fg"
                      aria-hidden="true"
                    />
                    <input
                      type="text"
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
                                ? 'bg-primary font-semibold text-on-primary'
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
              className={`flex min-h-[38px] shrink-0 items-center gap-1 whitespace-nowrap rounded-xl border px-2 text-[11px] font-semibold transition sm:px-3 sm:text-xs ${
                filter.myPetsOnly
                  ? 'border-primary bg-primary text-on-primary shadow-sm'
                  : 'border-border bg-bg text-fg hover:bg-surface-variant'
              }`}
            >
              <Heart className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              <span>{strings.myPetsToggle}</span>
            </button>

            {/* Sort Selector */}
            <label className="relative flex min-h-[38px] min-w-0 max-w-[128px] shrink items-center gap-1 rounded-xl border border-border bg-bg px-2 text-[11px] font-semibold text-fg sm:max-w-none sm:px-2.5 sm:text-xs">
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
                className="min-h-[36px] w-full min-w-0 truncate bg-transparent pr-0.5 text-[11px] font-semibold text-fg focus:outline-none sm:text-xs"
              >
                {SORT_OPTIONS.map((opt) => (
                  <option key={opt} value={opt}>
                    {strings.sortLabels[opt]}
                  </option>
                ))}
              </select>
            </label>
          </div>

          {/* Sterilization 4-way Filter Row */}
          <div className={chipRowClass}>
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
                  className={`min-h-[32px] shrink-0 rounded-full border px-2.5 text-xs font-semibold transition ${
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
          <div className={chipRowClass}>
            {SCOPES.map((scope) => {
              const active = filter.searchScope === scope;
              return (
                <button
                  key={scope}
                  type="button"
                  data-testid={`scope_chip_${scope.toLowerCase()}`}
                  onClick={() => setFilter((prev) => ({ ...prev, searchScope: scope }))}
                  className={`min-h-[32px] shrink-0 rounded-full px-2.5 text-xs font-semibold transition ${
                    active
                      ? 'bg-primary text-on-primary shadow-sm'
                      : 'bg-surface-variant text-muted-fg hover:text-fg'
                  }`}
                >
                  {strings.scopeLabels[scope]}
                </button>
              );
            })}

            <span className="mx-0.5 h-4 w-px shrink-0 bg-border" aria-hidden="true" />

            {/* Urgent toggle */}
            <button
              type="button"
              data-testid="urgent_filter_chip"
              onClick={() => setFilter((prev) => ({ ...prev, urgentOnly: !prev.urgentOnly }))}
              className={`flex min-h-[32px] shrink-0 items-center gap-1 rounded-full px-2.5 text-xs font-semibold transition ${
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
              className={`flex min-h-[32px] shrink-0 items-center gap-1 rounded-full px-2.5 text-xs font-semibold transition ${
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
                  className={`min-h-[32px] shrink-0 rounded-full px-2.5 text-xs font-semibold transition ${
                    active
                      ? 'bg-primary-container text-primary ring-1 ring-primary'
                      : 'bg-surface-variant text-muted-fg hover:text-fg'
                  }`}
                >
                  {strings.speciesLabels[sp]}
                </button>
              );
            })}

            <span className="mx-0.5 h-4 w-px shrink-0 bg-border" aria-hidden="true" />

            {/* Sex filter */}
            {SEX_OPTIONS.map((sx) => {
              const active = filter.sex === sx;
              const activeStyle =
                sx === 'MALE'
                  ? 'bg-sky-600 text-white shadow-sm'
                  : sx === 'FEMALE'
                    ? 'bg-rose-600 text-white shadow-sm'
                    : 'bg-slate-600 text-white shadow-sm';
              return (
                <button
                  key={sx}
                  type="button"
                  data-testid={`sex_filter_${sx.toLowerCase()}`}
                  onClick={() =>
                    setFilter((prev) => ({ ...prev, sex: prev.sex === sx ? 'ALL' : sx }))
                  }
                  className={`inline-flex min-h-[32px] shrink-0 items-center gap-1 rounded-full px-2.5 text-xs font-semibold transition ${
                    active
                      ? activeStyle
                      : 'bg-surface-variant text-muted-fg hover:text-fg'
                  }`}
                >
                  <SexSymbolIcon sex={sx} className="h-3 w-3 shrink-0" />
                  <span>{strings.sexLabels[sx]}</span>
                </button>
              );
            })}
          </div>

          {/* Status chips */}
          <div className={chipRowClass}>
            {STATUSES.map((st) => {
              const active = filter.status === st;
              return (
                <button
                  key={st}
                  type="button"
                  onClick={() => setFilter((prev) => ({ ...prev, status: st }))}
                  className={`flex min-h-[32px] shrink-0 items-center gap-1.5 rounded-full border px-2.5 text-xs font-medium transition ${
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
            <div className={chipRowClass}>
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
                    className={`flex min-h-[30px] shrink-0 items-center gap-1 rounded-full px-2.5 text-xs font-medium transition ${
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
          {filter.sex !== 'ALL' && (
            <button
              type="button"
              data-testid="active_sex_filter_pill"
              onClick={() => setFilter((prev) => ({ ...prev, sex: 'ALL' }))}
              className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[11px] font-semibold ${
                filter.sex === 'MALE'
                  ? 'bg-sky-100 text-sky-800 dark:bg-sky-950/60 dark:text-sky-200'
                  : filter.sex === 'FEMALE'
                    ? 'bg-rose-100 text-rose-800 dark:bg-rose-950/60 dark:text-rose-200'
                    : 'bg-surface-variant text-fg'
              }`}
            >
              <SexSymbolIcon sex={filter.sex} className="h-3 w-3 shrink-0" />
              <span>{strings.sexLabels[filter.sex]}</span>
              <X className="h-3 w-3" />
            </button>
          )}
        </div>
      </div>
    </div>
  );
};
