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

describe('PWA AnimalEditorModal photo replacement, legacy cover, and save error recovery', () => {
  const collaboratorProfile: UserProfile = {
    id: 'u_vol_2',
    uid: 'u_vol_2',
    displayName: 'Taras',
    email: 'taras@example.org',
    role: 'volunteer',
    status: 'approved',
    statusUpdatedBy: null,
    statusUpdatedAt: null,
    blockReason: null,
    preferredLanguage: 'en',
    createdAt: null,
    updatedAt: null
  };

  const baseAnimal: AnimalRecord = {
    id: 'anm_photo_1',
    registryScope: REGISTRY_SCOPE_PUBLIC,
    name: 'Patron',
    species: 'DOG',
    status: 'ON_STREET',
    shelterName: '',
    adopterName: '',
    adopterPhone: '',
    adopterAddress: '',
    fosterName: '',
    fosterPhone: '',
    fosterAddress: '',
    age: '2y',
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
    medicalCardName: null,
    medicalCardMimeType: null,
    medicalCardSummary: null,
    coverPhotoBase64: 'COVER_A',
    photoCount: 3,
    videoCount: 0,
    videoLink: null,
    createdByUid: 'u_vol_1', // Created by another volunteer
    createdByName: 'Olena',
    createdByEmail: 'olena@example.org',
    createdByApprovedUser: true,
    updatedByUid: 'u_vol_1',
    updatedByName: 'Olena',
    createdAt: null,
    updatedAt: null,
    updateHistory: []
  };

  const makePhoto = (id: string, base64: string): AnimalMedia => ({
    id,
    animalId: baseAnimal.id,
    registryScope: REGISTRY_SCOPE_PUBLIC,
    mediaType: 'PHOTO',
    fileName: `${id}.jpg`,
    mimeType: 'image/jpeg',
    dataBase64: base64,
    externalUrl: null,
    localUri: null,
    durationSec: null,
    uploadedByUid: 'u_vol_1',
    createdAt: null
  });

  const showToast = vi.fn();

  beforeEach(() => {
    vi.clearAllMocks();
    window.sessionStorage.clear();
    Element.prototype.scrollTo = vi.fn();
    repoMocks.updateAnimalWithMedia.mockResolvedValue(undefined);
    mockUseApp.mockReturnValue({
      firebase: { db: {} },
      profile: collaboratorProfile,
      isAdmin: false,
      canWrite: true,
      strings: EN_STRINGS,
      showToast
    });
  });

  it('allows collaborator volunteer to delete 1 of 3 existing photos and upload a replacement photo', async () => {
    const replacementDraft: PendingPhotoDraft = {
      id: 'new_1',
      fileName: 'replacement.jpg',
      mimeType: 'image/jpeg',
      galleryBase64: 'NEW_GALLERY_PHOTO',
      coverBase64: 'NEW_COVER_PHOTO'
    };
    compressionMocks.compressPhotoBatchSequentially.mockResolvedValue([replacementDraft]);

    const existingPhotos: AnimalMedia[] = [
      makePhoto('ph_1', 'PHOTO_1'),
      makePhoto('ph_2', 'PHOTO_2'),
      makePhoto('ph_3', 'PHOTO_3'),
      {
        id: 'med_1',
        animalId: baseAnimal.id,
        registryScope: REGISTRY_SCOPE_PUBLIC,
        mediaType: 'MEDICAL_CARD',
        fileName: 'vet.pdf',
        mimeType: 'application/pdf',
        dataBase64: null,
        externalUrl: null,
        localUri: null,
        durationSec: null,
        uploadedByUid: 'u_vol_1',
        createdAt: null
      }
    ];

    const onSaved = vi.fn();
    render(
      <AnimalEditorModal
        existingAnimal={baseAnimal}
        existingPhotos={existingPhotos}
        onClose={vi.fn()}
        onSaved={onSaved}
      />
    );

    // At 3/3 photos, photo picker is hidden until one is removed
    expect(screen.queryByTestId('editor_photo_input')).not.toBeInTheDocument();

    // Collaborator volunteer (not original creator) can delete photo #1 on active (non-PLACED) pet
    fireEvent.click(screen.getByTestId('editor_remove_existing_photo_0'));

    // Removing 1 photo frees 1 slot (2/3) so photo picker appears
    const photoInput = screen.getByTestId('editor_photo_input');
    const file = new File(['img'], 'replacement.jpg', { type: 'image/jpeg' });
    fireEvent.change(photoInput, { target: { files: [file] } });

    await waitFor(() =>
      expect(compressionMocks.compressPhotoBatchSequentially).toHaveBeenCalledWith([file], 1)
    );

    // Save -> replacement photo MUST be included (not dropped by stale existingPhotos.length cap!)
    fireEvent.click(screen.getByTestId('editor_save_button'));
    await waitFor(() => expect(repoMocks.updateAnimalWithMedia).toHaveBeenCalledTimes(1));

    const callArgs = repoMocks.updateAnimalWithMedia.mock.calls[0];
    expect(callArgs[4]).toEqual([replacementDraft]); // newPhotos
    expect(callArgs[5]).toBe(2); // remainingExistingPhotos count
    expect(callArgs[7]).toEqual(['ph_1']); // removedMediaIds
    expect(callArgs[8]).toBe('PHOTO_2'); // promoted next cover photo
    expect(onSaved).toHaveBeenCalledWith(baseAnimal.id);
  });

  it('displays and allows removing a legacy cover-only photo without invalid /media/cover delete', async () => {
    const legacyAnimal: AnimalRecord = {
      ...baseAnimal,
      photoCount: 1,
      coverPhotoBase64: 'LEGACY_COVER_ONLY'
    };
    const onSaved = vi.fn();

    render(
      <AnimalEditorModal
        existingAnimal={legacyAnimal}
        existingPhotos={[]}
        onClose={vi.fn()}
        onSaved={onSaved}
      />
    );

    expect(screen.getByTestId('editor_legacy_cover_tile')).toBeInTheDocument();
    fireEvent.click(screen.getByTestId('editor_remove_legacy_cover'));
    expect(screen.queryByTestId('editor_legacy_cover_tile')).not.toBeInTheDocument();

    fireEvent.click(screen.getByTestId('editor_save_button'));
    await waitFor(() => expect(repoMocks.updateAnimalWithMedia).toHaveBeenCalledTimes(1));

    const callArgs = repoMocks.updateAnimalWithMedia.mock.calls[0];
    expect(callArgs[5]).toBe(0); // existingPhotosEffectiveCount
    expect(callArgs[7]).toEqual([]); // no bogus 'cover' media doc delete
    expect(callArgs[8]).toBeNull(); // coverPhotoOverride clears coverPhotoBase64
    expect(onSaved).toHaveBeenCalledWith(legacyAnimal.id);
  });

  it('shows friendly permission error on save failure and lets user go back keeping previous data', async () => {
    repoMocks.updateAnimalWithMedia.mockRejectedValue(
      Object.assign(new Error('Missing or insufficient permissions.'), {
        code: 'permission-denied'
      })
    );

    const onClose = vi.fn();
    const onSaved = vi.fn();

    render(
      <AnimalEditorModal
        existingAnimal={baseAnimal}
        existingPhotos={[makePhoto('ph_1', 'PHOTO_1')]}
        onClose={onClose}
        onSaved={onSaved}
      />
    );

    fireEvent.click(screen.getByTestId('editor_save_button'));

    const alert = await screen.findByTestId('editor_form_error');
    expect(alert).toHaveTextContent(EN_STRINGS.savePermissionDeniedError);
    expect(onSaved).not.toHaveBeenCalled();
    expect(showToast).toHaveBeenCalledWith(EN_STRINGS.savePermissionDeniedError);

    // User clicks Back button in the error banner -> clears draft and returns to previous page
    fireEvent.click(screen.getByTestId('editor_error_back_button'));
    expect(onClose).toHaveBeenCalledTimes(1);
    expect(window.sessionStorage.getItem(`pawguard_draft_edit_${baseAnimal.id}`)).toBeNull();
  });
});
