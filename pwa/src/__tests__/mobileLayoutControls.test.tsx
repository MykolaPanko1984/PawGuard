import { describe, expect, it, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { INITIAL_FILTER_STATE } from '../types/models';
import { EN_STRINGS, UK_STRINGS } from '../i18n/strings';

const { mockUseApp } = vi.hoisted(() => ({
  mockUseApp: vi.fn()
}));

vi.mock('../context/AppContext', () => ({
  useApp: () => mockUseApp()
}));

import { SearchFilterBar } from '../components/SearchFilterBar';
import { AnimalEditorModal } from '../components/AnimalEditorModal';

describe('Mobile layout safeguards: tag input overflow, collapsible list filters, and single-row volunteer/my-pets/sort bar', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('collapses Animals list filters by default with arrow toggle, active count badge, and single-row volunteer/my-pets/sort controls', () => {
    mockUseApp.mockReturnValue({
      animals: [],
      filteredAnimals: [],
      availableVolunteers: [
        {
          uid: 'u_tetiana',
          displayName: 'Tetiana',
          email: 'testuserchet@gmail.com',
          formattedLabel: 'Tetiana (testuserchet@gmail.com)',
          petCount: 1
        }
      ],
      activeFilterCount: 1,
      isPending: false,
      filter: {
        ...INITIAL_FILTER_STATE,
        selectedVolunteerUid: 'u_tetiana'
      },
      setFilter: vi.fn(),
      clearFilters: vi.fn(),
      strings: UK_STRINGS
    });

    render(<SearchFilterBar searchInputTestId="animals_search_input" />);

    // Animals list filter window starts collapsed so the pets list is not overlapped
    const toggleBtn = screen.getByTestId('list_filters_toggle_btn');
    expect(toggleBtn).toHaveAttribute('aria-expanded', 'false');
    expect(screen.queryByTestId('list_filters_panel')).not.toBeInTheDocument();
    expect(screen.getByTestId('list_filters_active_badge')).toHaveTextContent('1');

    // Expand via arrow -> Volunteer, My Pets, and Sort render on ONE single non-wrapping row
    fireEvent.click(toggleBtn);
    expect(toggleBtn).toHaveAttribute('aria-expanded', 'true');
    expect(screen.getByTestId('list_filters_panel')).toBeInTheDocument();

    const row = screen.getByTestId('volunteer_mypets_sort_row');
    expect(row.className).toContain('flex-nowrap');
    expect(row.className).not.toContain('flex-wrap');

    const volunteerBtn = screen.getByTestId('volunteer_filter_button');
    expect(volunteerBtn.className).toContain('min-w-0');
    const myPetsBtn = screen.getByTestId('my_pets_filter_chip');
    expect(myPetsBtn.className).toContain('whitespace-nowrap');
    expect(myPetsBtn.className).toContain('shrink-0');
    expect(screen.getByTestId('sort_select')).toBeInTheDocument();

    // Collapse again via arrow
    fireEvent.click(toggleBtn);
    expect(toggleBtn).toHaveAttribute('aria-expanded', 'false');
    expect(screen.queryByTestId('list_filters_panel')).not.toBeInTheDocument();
  });

  it('prevents the custom tag input from pushing the Add tag button off-screen on narrow mobile viewports', () => {
    mockUseApp.mockReturnValue({
      firebase: { db: {} },
      profile: { uid: 'u1', displayName: 'Tetiana', email: 'test@example.com', role: 'volunteer', status: 'approved' },
      isAdmin: false,
      isPending: false,
      strings: EN_STRINGS,
      showToast: vi.fn(),
      registerPendingWrite: vi.fn(),
      markPendingWriteCommitted: vi.fn(),
      markPendingWriteFailed: vi.fn()
    });

    render(
      <AnimalEditorModal
        existingAnimal={null}
        existingPhotos={[]}
        onClose={vi.fn()}
        onSaved={vi.fn()}
      />
    );

    const tagRow = screen.getByTestId('editor_custom_tag_row');
    const tagInput = screen.getByTestId('editor_custom_tag_input');
    const addBtn = screen.getByTestId('editor_add_tag_button');

    expect(tagRow.className).toContain('min-w-0');
    expect(tagRow.className).toContain('w-full');
    expect(tagInput.className).toContain('min-w-0');
    expect(tagInput.className).toContain('w-0');
    expect(tagInput.className).toContain('flex-1');
    expect(addBtn.className).toContain('shrink-0');
    expect(addBtn.className).toContain('whitespace-nowrap');
  });
});
