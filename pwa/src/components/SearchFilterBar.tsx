import React, { useMemo } from 'react';
import { AlertTriangle, Hash, RotateCcw, Search, X } from 'lucide-react';
import { useApp } from '../context/AppContext';
import {
  AnimalSpecies,
  AnimalStatus,
  SearchScope,
  STATUS_COLORS,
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

export const SearchFilterBar: React.FC<{
  compact?: boolean;
  searchInputTestId?: string;
}> = ({ compact = false, searchInputTestId = 'animals_search_input' }) => {
  const { animals, filter, setFilter, clearFilters, strings } = useApp();

  const popularTags = useMemo(() => extractPopularTags(animals, 8), [animals]);

  const hasActiveFilters =
    filter.searchQuery.trim().length > 0 ||
    filter.searchScope !== 'ALL' ||
    filter.selectedTag !== null ||
    filter.status !== 'ALL' ||
    filter.species !== 'ALL' ||
    filter.urgentOnly ||
    filter.unverifiedOnly;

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

        {hasActiveFilters && (
          <button
            type="button"
            onClick={clearFilters}
            data-testid="clear_filters_button"
            className="flex min-h-[48px] shrink-0 items-center gap-1.5 rounded-xl border border-border bg-surface-variant px-3 text-xs font-semibold text-fg hover:bg-border/60"
          >
            <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
            <span className="hidden sm:inline">{strings.clearFilters}</span>
          </button>
        )}
      </div>

      {/* Scope chips */}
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
    </div>
  );
};
