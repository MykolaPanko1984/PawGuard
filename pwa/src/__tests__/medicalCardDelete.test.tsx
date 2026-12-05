import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { EN_STRINGS } from '../i18n/strings';
import {
  AnimalMedia,
  AnimalRecord,
  PendingPhotoDraft,
  REGISTRY_SCOPE_PUBLIC,
  UserProfile
} from '../types/models';

const repoMocks = vi.hoisted(() => ({
  updateAnimalWithMedia: vi.fn(),
  createAnimalWithMedia: vi.fn()
}));

const compressionMocks = vi.hoisted(() => ({
  compressPhotoBatchSequentially: vi.fn()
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

vi.mock('../utils/imageCompression', () => ({
  compressPhotoBatchSequentially: compressionMocks.compressPhotoBatchSequentially
}));

import { AnimalEditorModal } from '../components/AnimalEditorModal';

describe('PWA AnimalEditorModal medical card image upload & deletion', () => {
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
    repoMocks.createAnimalWithMedia.mockResolvedValue('anm_new_med');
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

    // Remove remaining medical doc -> thumbnails & summary clear, picker stays visible to upload new doc
    fireEvent.click(screen.getByTestId('editor_remove_existing_medcard_0'));
    expect(screen.queryByTestId('editor_existing_medcard_0')).not.toBeInTheDocument();
    expect(screen.queryByTestId('editor_medcard_summary')).not.toBeInTheDocument();
    expect(screen.getByTestId('editor_medcard_input')).toBeInTheDocument();

    // Save -> passes both removed doc IDs and clearMedicalCard: true
    fireEvent.click(screen.getByTestId('editor_save_button'));
    await waitFor(() => expect(repoMocks.updateAnimalWithMedia).toHaveBeenCalledTimes(1));
    const callArgs = repoMocks.updateAnimalWithMedia.mock.calls[0];
    expect(callArgs[3]).toMatchObject({ clearMedicalCard: true });
    expect(callArgs[7]).toEqual(['med_1', 'med_2']);
    expect(callArgs[9]).toEqual([]);
    expect(onSaved).toHaveBeenCalledWith(animal.id);
  });

  it('allows adding medical card images when editing an animal with no existing medical card', async () => {
    const medDraft: PendingPhotoDraft = {
      id: 'med_new_1',
      fileName: 'vaccine_passport.jpg',
      mimeType: 'image/jpeg',
      galleryBase64: 'MED_CARD_GALLERY_BASE64',
      coverBase64: 'MED_CARD_THUMB_BASE64'
    };
    compressionMocks.compressPhotoBatchSequentially.mockResolvedValue([medDraft]);

    const animalNoMed: AnimalRecord = {
      ...animal,
      medicalCardName: null,
      medicalCardMimeType: null,
      medicalCardSummary: null
    };
    const onSaved = vi.fn();

    render(
      <AnimalEditorModal
        existingAnimal={animalNoMed}
        existingPhotos={[]}
        onClose={vi.fn()}
        onSaved={onSaved}
      />
    );

    // Medical card section & upload input are immediately visible even when animal has no medical docs yet
    expect(screen.getByTestId('editor_medcard_section')).toBeInTheDocument();
    const medInput = screen.getByTestId('editor_medcard_input');
    const file = new File(['med'], 'vaccine_passport.jpg', { type: 'image/jpeg' });
    fireEvent.change(medInput, { target: { files: [file] } });

    await waitFor(() =>
      expect(compressionMocks.compressPhotoBatchSequentially).toHaveBeenCalledWith([file], 5)
    );
    expect(screen.getByTestId('editor_new_medcard_0')).toBeInTheDocument();

    fireEvent.click(screen.getByTestId('editor_save_button'));
    await waitFor(() => expect(repoMocks.updateAnimalWithMedia).toHaveBeenCalledTimes(1));

    const callArgs = repoMocks.updateAnimalWithMedia.mock.calls[0];
    expect(callArgs[3]).toMatchObject({ clearMedicalCard: false });
    expect(callArgs[4]).toEqual([]); // pet photos untouched
    expect(callArgs[9]).toEqual([medDraft]); // newMedicalDocs passed separately
    expect(onSaved).toHaveBeenCalledWith(animalNoMed.id);
  });

  it('allows attaching medical card images when creating a new animal', async () => {
    const medDraft: PendingPhotoDraft = {
      id: 'med_create_1',
      fileName: 'clinic_note.jpg',
      mimeType: 'image/jpeg',
      galleryBase64: 'CLINIC_NOTE_BASE64',
      coverBase64: 'CLINIC_NOTE_THUMB'
    };
    compressionMocks.compressPhotoBatchSequentially.mockResolvedValue([medDraft]);

    const onSaved = vi.fn();
    render(
      <AnimalEditorModal
        existingAnimal={null}
        existingPhotos={[]}
        onClose={vi.fn()}
        onSaved={onSaved}
      />
    );

    fireEvent.change(screen.getByTestId('editor_name_input'), { target: { value: 'Murchyk' } });
    const file = new File(['note'], 'clinic_note.jpg', { type: 'image/jpeg' });
    fireEvent.change(screen.getByTestId('editor_medcard_input'), { target: { files: [file] } });

    await waitFor(() => expect(screen.getByTestId('editor_new_medcard_0')).toBeInTheDocument());

    fireEvent.click(screen.getByTestId('editor_save_button'));
    await waitFor(() => expect(repoMocks.createAnimalWithMedia).toHaveBeenCalledTimes(1));

    const callArgs = repoMocks.createAnimalWithMedia.mock.calls[0];
    expect(callArgs[3]).toEqual([]); // pet photos empty
    expect(callArgs[5]).toEqual([medDraft]); // newMedicalDocs attached
    expect(onSaved).toHaveBeenCalledWith('anm_new_med');
  });
});
