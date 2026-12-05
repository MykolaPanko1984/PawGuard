import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { EN_STRINGS } from '../i18n/strings';
import { AnimalMedia, AnimalRecord, REGISTRY_SCOPE_PUBLIC, UserProfile } from '../types/models';

const repoMocks = vi.hoisted(() => ({
  updateAnimalWithMedia: vi.fn(),
  createAnimalWithMedia: vi.fn()
}));

const mockUseApp = vi.fn();

vi.mock('../context/AppContext', () => ({
  useApp: () => mockUseApp()
}));

vi.mock('../firebase/repository', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../firebase/repository')>();
  return {
    ...actual,
    updateAnimalWithMedia: repoMocks.updateAnimalWithMedia,
    createAnimalWithMedia: repoMocks.createAnimalWithMedia
  };
});

import { AnimalEditorModal } from '../components/AnimalEditorModal';

describe('PWA AnimalEditorModal medical card document deletion', () => {
  const profile: UserProfile = {
    id: 'u_vol_1',
    uid: 'u_vol_1',
    displayName: 'Olena',
    email: 'olena@example.org',
    role: 'volunteer',
    status: 'approved',
    statusUpdatedBy: null,
    statusUpdatedAt: null,
    blockReason: null,
    preferredLanguage: 'en',
    createdAt: null,
    updatedAt: null
  };

  const animal: AnimalRecord = {
    id: 'anm_med_1',
    registryScope: REGISTRY_SCOPE_PUBLIC,
    name: 'Rex',
    species: 'DOG',
    status: 'ON_STREET',
    shelterName: '',
    adopterName: '',
    adopterPhone: '',
    adopterAddress: '',
    fosterName: '',
    fosterPhone: '',
    fosterAddress: '',
    age: '3y',
    sex: 'MALE',
    sterilizationStatus: 'unknown',
    tagNumber: '',
    tags: [],
    healthNotes: '',
    vaccinations: [],
    urgentAdoption: false,
    urgentReason: '',
    latitude: 50.45,
    longitude: 30.52,
    locationLabel: 'Kyiv',
    medicalCardName: 'vet_card.pdf',
    medicalCardMimeType: 'application/pdf',
    medicalCardSummary: 'Vaccinated and healthy',
    coverPhotoBase64: null,
    photoCount: 0,
    videoCount: 0,
    videoLink: null,
    createdByUid: 'u_vol_1',
    createdByName: 'Olena',
    createdByEmail: 'olena@example.org',
    createdByApprovedUser: true,
    updatedByUid: 'u_vol_1',
    updatedByName: 'Olena',
    createdAt: null,
    updatedAt: null,
    updateHistory: []
  };

  const existingMedia: AnimalMedia[] = [
    {
      id: 'med_1',
      animalId: animal.id,
      registryScope: REGISTRY_SCOPE_PUBLIC,
      mediaType: 'MEDICAL_CARD',
      fileName: 'vet_card.pdf (1/2)',
      mimeType: 'application/pdf',
      dataBase64: null,
      externalUrl: null,
      localUri: null,
      durationSec: null,
      uploadedByUid: 'u_vol_1',
      createdAt: null
    },
    {
      id: 'med_2',
      animalId: animal.id,
      registryScope: REGISTRY_SCOPE_PUBLIC,
      mediaType: 'MEDICAL_CARD',
      fileName: 'vet_card.pdf (2/2)',
      mimeType: 'application/pdf',
      dataBase64: null,
      externalUrl: null,
      localUri: null,
      durationSec: null,
      uploadedByUid: 'u_vol_1',
      createdAt: null
    }
  ];

  beforeEach(() => {
    vi.clearAllMocks();
    window.sessionStorage.clear();
    repoMocks.updateAnimalWithMedia.mockResolvedValue(undefined);
    mockUseApp.mockReturnValue({
      firebase: { db: {} },
      profile,
      isAdmin: false,
      canWrite: true,
      strings: EN_STRINGS,
      showToast: vi.fn()
    });
  });

  it('allows deleting individual medical card docs and clears metadata when all are removed', async () => {
    const onSaved = vi.fn();
    render(
      <AnimalEditorModal
        existingAnimal={animal}
        existingPhotos={existingMedia}
        onClose={vi.fn()}
        onSaved={onSaved}
      />
    );

    expect(screen.getByTestId('editor_medcard_section')).toBeInTheDocument();
    expect(screen.getByTestId('editor_existing_medcard_0')).toBeInTheDocument();
    expect(screen.getByTestId('editor_existing_medcard_1')).toBeInTheDocument();

    // Remove first medical doc -> second doc remains
    fireEvent.click(screen.getByTestId('editor_remove_existing_medcard_0'));
    expect(screen.getByTestId('editor_existing_medcard_0')).toBeInTheDocument();
    expect(screen.queryByTestId('editor_existing_medcard_1')).not.toBeInTheDocument();

    // Remove remaining medical doc -> entire medical card section disappears
    fireEvent.click(screen.getByTestId('editor_remove_existing_medcard_0'));
    expect(screen.queryByTestId('editor_medcard_section')).not.toBeInTheDocument();

    // Save -> passes both removed doc IDs and clearMedicalCard: true
    fireEvent.click(screen.getByTestId('editor_save_button'));
    await waitFor(() => expect(repoMocks.updateAnimalWithMedia).toHaveBeenCalledTimes(1));
    const callArgs = repoMocks.updateAnimalWithMedia.mock.calls[0];
    expect(callArgs[3]).toMatchObject({ clearMedicalCard: true });
    expect(callArgs[7]).toEqual(['med_1', 'med_2']);
    expect(onSaved).toHaveBeenCalledWith(animal.id);
  });
});
