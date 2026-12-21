import React, { useEffect, useRef, useState } from 'react';
import {
  Camera,
  ChevronDown,
  ChevronUp,
  Crosshair,
  FileText,
  Hash,
  Home,
  Lock,
  Mic,
  Plus,
  Sparkles,
  Square,
  Users,
  X
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import {
  AnimalMedia,
  AnimalRecord,
  AnimalSex,
  AnimalSpecies,
  AnimalStatus,
  DEFAULT_LAT,
  DEFAULT_LNG,
  MAX_ANIMAL_TAGS,
  MAX_TAG_NUMBER_LENGTH,
  MAX_MEDICAL_CARD_IMAGES,
  MAX_PET_PHOTOS,
  PRESET_TAGS,
  PendingPhotoDraft,
  SterilizationStatus,
  applyTeamIdToPrivacyState,
  normalizeEarTagId,
  parseTagInputBatch,
  resolveInitialTeamId,
  resolveSterilizationStatus,
  sanitizeAnimalTags,
  syncSterilizationTags
} from '../types/models';
import {
  AnimalEditorPayload,
  createAnimalWithMedia,
  OfflineWriteCallbacks,
  updateAnimalWithMedia
} from '../firebase/repository';
import { compressPhotoBatchSequentially } from '../utils/imageCompression';
import {
  clearEditorDraft,
  loadEditorDraft,
  saveEditorDraft
} from '../utils/ios';
import {
  getPreferredAudioMimeType,
  isTransientOverloadError,
  isWebAiConfigured,
  parseRescueIntakeWithGemini
} from '../firebase/aiIntake';
import { BlobImage } from './BlobImage';
import { mapCenterStorageKey, readSavedMapCenter } from '../utils/mapCenter';

interface EditorDraftState {
  name: string;
  species: AnimalSpecies;
  status: AnimalStatus;
  shelterName: string;
  adopterName: string;
  adopterPhone: string;
  adopterAddress: string;
  fosterName: string;
  fosterPhone: string;
  fosterAddress: string;
  age: string;
  sex: AnimalSex;
  sterilizationStatus: SterilizationStatus;
  tagNumber: string;
  tags: string[];
  healthNotes: string;
  vaccinationsText: string;
  urgentAdoption: boolean;
  urgentReason: string;
  latitude: number;
  longitude: number;
  locationLabel: string;
  teamId: string | null;
  isPrivate: boolean;
}

export const AnimalEditorModal: React.FC<{
  existingAnimal: AnimalRecord | null;
  existingPhotos: AnimalMedia[];
  initialLat?: number;
  initialLng?: number;
  onClose: () => void;
  onSaved: (animalId: string) => void;
}> = ({ existingAnimal, existingPhotos, initialLat, initialLng, onClose, onSaved }) => {
  const {
    firebase,
    user,
    profile,
    isPending,
    isAdmin,
    canWrite,
    teamsMap = new Map(),
    userTeamIds = [],
    userActiveTeams = [],
    strings,
    showToast
  } = useApp();
  const draftKey = existingAnimal ? `edit_${existingAnimal.id}` : 'create_new';
  const activeTeamIdsSet = new Set(userActiveTeams.map((t) => t.id));
  const computedInitialTeamId = isPending
    ? null
    : resolveInitialTeamId(
        userTeamIds,
        activeTeamIdsSet,
        existingAnimal ? existingAnimal.teamId : undefined
      );

  const [form, setForm] = useState<EditorDraftState>(() => {
    const savedMapCenter = readSavedMapCenter(mapCenterStorageKey(user?.uid));
    const fallbackLat = initialLat ?? savedMapCenter?.lat ?? DEFAULT_LAT;
    const fallbackLng = initialLng ?? savedMapCenter?.lng ?? DEFAULT_LNG;
    const savedDraft = loadEditorDraft<Partial<EditorDraftState>>(draftKey);
    if (savedDraft && typeof savedDraft.name === 'string') {
      const restoredTags = Array.isArray(savedDraft.tags) ? savedDraft.tags : [];
      const restoredTeamId = isPending
        ? null
        : savedDraft.teamId !== undefined
          ? savedDraft.teamId
          : computedInitialTeamId;
      const privacyState = applyTeamIdToPrivacyState(
        { teamId: restoredTeamId ?? null, isPrivate: Boolean(savedDraft.isPrivate) },
        restoredTeamId ?? null
      );
      return {
        name: savedDraft.name ?? '',
        species: savedDraft.species ?? 'DOG',
        status: savedDraft.status ?? 'ON_STREET',
        shelterName: savedDraft.shelterName ?? '',
        adopterName: savedDraft.adopterName ?? '',
        adopterPhone: savedDraft.adopterPhone ?? '',
        adopterAddress: savedDraft.adopterAddress ?? '',
        fosterName: savedDraft.fosterName ?? '',
        fosterPhone: savedDraft.fosterPhone ?? '',
        fosterAddress: savedDraft.fosterAddress ?? '',
        age: savedDraft.age ?? '',
        sex: savedDraft.sex ?? 'UNKNOWN',
        sterilizationStatus: resolveSterilizationStatus(savedDraft.sterilizationStatus, restoredTags),
        tagNumber: savedDraft.tagNumber ?? '',
        tags: restoredTags,
        healthNotes: savedDraft.healthNotes ?? '',
        vaccinationsText: savedDraft.vaccinationsText ?? '',
        urgentAdoption: Boolean(savedDraft.urgentAdoption),
        urgentReason: savedDraft.urgentReason ?? '',
        latitude: initialLat ?? savedDraft.latitude ?? fallbackLat,
        longitude: initialLng ?? savedDraft.longitude ?? fallbackLng,
        locationLabel: savedDraft.locationLabel ?? '',
        teamId: privacyState.teamId,
        isPrivate: privacyState.isPrivate
      };
    }
    if (existingAnimal) {
      const privacyState = applyTeamIdToPrivacyState(
        { teamId: existingAnimal.teamId ?? null, isPrivate: Boolean(existingAnimal.isPrivate) },
        existingAnimal.teamId ?? null
      );
      return {
        name: existingAnimal.name,
        species: existingAnimal.species,
        status: existingAnimal.status,
        shelterName: existingAnimal.shelterName,
        adopterName: existingAnimal.adopterName,
        adopterPhone: existingAnimal.adopterPhone,
        adopterAddress: existingAnimal.adopterAddress,
        fosterName: existingAnimal.fosterName,
        fosterPhone: existingAnimal.fosterPhone,
        fosterAddress: existingAnimal.fosterAddress,
        age: existingAnimal.age,
        sex: existingAnimal.sex,
        sterilizationStatus: resolveSterilizationStatus(
          existingAnimal.sterilizationStatus,
          existingAnimal.tags
        ),
        tagNumber: existingAnimal.tagNumber,
        tags: existingAnimal.tags,
        healthNotes: existingAnimal.healthNotes,
        vaccinationsText: existingAnimal.vaccinations.join(', '),
        urgentAdoption: existingAnimal.urgentAdoption,
        urgentReason: existingAnimal.urgentReason,
        latitude: existingAnimal.latitude,
        longitude: existingAnimal.longitude,
        locationLabel: existingAnimal.locationLabel,
        teamId: privacyState.teamId,
        isPrivate: privacyState.isPrivate
      };
    }
    return {
      name: '',
      species: 'DOG',
      status: 'ON_STREET',
      shelterName: '',
      adopterName: '',
      adopterPhone: '',
      adopterAddress: '',
      fosterName: '',
      fosterPhone: '',
      fosterAddress: '',
      age: '',
      sex: 'UNKNOWN',
      sterilizationStatus: 'unknown',
      tagNumber: '',
      tags: [],
      healthNotes: '',
      vaccinationsText: '',
      urgentAdoption: false,
      urgentReason: '',
      latitude: fallbackLat,
      longitude: fallbackLng,
      locationLabel: '',
      teamId: computedInitialTeamId,
      isPrivate: false
    };
  });

  const [detailsExpanded, setDetailsExpanded] = useState<boolean>(
    () => Boolean(existingAnimal?.tagNumber)
  );
  const [confirmMakePublicOpen, setConfirmMakePublicOpen] = useState(false);

  // If teams directory finishes loading after modal mount on a 1-team create, auto-select once
  const autoAppliedTeamRef = useRef(false);
  useEffect(() => {
    if (autoAppliedTeamRef.current || existingAnimal || isPending || isAdmin) return;
    if (form.teamId === null && userActiveTeams.length === 1) {
      const next = resolveInitialTeamId(userTeamIds, new Set(userActiveTeams.map((t) => t.id)));
      if (next) {
        autoAppliedTeamRef.current = true;
        setForm((prev) => (prev.teamId === null ? { ...prev, teamId: next } : prev));
      }
    }
  }, [existingAnimal, isPending, isAdmin, form.teamId, userTeamIds, userActiveTeams]);

  const [draftRestoredNotice] = useState(() => loadEditorDraft<EditorDraftState>(draftKey) !== null);
  const [tagInput, setTagInput] = useState('');
  const [newPhotos, setNewPhotos] = useState<PendingPhotoDraft[]>([]);
  const [newMedicalDocs, setNewMedicalDocs] = useState<PendingPhotoDraft[]>([]);
  const [removedMediaIds, setRemovedMediaIds] = useState<string[]>([]);
  const [legacyCoverRemoved, setLegacyCoverRemoved] = useState(false);
  const [medicalCardCleared, setMedicalCardCleared] = useState(false);
  const [compressing, setCompressing] = useState(false);
  const [compressingMedical, setCompressingMedical] = useState(false);
  const [locating, setLocating] = useState(false);
  const [saving, setSaving] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [nameError, setNameError] = useState<string | null>(null);
  const [tagError, setTagError] = useState<string | null>(null);
  const formScrollRef = useRef<HTMLFormElement | null>(null);

  // Phase 2 Voice / Text AI intake panel state
  const [showAiPanel, setShowAiPanel] = useState(false);
  const [aiNoteText, setAiNoteText] = useState('');
  const [recording, setRecording] = useState(false);
  const [aiBusy, setAiBusy] = useState(false);
  const [aiError, setAiError] = useState<string | null>(null);
  const mediaRecorderRef = useRef<MediaRecorder | null>(null);
  const audioChunksRef = useRef<Blob[]>([]);

  // Persist form draft in sessionStorage to survive iOS camera tab memory eviction
  useEffect(() => {
    saveEditorDraft(draftKey, form);
  }, [draftKey, form]);

  const canEditExistingMedia =
    isAdmin || (canWrite && Boolean(profile) && existingAnimal?.status !== 'PLACED');

  const canDeleteExistingMedia = (m: AnimalMedia) => {
    if (!m.id || m.id === 'cover') return false;
    return canEditExistingMedia;
  };

  const existingPhotoMedia = existingPhotos.filter((m) => m.mediaType === 'PHOTO');
  const hasLegacyCoverOnly =
    existingPhotoMedia.length === 0 &&
    Boolean(existingAnimal?.coverPhotoBase64) &&
    !legacyCoverRemoved;
  const remainingExistingPhotos = existingPhotoMedia.filter(
    (m) => !removedMediaIds.includes(m.id)
  );
  const remainingExistingMedicalDocs = existingPhotos.filter(
    (m) => m.mediaType === 'MEDICAL_CARD' && !removedMediaIds.includes(m.id)
  );

  const existingPhotosEffectiveCount =
    remainingExistingPhotos.length + (hasLegacyCoverOnly ? 1 : 0);
  const totalPhotosCount = existingPhotosEffectiveCount + newPhotos.length;
  const remainingPhotoSlots = Math.max(0, MAX_PET_PHOTOS - totalPhotosCount);
  const totalMedicalDocsCount = remainingExistingMedicalDocs.length + newMedicalDocs.length;
  const remainingMedicalSlots = Math.max(0, MAX_MEDICAL_CARD_IMAGES - totalMedicalDocsCount);

  const handleAddTags = () => {
    const parsed = parseTagInputBatch(tagInput);
    if (parsed.length === 0) return;
    if (form.tags.length >= MAX_ANIMAL_TAGS) {
      setTagError(`Maximum ${MAX_ANIMAL_TAGS} tags allowed`);
      return;
    }
    setTagError(null);
    setForm((prev) => ({
      ...prev,
      tags: sanitizeAnimalTags([...prev.tags, ...parsed])
    }));
    setTagInput('');
  };

  const togglePresetTag = (preset: string) => {
    setForm((prev) => {
      const exists = prev.tags.some((t) => t.toLowerCase() === preset.toLowerCase());
      if (exists) {
        return {
          ...prev,
          tags: prev.tags.filter((t) => t.toLowerCase() !== preset.toLowerCase())
        };
      }
      return {
        ...prev,
        tags: sanitizeAnimalTags([...prev.tags, preset])
      };
    });
  };

  const handlePhotoFilesSelected = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(e.target.files ?? []);
    e.target.value = '';
    if (files.length === 0) return;
    if (remainingPhotoSlots <= 0) {
      showToast(strings.maxPhotosReached);
      return;
    }

    setCompressing(true);
    setErrorMsg(null);
    try {
      const compressed = await compressPhotoBatchSequentially(files, remainingPhotoSlots);
      setNewPhotos((prev) =>
        [...prev, ...compressed].slice(0, Math.max(0, MAX_PET_PHOTOS - existingPhotosEffectiveCount))
      );
    } catch (err: unknown) {
      setErrorMsg((err as { message?: string })?.message ?? 'Image compression failed');
    } finally {
      setCompressing(false);
    }
  };

  const handleMedicalFilesSelected = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(e.target.files ?? []);
    e.target.value = '';
    if (files.length === 0) return;
    if (remainingMedicalSlots <= 0) {
      showToast(strings.maxMedicalDocsReached);
      return;
    }

    setCompressingMedical(true);
    setErrorMsg(null);
    try {
      const compressed = await compressPhotoBatchSequentially(files, remainingMedicalSlots);
      setNewMedicalDocs((prev) =>
        [...prev, ...compressed].slice(
          0,
          Math.max(0, MAX_MEDICAL_CARD_IMAGES - remainingExistingMedicalDocs.length)
        )
      );
      setMedicalCardCleared(false);
    } catch (err: unknown) {
      setErrorMsg((err as { message?: string })?.message ?? 'Image compression failed');
    } finally {
      setCompressingMedical(false);
    }
  };

  const handleUseMyGps = () => {
    if (!navigator.geolocation) {
      showToast(strings.gpsError);
      return;
    }
    setLocating(true);
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        setLocating(false);
        setForm((prev) => ({
          ...prev,
          latitude: Number(pos.coords.latitude.toFixed(6)),
          longitude: Number(pos.coords.longitude.toFixed(6))
        }));
      },
      () => {
        setLocating(false);
        showToast(strings.gpsError);
      },
      { enableHighAccuracy: true, timeout: 10_000 }
    );
  };

  const applyAiResult = async (audioBlob?: Blob | null) => {
    if (!isWebAiConfigured()) {
      setAiError(strings.voiceAiNotConfigured);
      return;
    }
    setAiBusy(true);
    setAiError(null);
    try {
      const parsed = await parseRescueIntakeWithGemini({
        audioBlob,
        textNote: aiNoteText
      });
      setForm((prev) => ({
        ...prev,
        name: parsed.name || prev.name,
        species: parsed.species ?? prev.species,
        status: parsed.status ?? prev.status,
        shelterName: parsed.shelterName || prev.shelterName,
        age: parsed.age || prev.age,
        sex: parsed.sex !== 'UNKNOWN' ? parsed.sex : prev.sex,
        tagNumber: parsed.tagNumber || prev.tagNumber,
        healthNotes: parsed.healthNotes || prev.healthNotes,
        vaccinationsText:
          parsed.vaccinations.length > 0
            ? parsed.vaccinations.join(', ')
            : prev.vaccinationsText,
        urgentAdoption: parsed.urgentAdoption || prev.urgentAdoption,
        urgentReason: parsed.urgentReason || prev.urgentReason,
        locationLabel: parsed.locationLabel || prev.locationLabel
      }));
      if (parsed.rawTranscript) {
        setAiNoteText(parsed.rawTranscript);
      }
      setShowAiPanel(false);
    } catch (err: unknown) {
      setAiError(
        isTransientOverloadError(err)
          ? strings.aiBusyError
          : (err as { message?: string })?.message ?? strings.aiBusyError
      );
    } finally {
      setAiBusy(false);
    }
  };

  const toggleVoiceRecording = async () => {
    if (recording && mediaRecorderRef.current) {
      mediaRecorderRef.current.stop();
      setRecording(false);
      return;
    }

    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === 'undefined') {
      setAiError('Microphone recording is unavailable in this browser. Type or dictate text below.');
      return;
    }

    setAiError(null);
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      const mimeType = getPreferredAudioMimeType();
      const recorder = new MediaRecorder(stream, mimeType ? { mimeType } : undefined);
      audioChunksRef.current = [];

      recorder.ondataavailable = (ev) => {
        if (ev.data.size > 0) audioChunksRef.current.push(ev.data);
      };
      recorder.onstop = () => {
        stream.getTracks().forEach((t) => t.stop());
        const blob = new Blob(audioChunksRef.current, { type: mimeType || 'audio/mp4' });
        void applyAiResult(blob);
      };

      mediaRecorderRef.current = recorder;
      recorder.start();
      setRecording(true);
    } catch {
      setAiError('Microphone permission denied. You can use iPhone keyboard dictation in the box below.');
    }
  };

  const formatSaveError = (err: unknown): string => {
    const code = String((err as { code?: unknown })?.code ?? '').toLowerCase();
    const raw = String((err as { message?: unknown })?.message ?? '').trim();
    const lower = raw.toLowerCase();
    if (
      code.includes('permission-denied') ||
      lower.includes('permission_denied') ||
      lower.includes('permission-denied') ||
      lower.includes('insufficient permissions')
    ) {
      return strings.savePermissionDeniedError;
    }
    return raw ? `${strings.saveFailedPrefix}: ${raw}` : strings.saveFailedPrefix;
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!firebase || !profile) return;
    if (!form.name.trim()) {
      setNameError(strings.nameRequired);
      setErrorMsg(strings.nameRequired);
      formScrollRef.current?.scrollTo({ top: 0, behavior: 'smooth' });
      return;
    }

    setSaving(true);
    setNameError(null);
    setErrorMsg(null);
    saveEditorDraft(draftKey, form);
    const submittedWhileOffline = navigator.onLine === false;
    const writeCallbacks: OfflineWriteCallbacks = {
      onAcknowledged: () => {
        if (submittedWhileOffline) clearEditorDraft(draftKey, form);
      },
      onFailure: (error) => {
        showToast(`${strings.offlineWriteFailed}: ${error.message}`);
      }
    };
    try {
      const payload: AnimalEditorPayload = {
        name: form.name.trim(),
        species: form.species,
        status: form.status,
        shelterName: form.shelterName,
        adopterName: form.status === 'PLACED' ? form.adopterName : '',
        adopterPhone: form.status === 'PLACED' ? form.adopterPhone : '',
        adopterAddress: form.status === 'PLACED' ? form.adopterAddress : '',
        fosterName: form.status === 'IN_FOSTER' ? form.fosterName : '',
        fosterPhone: form.status === 'IN_FOSTER' ? form.fosterPhone : '',
        fosterAddress: form.status === 'IN_FOSTER' ? form.fosterAddress : '',
        age: form.age,
        sex: form.sex,
        sterilizationStatus: form.sterilizationStatus,
        tagNumber: normalizeEarTagId(form.tagNumber) ?? '',
        tags: syncSterilizationTags(sanitizeAnimalTags(form.tags), form.sterilizationStatus),
        healthNotes: form.healthNotes,
        vaccinations: form.vaccinationsText
          .split(/[,;\n]+/)
          .map((v) => v.trim())
          .filter(Boolean),
        urgentAdoption: form.urgentAdoption,
        urgentReason: form.urgentReason,
        latitude: form.latitude,
        longitude: form.longitude,
        locationLabel: form.locationLabel,
        teamId: isPending ? null : form.teamId,
        isPrivate: !isPending && form.teamId !== null ? form.isPrivate : false,
        clearMedicalCard: medicalCardCleared && newMedicalDocs.length === 0
      };

      let savedId: string;
      if (existingAnimal) {
        const removedAnyPhoto =
          legacyCoverRemoved ||
          existingPhotoMedia.some((m) => removedMediaIds.includes(m.id));
        const nextCoverOverride = removedAnyPhoto
          ? (remainingExistingPhotos[0]?.dataBase64 ?? null)
          : undefined;
        await updateAnimalWithMedia(
          firebase.db,
          profile,
          existingAnimal,
          payload,
          newPhotos,
          existingPhotosEffectiveCount,
          writeCallbacks,
          removedMediaIds,
          nextCoverOverride,
          newMedicalDocs
        );
        savedId = existingAnimal.id;
      } else {
        savedId = await createAnimalWithMedia(
          firebase.db,
          profile,
          payload,
          newPhotos,
          writeCallbacks,
          newMedicalDocs
        );
      }

      if (!submittedWhileOffline) clearEditorDraft(draftKey);
      onSaved(savedId);
    } catch (err: unknown) {
      const friendly = formatSaveError(err);
      setErrorMsg(friendly);
      showToast(friendly);
      formScrollRef.current?.scrollTo({ top: 0, behavior: 'smooth' });
    } finally {
      setSaving(false);
    }
  };

  return (
    <div
      data-testid="animal_editor_view"
      className="fixed inset-0 z-[1000] flex flex-col bg-bg app-shell-dvh"
    >
      <header className="safe-top border-b border-border bg-surface px-4 py-3">
        <div className="mx-auto flex w-full max-w-xl items-center justify-between gap-2">
          <button
            type="button"
            data-testid="editor_cancel_button"
            onClick={() => {
              clearEditorDraft(draftKey);
              onClose();
            }}
            className="min-h-[44px] rounded-xl px-2 text-sm font-semibold text-muted-fg hover:text-fg"
          >
            {strings.cancel}
          </button>
          <h1 className="font-display text-base font-bold text-fg">
            {existingAnimal ? strings.editAnimal : strings.addAnimal}
          </h1>
          <button
            type="submit"
            form="pawguard-animal-form"
            disabled={saving || compressing || compressingMedical}
            data-testid="editor_save_button"
            className="min-h-[44px] rounded-xl bg-primary px-4 text-sm font-semibold text-on-primary disabled:opacity-60"
          >
            {saving ? strings.saving : strings.save}
          </button>
        </div>
      </header>

      <form
        ref={formScrollRef}
        id="pawguard-animal-form"
        noValidate
        onSubmit={(e) => void handleSubmit(e)}
        className="safe-bottom flex-1 overflow-y-auto px-4 py-4"
      >
        <div className="mx-auto max-w-xl space-y-4 pb-10">
          {draftRestoredNotice && (
            <div className="rounded-xl bg-primary-container/60 px-3 py-2 text-xs font-medium text-primary">
              {strings.draftRestored}
            </div>
          )}

          {errorMsg && (
            <div
              role="alert"
              data-testid="editor_form_error"
              className="space-y-2.5 rounded-xl border border-red-500/30 bg-red-500/10 px-3.5 py-3 text-xs text-red-700 dark:text-red-300"
            >
              <p className="font-medium leading-relaxed">{errorMsg}</p>
              <button
                type="button"
                data-testid="editor_error_back_button"
                onClick={() => {
                  clearEditorDraft(draftKey);
                  onClose();
                }}
                className="inline-flex min-h-[36px] items-center rounded-lg border border-red-500/40 bg-surface px-3 py-1.5 text-xs font-semibold text-red-700 transition hover:bg-red-500/10 dark:text-red-300"
              >
                {strings.backKeepPreviousData}
              </button>
            </div>
          )}

          {/* Phase 2 Audio/Text AI Intake Toggle */}
          <div className="rounded-2xl border border-secondary/30 bg-secondary/10 p-3">
            <button
              type="button"
              onClick={() => setShowAiPanel((v) => !v)}
              className="flex min-h-[44px] w-full items-center justify-between text-left text-sm font-bold text-secondary"
            >
              <span className="flex items-center gap-2">
                <Sparkles className="h-4 w-4" />
                {strings.voiceAiButton}
              </span>
              <span className="text-xs font-normal text-muted-fg">
                {showAiPanel ? '−' : '+'}
              </span>
            </button>

            {showAiPanel && (
              <div className="mt-3 space-y-2.5 border-t border-secondary/20 pt-3">
                <button
                  type="button"
                  disabled={aiBusy}
                  onClick={() => void toggleVoiceRecording()}
                  className={`flex min-h-[48px] w-full items-center justify-center gap-2 rounded-xl text-sm font-semibold text-white ${
                    recording ? 'bg-red-600' : 'bg-secondary'
                  }`}
                >
                  {recording ? <Square className="h-4 w-4" /> : <Mic className="h-4 w-4" />}
                  <span>
                    {aiBusy
                      ? strings.voiceAiProcessing
                      : recording
                        ? strings.voiceAiStopRecord
                        : strings.voiceAiStartRecord}
                  </span>
                </button>

                <textarea
                  rows={2}
                  value={aiNoteText}
                  onChange={(e) => setAiNoteText(e.target.value)}
                  placeholder={strings.voiceAiTextPlaceholder}
                  className="w-full rounded-xl border border-border bg-surface p-3 text-base text-fg"
                />

                {aiError && (
                  <p className="rounded-lg bg-red-500/10 p-2 text-xs text-red-700 dark:text-red-300">
                    {aiError}
                  </p>
                )}

                <button
                  type="button"
                  disabled={aiBusy || !aiNoteText.trim()}
                  onClick={() => void applyAiResult(null)}
                  className="min-h-[44px] w-full rounded-xl bg-primary text-xs font-semibold text-on-primary disabled:opacity-50"
                >
                  {aiBusy ? strings.voiceAiProcessing : strings.voiceAiApply}
                </button>
              </div>
            )}
          </div>

          {/* Name */}
          <div>
            <label className="block text-xs font-semibold uppercase tracking-wide text-muted-fg">
              {strings.nameLabel} *
            </label>
            <input
              type="text"
              required
              maxLength={80}
              value={form.name}
              onChange={(e) => {
                setNameError(null);
                setForm((prev) => ({ ...prev, name: e.target.value }));
              }}
              data-testid="editor_name_input"
              aria-invalid={Boolean(nameError)}
              className={`mt-1 min-h-[48px] w-full rounded-xl border bg-surface px-3.5 text-base text-fg focus:border-primary focus:outline-none ${
                nameError ? 'border-red-500' : 'border-border'
              }`}
            />
            {nameError && (
              <p
                role="alert"
                data-testid="editor_name_error"
                className="mt-1 text-xs font-medium text-red-600 dark:text-red-300"
              >
                {nameError}
              </p>
            )}
          </div>

          {/* Species & Sex */}
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-semibold uppercase tracking-wide text-muted-fg">
                {strings.speciesLabel}
              </label>
              <select
                value={form.species}
                data-testid="editor_species_input"
                onChange={(e) =>
                  setForm((prev) => ({ ...prev, species: e.target.value as AnimalSpecies }))
                }
                className="mt-1 min-h-[48px] w-full rounded-xl border border-border bg-surface px-3 text-base text-fg"
              >
                <option value="DOG">{strings.speciesLabels.DOG}</option>
                <option value="CAT">{strings.speciesLabels.CAT}</option>
              </select>
            </div>
            <div>
              <label className="block text-xs font-semibold uppercase tracking-wide text-muted-fg">
                {strings.sexLabel}
              </label>
              <select
                value={form.sex}
                data-testid="editor_sex_input"
                onChange={(e) =>
                  setForm((prev) => ({ ...prev, sex: e.target.value as AnimalSex }))
                }
                className="mt-1 min-h-[48px] w-full rounded-xl border border-border bg-surface px-3 text-base text-fg"
              >
                <option value="UNKNOWN">{strings.sexLabels.UNKNOWN}</option>
                <option value="MALE">{strings.sexLabels.MALE}</option>
                <option value="FEMALE">{strings.sexLabels.FEMALE}</option>
              </select>
            </div>
          </div>

          {/* Sterilization Status */}
          <div>
            <label className="block text-xs font-semibold uppercase tracking-wide text-muted-fg">
              {strings.sterilizationLabel}
            </label>
            <div className="mt-1.5 grid grid-cols-3 gap-2">
              {(['sterilized', 'not_sterilized', 'unknown'] as SterilizationStatus[]).map((st) => {
                const active = form.sterilizationStatus === st;
                return (
                  <button
                    key={st}
                    type="button"
                    data-testid={`editor_sterilization_${st}`}
                    onClick={() =>
                      setForm((prev) => ({
                        ...prev,
                        sterilizationStatus: st,
                        tags:
                          st === 'not_sterilized'
                            ? prev.tags.filter((t) => t.toLowerCase() !== 'sterilized')
                            : prev.tags
                      }))
                    }
                    className={`min-h-[44px] rounded-xl border px-2 text-xs font-semibold transition ${
                      active
                        ? 'border-primary bg-primary text-on-primary shadow-sm'
                        : 'border-border bg-surface text-fg hover:bg-surface-variant'
                    }`}
                  >
                    {strings.sterilizationLabels[st]}
                  </button>
                );
              })}
            </div>
          </div>

          {/* Status & Age */}
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-semibold uppercase tracking-wide text-muted-fg">
                {strings.statusLabel}
              </label>
              <select
                value={form.status}
                data-testid="editor_status_input"
                onChange={(e) =>
                  setForm((prev) => ({ ...prev, status: e.target.value as AnimalStatus }))
                }
                className="mt-1 min-h-[48px] w-full rounded-xl border border-border bg-surface px-3 text-base text-fg"
              >
                <option value="ON_STREET">{strings.statusLabels.ON_STREET}</option>
                <option value="IN_SHELTER">{strings.statusLabels.IN_SHELTER}</option>
                <option value="IN_FOSTER">{strings.statusLabels.IN_FOSTER}</option>
                <option value="PLACED">{strings.statusLabels.PLACED}</option>
              </select>
            </div>
            <div>
              <label className="block text-xs font-semibold uppercase tracking-wide text-muted-fg">
                {strings.ageLabel}
              </label>
              <input
                type="text"
                maxLength={40}
                value={form.age}
                data-testid="editor_age_input"
                onChange={(e) => setForm((prev) => ({ ...prev, age: e.target.value }))}
                className="mt-1 min-h-[48px] w-full rounded-xl border border-border bg-surface px-3.5 text-base text-fg"
              />
            </div>
          </div>

          {/* Shelter Name (shown prominently when IN_SHELTER or already filled) */}
          {(form.status === 'IN_SHELTER' || form.shelterName) && (
            <div>
              <label className="block text-xs font-semibold uppercase tracking-wide text-muted-fg">
                {strings.shelterNameLabel}
              </label>
              <input
                type="text"
                maxLength={150}
                value={form.shelterName}
                data-testid="editor_shelter_name_input"
                onChange={(e) => setForm((prev) => ({ ...prev, shelterName: e.target.value }))}
                placeholder={strings.shelterNamePlaceholder}
                className="mt-1 min-h-[48px] w-full rounded-xl border border-border bg-surface px-3.5 text-base text-fg"
              />
            </div>
          )}

          {/* New Owner Information (shown when PLACED) */}
          {form.status === 'PLACED' && (
            <div
              data-testid="editor_adopter_section"
              className="space-y-3 rounded-2xl border border-emerald-600/30 bg-emerald-500/10 p-3.5"
            >
              <div className="flex items-center gap-1.5 text-xs font-bold uppercase tracking-wide text-emerald-700 dark:text-emerald-300">
                <Home className="h-4 w-4 shrink-0" />
                <span>{strings.newOwnerSectionTitle}</span>
              </div>
              <div>
                <label className="block text-xs font-semibold uppercase tracking-wide text-muted-fg">
                  {strings.adopterNameLabel}
                </label>
                <input
                  type="text"
                  maxLength={120}
                  value={form.adopterName}
                  data-testid="editor_adopter_name_input"
                  onChange={(e) => setForm((prev) => ({ ...prev, adopterName: e.target.value }))}
                  placeholder={strings.adopterNamePlaceholder}
                  className="mt-1 min-h-[48px] w-full rounded-xl border border-border bg-surface px-3.5 text-base text-fg"
                />
              </div>
              <div>
                <label className="block text-xs font-semibold uppercase tracking-wide text-muted-fg">
                  {strings.adopterPhoneLabel}
                </label>
                <input
                  type="tel"
                  inputMode="tel"
                  maxLength={40}
                  value={form.adopterPhone}
                  data-testid="editor_adopter_phone_input"
                  onChange={(e) => setForm((prev) => ({ ...prev, adopterPhone: e.target.value }))}
                  placeholder={strings.adopterPhonePlaceholder}
                  className="mt-1 min-h-[48px] w-full rounded-xl border border-border bg-surface px-3.5 text-base text-fg"
                />
              </div>
              <div>
                <label className="block text-xs font-semibold uppercase tracking-wide text-muted-fg">
                  {strings.adopterAddressLabel}
                </label>
                <textarea
                  rows={2}
                  maxLength={250}
                  value={form.adopterAddress}
                  data-testid="editor_adopter_address_input"
                  onChange={(e) => setForm((prev) => ({ ...prev, adopterAddress: e.target.value }))}
                  placeholder={strings.adopterAddressPlaceholder}
                  className="mt-1 w-full rounded-xl border border-border bg-surface p-3 text-base text-fg"
                />
              </div>
            </div>
          )}

          {/* Foster Care Contact (shown when IN_FOSTER) */}
          {form.status === 'IN_FOSTER' && (
            <div
              data-testid="editor_foster_section"
              className="space-y-3 rounded-2xl border border-blue-600/30 bg-blue-500/10 p-3.5"
            >
              <div className="flex items-center gap-1.5 text-xs font-bold uppercase tracking-wide text-blue-700 dark:text-blue-300">
                <Home className="h-4 w-4 shrink-0" />
                <span>{strings.fosterSectionTitle}</span>
              </div>
              <div>
                <label className="block text-xs font-semibold uppercase tracking-wide text-muted-fg">
                  {strings.fosterNameLabel}
                </label>
                <input
                  type="text"
                  maxLength={120}
                  value={form.fosterName}
                  data-testid="editor_foster_name_input"
                  onChange={(e) => setForm((prev) => ({ ...prev, fosterName: e.target.value }))}
                  placeholder={strings.fosterNamePlaceholder}
                  className="mt-1 min-h-[48px] w-full rounded-xl border border-border bg-surface px-3.5 text-base text-fg"
                />
              </div>
              <div>
                <label className="block text-xs font-semibold uppercase tracking-wide text-muted-fg">
                  {strings.fosterPhoneLabel}
                </label>
                <input
                  type="tel"
                  inputMode="tel"
                  maxLength={40}
                  value={form.fosterPhone}
                  data-testid="editor_foster_phone_input"
                  onChange={(e) => setForm((prev) => ({ ...prev, fosterPhone: e.target.value }))}
                  placeholder={strings.fosterPhonePlaceholder}
                  className="mt-1 min-h-[48px] w-full rounded-xl border border-border bg-surface px-3.5 text-base text-fg"
                />
              </div>
              <div>
                <label className="block text-xs font-semibold uppercase tracking-wide text-muted-fg">
                  {strings.fosterAddressLabel}
                </label>
                <textarea
                  rows={2}
                  maxLength={250}
                  value={form.fosterAddress}
                  data-testid="editor_foster_address_input"
                  onChange={(e) => setForm((prev) => ({ ...prev, fosterAddress: e.target.value }))}
                  placeholder={strings.fosterAddressPlaceholder}
                  className="mt-1 w-full rounded-xl border border-border bg-surface p-3 text-base text-fg"
                />
              </div>
            </div>
          )}

          {/* Team & Privacy (strictly hidden for pending / teamIds: [] volunteers) */}
          {(() => {
            const existingDeactivatedTeam =
              existingAnimal?.teamId &&
              !userActiveTeams.some((t) => t.id === existingAnimal.teamId)
                ? {
                    id: existingAnimal.teamId,
                    name: teamsMap.get(existingAnimal.teamId)?.name ?? existingAnimal.teamId,
                    isActive: false
                  }
                : null;
            const selectableTeams = existingDeactivatedTeam
              ? [...userActiveTeams, existingDeactivatedTeam]
              : userActiveTeams;
            const showPrimaryTeamPicker =
              !isPending &&
              (userActiveTeams.length >= 2 ||
                (isAdmin && selectableTeams.length >= 1) ||
                (Boolean(existingAnimal) && selectableTeams.length >= 1));
            const showPrivateToggle =
              !isPending && (isAdmin || userTeamIds.length >= 1) && form.teamId !== null;
            const selectedTeamName = form.teamId
              ? teamsMap.get(form.teamId)?.name ?? form.teamId
              : '';

            if (!showPrimaryTeamPicker && !showPrivateToggle) return null;

            const handleTeamChange = (rawVal: string) => {
              const nextTeamId = rawVal === '' ? null : rawVal;
              setForm((prev) => {
                const nextPrivacy = applyTeamIdToPrivacyState(
                  { teamId: prev.teamId, isPrivate: prev.isPrivate },
                  nextTeamId
                );
                return {
                  ...prev,
                  teamId: nextPrivacy.teamId,
                  isPrivate: nextPrivacy.isPrivate
                };
              });
            };

            const handlePrivacyToggle = (checked: boolean) => {
              if (!checked && form.isPrivate) {
                setConfirmMakePublicOpen(true);
                return;
              }
              setForm((prev) => ({ ...prev, isPrivate: checked }));
            };

            return (
              <div
                data-testid="editor_team_privacy_section"
                className="space-y-3 rounded-2xl border border-border bg-surface p-3.5"
              >
                {showPrimaryTeamPicker && (
                  <div>
                    <label
                      htmlFor="editor-team-select"
                      className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-muted-fg"
                    >
                      <Users className="h-3.5 w-3.5 text-primary" aria-hidden="true" />
                      <span>{strings.teamLabel}</span>
                    </label>
                    <select
                      id="editor-team-select"
                      value={form.teamId ?? ''}
                      data-testid="editor_team_select"
                      onChange={(e) => handleTeamChange(e.target.value)}
                      className="mt-1 min-h-[48px] w-full rounded-xl border border-border bg-bg px-3 text-base text-fg"
                    >
                      <option value="">{strings.team_none}</option>
                      {selectableTeams.map((team) => (
                        <option key={team.id} value={team.id}>
                          {team.name}
                          {!team.isActive ? ` (${strings.admin_team_inactive_badge})` : ''}
                        </option>
                      ))}
                    </select>
                  </div>
                )}

                {showPrivateToggle && (
                  <div
                    data-testid="editor_team_only_block"
                    className="space-y-1.5 rounded-xl border border-amber-500/30 bg-amber-500/5 p-3"
                  >
                    <label className="flex min-h-[44px] cursor-pointer items-center justify-between gap-3">
                      <span className="flex items-center gap-2 text-sm font-semibold text-fg">
                        <Lock className="h-4 w-4 shrink-0 text-amber-700 dark:text-amber-300" aria-hidden="true" />
                        <span>{strings.team_only_toggle}</span>
                      </span>
                      <input
                        type="checkbox"
                        checked={form.isPrivate}
                        data-testid="editor_team_only_toggle"
                        onChange={(e) => handlePrivacyToggle(e.target.checked)}
                        className="h-5 w-5 accent-primary"
                      />
                    </label>
                    <p
                      data-testid="editor_team_only_hint"
                      className="text-xs leading-relaxed text-muted-fg"
                    >
                      {form.isPrivate
                        ? strings.team_only_hint_on.replace('{team}', selectedTeamName)
                        : strings.team_only_hint_off}
                    </p>
                  </div>
                )}
              </div>
            );
          })()}

          {/* Collapsible Details (earTagId <= 32 chars + single-team switcher to team_none on create) + Custom Tags */}
          <div className="space-y-3 rounded-2xl border border-border bg-surface p-3.5">
            <div className="rounded-xl border border-border/80 bg-bg/60">
              <button
                type="button"
                data-testid="editor_details_toggle"
                aria-expanded={detailsExpanded}
                onClick={() => setDetailsExpanded((v) => !v)}
                className="flex min-h-[44px] w-full items-center justify-between px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-muted-fg"
              >
                <span>{strings.detailsSectionTitle}</span>
                {detailsExpanded ? (
                  <ChevronUp className="h-4 w-4" aria-hidden="true" />
                ) : (
                  <ChevronDown className="h-4 w-4" aria-hidden="true" />
                )}
              </button>

              {detailsExpanded && (
                <div
                  data-testid="editor_details_content"
                  className="space-y-3 border-t border-border/60 p-3"
                >
                  <div>
                    <label className="block text-xs font-semibold uppercase tracking-wide text-muted-fg">
                      {strings.earTagIdLabel}
                    </label>
                    <input
                      type="text"
                      maxLength={MAX_TAG_NUMBER_LENGTH}
                      value={form.tagNumber}
                      data-testid="editor_microchip_input"
                      placeholder={strings.earTagIdPlaceholder}
                      onChange={(e) => setForm((prev) => ({ ...prev, tagNumber: e.target.value }))}
                      className="mt-1 min-h-[48px] w-full rounded-xl border border-border bg-surface px-3.5 text-base text-fg"
                    />
                  </div>

                  {!isPending && !isAdmin && !existingAnimal && userActiveTeams.length === 1 && (
                    <div>
                      <label
                        htmlFor="editor-details-team-select"
                        className="block text-xs font-semibold uppercase tracking-wide text-muted-fg"
                      >
                        {strings.teamLabel}
                      </label>
                      <select
                        id="editor-details-team-select"
                        value={form.teamId ?? ''}
                        data-testid="editor_team_select"
                        onChange={(e) => {
                          const nextTeamId = e.target.value === '' ? null : e.target.value;
                          setForm((prev) => {
                            const nextPrivacy = applyTeamIdToPrivacyState(
                              { teamId: prev.teamId, isPrivate: prev.isPrivate },
                              nextTeamId
                            );
                            return {
                              ...prev,
                              teamId: nextPrivacy.teamId,
                              isPrivate: nextPrivacy.isPrivate
                            };
                          });
                        }}
                        className="mt-1 min-h-[48px] w-full rounded-xl border border-border bg-surface px-3 text-base text-fg"
                      >
                        <option value="">{strings.team_none}</option>
                        {userActiveTeams.map((team) => (
                          <option key={team.id} value={team.id}>
                            {team.name}
                          </option>
                        ))}
                      </select>
                    </div>
                  )}
                </div>
              )}
            </div>

            <div>
              <label className="block text-xs font-semibold uppercase tracking-wide text-muted-fg">
                {strings.customTagsLabel} ({form.tags.length}/{MAX_ANIMAL_TAGS})
              </label>
              <div
                data-testid="editor_custom_tag_row"
                className="mt-1 flex w-full min-w-0 items-stretch gap-2"
              >
                <input
                  type="text"
                  value={tagInput}
                  onChange={(e) => setTagInput(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter') {
                      e.preventDefault();
                      handleAddTags();
                    }
                  }}
                  placeholder={strings.customTagsPlaceholder}
                  data-testid="editor_custom_tag_input"
                  className="min-h-[48px] w-0 min-w-0 flex-1 rounded-xl border border-border bg-bg px-3 text-base text-fg"
                />
                <button
                  type="button"
                  onClick={handleAddTags}
                  data-testid="editor_add_tag_button"
                  className="flex min-h-[48px] shrink-0 items-center justify-center gap-1 whitespace-nowrap rounded-xl bg-primary px-3.5 text-xs font-semibold text-on-primary"
                >
                  <Plus className="h-4 w-4 shrink-0" />
                  <span>{strings.addTagButton}</span>
                </button>
              </div>

              {tagError && (
                <p
                  role="alert"
                  data-testid="editor_tag_error"
                  className="mt-1.5 text-xs font-medium text-red-600 dark:text-red-300"
                >
                  {tagError}
                </p>
              )}

              {form.tags.length > 0 && (
                <div className="mt-2.5 flex flex-wrap gap-1.5">
                  {form.tags.map((tag) => (
                    <span
                      key={tag}
                      data-testid={`editor_tag_chip_${tag.toLowerCase()}`}
                      className="inline-flex items-center gap-1 rounded-full bg-primary-container px-2.5 py-1 text-xs font-semibold text-primary"
                    >
                      <Hash className="h-3 w-3" />
                      <span>{tag}</span>
                      <button
                        type="button"
                        aria-label={`Remove ${tag}`}
                        onClick={() =>
                          setForm((prev) => ({
                            ...prev,
                            tags: prev.tags.filter((t) => t !== tag)
                          }))
                        }
                        className="ml-0.5 rounded-full p-0.5 hover:bg-black/10"
                      >
                        <X className="h-3 w-3" />
                      </button>
                    </span>
                  ))}
                </div>
              )}

              <p className="mt-3 text-[11px] font-semibold uppercase tracking-wide text-muted-fg">
                {strings.presetTagsLabel}
              </p>
              <div className="mt-1.5 flex flex-wrap gap-1.5">
                {PRESET_TAGS.map((preset) => {
                  const selected = form.tags.some(
                    (t) => t.toLowerCase() === preset.toLowerCase()
                  );
                  return (
                    <button
                      key={preset}
                      type="button"
                      data-testid={`editor_preset_tag_${preset.toLowerCase().replace(/[^a-z0-9]+/g, '_')}`}
                      onClick={() => togglePresetTag(preset)}
                      className={`min-h-[36px] rounded-full border px-3 text-xs font-medium transition ${
                        selected
                          ? 'border-primary bg-primary text-on-primary'
                          : 'border-border bg-bg text-muted-fg hover:text-fg'
                      }`}
                    >
                      #{strings.presetTagLabels[preset] ?? preset}
                    </button>
                  );
                })}
              </div>
            </div>
          </div>

          {/* Location & GPS */}
          <div className="space-y-2.5 rounded-2xl border border-border bg-surface p-3.5">
            <div className="flex items-center justify-between">
              <label className="text-xs font-semibold uppercase tracking-wide text-muted-fg">
                {strings.locationLabel}
              </label>
              <button
                type="button"
                disabled={locating}
                data-testid="editor_gps_button"
                onClick={handleUseMyGps}
                className="inline-flex min-h-[36px] items-center gap-1 rounded-full bg-primary-container px-3 text-xs font-semibold text-primary"
              >
                <Crosshair className={`h-3.5 w-3.5 ${locating ? 'animate-spin' : ''}`} />
                <span>{locating ? strings.gpsLocating : strings.myGps}</span>
              </button>
            </div>
            <input
              type="text"
              maxLength={200}
              value={form.locationLabel}
              data-testid="editor_location_label_input"
              onChange={(e) => setForm((prev) => ({ ...prev, locationLabel: e.target.value }))}
              placeholder={strings.locationPlaceholder}
              className="min-h-[48px] w-full rounded-xl border border-border bg-bg px-3.5 text-base text-fg"
            />
            <p className="font-mono text-[11px] text-muted-fg">
              GPS: {form.latitude.toFixed(5)}, {form.longitude.toFixed(5)}
            </p>
          </div>

          {/* Photos — CRITICAL: NO `capture` attribute so iOS opens native Photo Library OR Take Photo action sheet */}
          <div className="space-y-2.5 rounded-2xl border border-border bg-surface p-3.5">
            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold uppercase tracking-wide text-muted-fg">
                {strings.photosLabel} ({totalPhotosCount}/{MAX_PET_PHOTOS})
              </span>
            </div>

            {remainingPhotoSlots > 0 && (
              <label
                data-testid="editor_photo_picker_label"
                className="flex min-h-[52px] cursor-pointer items-center justify-center gap-2 rounded-xl border-2 border-dashed border-primary/40 bg-primary-container/30 px-4 text-sm font-semibold text-primary hover:bg-primary-container/50"
              >
                <Camera className="h-5 w-5" />
                <span>{compressing ? strings.compressingPhotos : strings.addPhotosButton}</span>
                <input
                  type="file"
                  accept="image/*"
                  multiple
                  disabled={compressing}
                  onChange={(e) => void handlePhotoFilesSelected(e)}
                  data-testid="editor_photo_input"
                  className="hidden"
                />
              </label>
            )}

            <p className="text-[11px] text-muted-fg">{strings.photosHelper}</p>

            {(remainingExistingPhotos.length > 0 || hasLegacyCoverOnly || newPhotos.length > 0) && (
              <div className="flex flex-wrap gap-2 pt-1">
                {hasLegacyCoverOnly && existingAnimal?.coverPhotoBase64 && (
                  <div
                    key="legacy_cover"
                    data-testid="editor_legacy_cover_tile"
                    className="relative h-20 w-20 overflow-hidden rounded-xl border border-border"
                  >
                    <BlobImage
                      base64={existingAnimal.coverPhotoBase64}
                      alt={existingAnimal.name}
                      className="h-full w-full object-cover"
                    />
                    {canEditExistingMedia && (
                      <button
                        type="button"
                        aria-label={strings.removePhoto}
                        data-testid="editor_remove_legacy_cover"
                        onClick={() => setLegacyCoverRemoved(true)}
                        className="absolute right-1 top-1 flex h-6 w-6 items-center justify-center rounded-full bg-black/70 text-white"
                      >
                        <X className="h-3.5 w-3.5" />
                      </button>
                    )}
                  </div>
                )}
                {remainingExistingPhotos.map((p, idx) => (
                  <div
                    key={p.id}
                    className="relative h-20 w-20 overflow-hidden rounded-xl border border-border"
                  >
                    <BlobImage
                      base64={p.dataBase64}
                      alt={p.fileName}
                      className="h-full w-full object-cover"
                    />
                    {canDeleteExistingMedia(p) && (
                      <button
                        type="button"
                        aria-label={strings.removePhoto}
                        data-testid={`editor_remove_existing_photo_${idx}`}
                        onClick={() =>
                          setRemovedMediaIds((prev) => (prev.includes(p.id) ? prev : [...prev, p.id]))
                        }
                        className="absolute right-1 top-1 flex h-6 w-6 items-center justify-center rounded-full bg-black/70 text-white"
                      >
                        <X className="h-3.5 w-3.5" />
                      </button>
                    )}
                  </div>
                ))}
                {newPhotos.map((p) => (
                  <div
                    key={p.id}
                    className="relative h-20 w-20 overflow-hidden rounded-xl border-2 border-primary"
                  >
                    <BlobImage
                      base64={p.coverBase64}
                      alt={p.fileName}
                      className="h-full w-full object-cover"
                    />
                    <button
                      type="button"
                      aria-label={strings.removePhoto}
                      onClick={() => setNewPhotos((prev) => prev.filter((item) => item.id !== p.id))}
                      className="absolute right-1 top-1 flex h-6 w-6 items-center justify-center rounded-full bg-black/70 text-white"
                    >
                      <X className="h-3.5 w-3.5" />
                    </button>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Health notes & vaccinations */}
          <div className="space-y-3">
            <div>
              <label className="block text-xs font-semibold uppercase tracking-wide text-muted-fg">
                {strings.healthNotesLabel}
              </label>
              <textarea
                rows={3}
                maxLength={2000}
                value={form.healthNotes}
                data-testid="editor_health_input"
                onChange={(e) => setForm((prev) => ({ ...prev, healthNotes: e.target.value }))}
                className="mt-1 w-full rounded-xl border border-border bg-surface p-3.5 text-base text-fg"
              />
            </div>

            <div>
              <label className="block text-xs font-semibold uppercase tracking-wide text-muted-fg">
                {strings.vaccinationsLabel}
              </label>
              <input
                type="text"
                value={form.vaccinationsText}
                data-testid="editor_vaccinations_input"
                onChange={(e) =>
                  setForm((prev) => ({ ...prev, vaccinationsText: e.target.value }))
                }
                placeholder={strings.vaccinationsPlaceholder}
                className="mt-1 min-h-[48px] w-full rounded-xl border border-border bg-surface px-3.5 text-base text-fg"
              />
            </div>
          </div>

          {/* Veterinary Medical Card Images (always available to add, view & delete docs) */}
          <div
            data-testid="editor_medcard_section"
            className="space-y-2.5 rounded-2xl border border-primary/25 bg-primary-container/25 p-3.5"
          >
            <div className="flex items-center justify-between gap-2">
              <span className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-primary">
                <FileText className="h-3.5 w-3.5 shrink-0" />
                <span>
                  {(!medicalCardCleared && existingAnimal?.medicalCardName) ||
                    strings.medicalCardTitle}{' '}
                  ({totalMedicalDocsCount}/{MAX_MEDICAL_CARD_IMAGES})
                </span>
              </span>
              {remainingExistingMedicalDocs.length === 0 &&
                newMedicalDocs.length === 0 &&
                !medicalCardCleared &&
                Boolean(existingAnimal?.medicalCardName || existingAnimal?.medicalCardSummary) && (
                  <button
                    type="button"
                    aria-label={strings.removeMedicalDoc}
                    data-testid="editor_clear_medcard_btn"
                    onClick={() => setMedicalCardCleared(true)}
                    className="flex h-8 w-8 items-center justify-center rounded-full bg-black/15 text-fg hover:bg-black/25"
                  >
                    <X className="h-4 w-4" />
                  </button>
                )}
            </div>

            {existingAnimal?.medicalCardSummary && !medicalCardCleared && (
              <p
                data-testid="editor_medcard_summary"
                className="text-xs leading-relaxed text-muted-fg"
              >
                {existingAnimal.medicalCardSummary}
              </p>
            )}

            {remainingMedicalSlots > 0 && (
              <label
                data-testid="editor_medcard_picker_label"
                className="flex min-h-[52px] cursor-pointer items-center justify-center gap-2 rounded-xl border-2 border-dashed border-primary/40 bg-surface/70 px-4 text-sm font-semibold text-primary hover:bg-surface"
              >
                <FileText className="h-5 w-5" />
                <span>
                  {compressingMedical
                    ? strings.compressingPhotos
                    : strings.addMedicalCardImagesButton}
                </span>
                <input
                  type="file"
                  accept="image/*"
                  multiple
                  disabled={compressingMedical}
                  onChange={(e) => void handleMedicalFilesSelected(e)}
                  data-testid="editor_medcard_input"
                  className="hidden"
                />
              </label>
            )}

            <p className="text-[11px] text-muted-fg">{strings.medicalCardHelper}</p>

            {(remainingExistingMedicalDocs.length > 0 || newMedicalDocs.length > 0) && (
              <div className="flex flex-wrap gap-2 pt-0.5">
                {remainingExistingMedicalDocs.map((docItem, idx) => (
                  <div
                    key={docItem.id}
                    data-testid={`editor_existing_medcard_${idx}`}
                    className="relative h-20 w-20 overflow-hidden rounded-xl border border-border bg-surface"
                  >
                    {docItem.dataBase64 ? (
                      <BlobImage
                        base64={docItem.dataBase64}
                        alt={docItem.fileName || strings.medicalCardTitle}
                        className="h-full w-full object-cover"
                      />
                    ) : (
                      <div className="flex h-full w-full flex-col items-center justify-center p-1.5 text-center text-[10px] text-muted-fg">
                        <FileText className="mb-1 h-5 w-5 text-primary" />
                        <span className="line-clamp-2 break-all">
                          {docItem.fileName || 'PDF'}
                        </span>
                      </div>
                    )}
                    {canDeleteExistingMedia(docItem) && (
                      <button
                        type="button"
                        aria-label={strings.removeMedicalDoc}
                        data-testid={`editor_remove_existing_medcard_${idx}`}
                        onClick={() => {
                          const nextRemoved = removedMediaIds.includes(docItem.id)
                            ? removedMediaIds
                            : [...removedMediaIds, docItem.id];
                          setRemovedMediaIds(nextRemoved);
                          const remainingCount = existingPhotos.filter(
                            (m) => m.mediaType === 'MEDICAL_CARD' && !nextRemoved.includes(m.id)
                          ).length;
                          if (remainingCount === 0 && newMedicalDocs.length === 0) {
                            setMedicalCardCleared(true);
                          }
                        }}
                        className="absolute right-1 top-1 flex h-6 w-6 items-center justify-center rounded-full bg-black/70 text-white"
                      >
                        <X className="h-3.5 w-3.5" />
                      </button>
                    )}
                  </div>
                ))}
                {newMedicalDocs.map((docDraft, idx) => (
                  <div
                    key={docDraft.id}
                    data-testid={`editor_new_medcard_${idx}`}
                    className="relative h-20 w-20 overflow-hidden rounded-xl border-2 border-primary bg-surface"
                  >
                    <BlobImage
                      base64={docDraft.coverBase64}
                      alt={docDraft.fileName || strings.medicalCardTitle}
                      className="h-full w-full object-cover"
                    />
                    <button
                      type="button"
                      aria-label={strings.removeMedicalDoc}
                      data-testid={`editor_remove_new_medcard_${idx}`}
                      onClick={() =>
                        setNewMedicalDocs((prev) =>
                          prev.filter((item) => item.id !== docDraft.id)
                        )
                      }
                      className="absolute right-1 top-1 flex h-6 w-6 items-center justify-center rounded-full bg-black/70 text-white"
                    >
                      <X className="h-3.5 w-3.5" />
                    </button>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Urgent toggle */}
          <div className="space-y-2 rounded-2xl border border-border bg-surface p-3.5">
            <label className="flex min-h-[44px] cursor-pointer items-center justify-between gap-3">
              <span className="text-sm font-semibold text-fg">{strings.urgentAdoptionLabel}</span>
              <input
                type="checkbox"
                checked={form.urgentAdoption}
                data-testid="editor_urgent_switch"
                onChange={(e) =>
                  setForm((prev) => ({ ...prev, urgentAdoption: e.target.checked }))
                }
                className="h-5 w-5 accent-secondary"
              />
            </label>
            {form.urgentAdoption && (
              <input
                type="text"
                maxLength={300}
                value={form.urgentReason}
                data-testid="editor_urgent_reason_input"
                onChange={(e) => setForm((prev) => ({ ...prev, urgentReason: e.target.value }))}
                placeholder={strings.urgentReasonLabel}
                className="min-h-[48px] w-full rounded-xl border border-border bg-bg px-3.5 text-base text-fg"
              />
            )}
          </div>
        </div>
      </form>
      {/* Confirmation dialog when switching isPrivate true -> false */}
      {confirmMakePublicOpen && (
        <div
          role="dialog"
          aria-modal="true"
          data-testid="editor_public_confirm_dialog"
          className="fixed inset-0 z-[1150] flex items-center justify-center bg-black/60 p-4 backdrop-blur-sm"
        >
          <div className="w-full max-w-md space-y-4 rounded-2xl border border-border bg-surface p-5 shadow-2xl">
            <p className="text-sm font-semibold leading-relaxed text-fg">
              {strings.team_only_confirm_public}
            </p>
            <div className="flex items-center justify-end gap-2">
              <button
                type="button"
                data-testid="editor_public_confirm_cancel"
                onClick={() => setConfirmMakePublicOpen(false)}
                className="min-h-[44px] rounded-xl border border-border bg-bg px-4 text-xs font-semibold text-fg"
              >
                {strings.cancel}
              </button>
              <button
                type="button"
                data-testid="editor_public_confirm_accept"
                onClick={() => {
                  setConfirmMakePublicOpen(false);
                  setForm((prev) => ({ ...prev, isPrivate: false }));
                }}
                className="min-h-[44px] rounded-xl bg-primary px-4 text-xs font-bold text-on-primary"
              >
                {strings.confirmAction}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
