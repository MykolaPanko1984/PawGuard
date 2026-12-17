import React, { useEffect, useMemo, useState } from 'react';
import {
  AlertTriangle,
  Archive,
  ArrowLeft,
  ChevronDown,
  ChevronUp,
  Clock,
  Edit3,
  FileText,
  Hash,
  Home,
  Info,
  Lock,
  MapPin,
  MoreHorizontal,
  Navigation,
  Phone,
  Share2,
  Syringe,
  Trash2,
  User as UserIcon,
  Users,
  X
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import {
  AnimalMedia,
  AnimalRecord,
  AnimalStatus,
  STATUS_COLORS,
  buildRecordTimeline,
  formatTimestamp,
  formatVolunteerDisplay,
  hasAdopterInfo,
  hasFosterInfo
} from '../types/models';
import {
  deleteAnimalRecord,
  observeAnimalMedia,
  updateAnimalStatus
} from '../firebase/repository';
import {
  claimAnimalToTeam,
  markDuplicate,
  releaseAnimalFromTeam,
  restoreAnimal
} from '../firebase/v1DataLayer';
import { BlobImage } from './BlobImage';
import { UnverifiedSubmissionBadge } from './Banners';
import { InfoTooltip } from './InfoTooltip';
import { buildExternalMapsUrl } from '../utils/ios';

const STATUS_ORDER: AnimalStatus[] = ['ON_STREET', 'IN_SHELTER', 'IN_FOSTER', 'PLACED'];

export const AnimalDetailView: React.FC<{
  animal: AnimalRecord;
  onClose: () => void;
  onEdit: (animal: AnimalRecord, existingPhotos: AnimalMedia[]) => void;
}> = ({ animal, onClose, onEdit }) => {
  const {
    firebase,
    profile,
    canWrite,
    isAdmin,
    teamsMap = new Map(),
    userTeamIds = [],
    userActiveTeams = [],
    retryDirectAnimalLookup = () => {},
    refreshMyTeamAnimals = async () => {},
    clearAreaSearch = () => {},
    language,
    strings,
    jumpToTagSearch,
    showToast
  } = useApp();

  const [media, setMedia] = useState<AnimalMedia[]>([]);
  const [lightboxImage, setLightboxImage] = useState<string | null>(null);
  const [photoOrientations, setPhotoOrientations] = useState<
    Record<number, 'portrait' | 'landscape'>
  >({});
  const [showOlderHistory, setShowOlderHistory] = useState(false);
  const [updatingStatus, setUpdatingStatus] = useState(false);
  const [shelterPromptStatus, setShelterPromptStatus] = useState<AnimalStatus | null>(null);
  const [shelterInput, setShelterInput] = useState(animal.shelterName);
  const [adopterPromptOpen, setAdopterPromptOpen] = useState(false);
  const [adopterNameInput, setAdopterNameInput] = useState(animal.adopterName);
  const [adopterPhoneInput, setAdopterPhoneInput] = useState(animal.adopterPhone);
  const [adopterAddressInput, setAdopterAddressInput] = useState(animal.adopterAddress);
  const [fosterPromptOpen, setFosterPromptOpen] = useState(false);
  const [fosterNameInput, setFosterNameInput] = useState(animal.fosterName);
  const [fosterPhoneInput, setFosterPhoneInput] = useState(animal.fosterPhone);
  const [fosterAddressInput, setFosterAddressInput] = useState(animal.fosterAddress);
  const [deleting, setDeleting] = useState(false);
  const [actionBusy, setActionBusy] = useState(false);
  const [moreMenuOpen, setMoreMenuOpen] = useState(false);
  const [claimPickerOpen, setClaimPickerOpen] = useState(false);
  const [duplicateConfirmOpen, setDuplicateConfirmOpen] = useState(false);

  const isLockedPlaced = animal.status === 'PLACED' && !isAdmin;
  const canEditThis = canWrite && !isLockedPlaced && !animal.isArchived;
  // Physical delete is strictly admin-only in v1 (volunteers use soft-archive / Mark as duplicate)
  const canDeleteThis = isAdmin;
  const canClaimTeam =
    !animal.isArchived && animal.teamId === null && canWrite && userActiveTeams.length >= 1;
  const canReleaseTeam =
    !animal.isArchived &&
    Boolean(animal.teamId) &&
    canWrite &&
    (isAdmin || (animal.teamId !== null && animal.teamId !== undefined && userTeamIds.includes(animal.teamId)));
  const canMarkDuplicate = !animal.isArchived && canWrite;
  const showOverflowMenu = canReleaseTeam || canMarkDuplicate;
  const teamBadgeName = animal.teamId ? teamsMap.get(animal.teamId)?.name ?? animal.teamId : null;

  useEffect(() => {
    if (!firebase) return;
    return observeAnimalMedia(
      firebase.db,
      animal.id,
      (items) => setMedia(items),
      (err) => console.warn('Media observe error:', err)
    );
  }, [firebase, animal.id]);

  const photoMedia = useMemo(
    () => media.filter((m) => m.mediaType === 'PHOTO' && m.dataBase64),
    [media]
  );
  const medicalDocs = useMemo(
    () => media.filter((m) => m.mediaType === 'MEDICAL_CARD'),
    [media]
  );

  const galleryBase64List = useMemo(() => {
    if (photoMedia.length > 0) {
      return photoMedia.map((m) => m.dataBase64!).filter(Boolean);
    }
    return animal.coverPhotoBase64 ? [animal.coverPhotoBase64] : [];
  }, [photoMedia, animal.coverPhotoBase64]);

  const timeline = useMemo(() => buildRecordTimeline(animal), [animal]);
  const latestNode = timeline.find((n) => n.kind === 'LATEST_UPDATE') ?? null;
  const previousNodes = timeline.filter((n) => n.kind === 'PREVIOUS_UPDATE');
  const createdNode = timeline.find((n) => n.kind === 'CREATED') ?? null;

  const commitStatusChange = async (
    nextStatus: AnimalStatus,
    shelterName: string,
    adopterInfo?: { adopterName: string; adopterPhone: string; adopterAddress: string },
    fosterInfo?: { fosterName: string; fosterPhone: string; fosterAddress: string }
  ) => {
    if (!firebase || !profile) return;
    setUpdatingStatus(true);
    try {
      await updateAnimalStatus(
        firebase.db,
        profile,
        animal,
        nextStatus,
        {
          onFailure: (error) => showToast(`${strings.offlineWriteFailed}: ${error.message}`)
        },
        shelterName,
        adopterInfo,
        fosterInfo
      );
      setShelterPromptStatus(null);
      setAdopterPromptOpen(false);
      setFosterPromptOpen(false);
      retryDirectAnimalLookup();
      if (userTeamIds.length > 0) void refreshMyTeamAnimals(true);
    } catch (err: unknown) {
      showToast((err as { message?: string })?.message ?? 'Status update failed');
    } finally {
      setUpdatingStatus(false);
    }
  };

  const handleStatusSelect = (nextStatus: AnimalStatus) => {
    if (nextStatus === animal.status) return;
    if (nextStatus === 'IN_SHELTER') {
      setAdopterPromptOpen(false);
      setFosterPromptOpen(false);
      setShelterInput(animal.shelterName);
      setShelterPromptStatus(nextStatus);
      return;
    }
    if (nextStatus === 'IN_FOSTER') {
      setShelterPromptStatus(null);
      setAdopterPromptOpen(false);
      setFosterNameInput(animal.fosterName);
      setFosterPhoneInput(animal.fosterPhone);
      setFosterAddressInput(animal.fosterAddress);
      setFosterPromptOpen(true);
      return;
    }
    if (nextStatus === 'PLACED') {
      setShelterPromptStatus(null);
      setFosterPromptOpen(false);
      setAdopterNameInput(animal.adopterName);
      setAdopterPhoneInput(animal.adopterPhone);
      setAdopterAddressInput(animal.adopterAddress);
      setAdopterPromptOpen(true);
      return;
    }
    setShelterPromptStatus(null);
    setAdopterPromptOpen(false);
    setFosterPromptOpen(false);
    void commitStatusChange(nextStatus, animal.shelterName);
  };

  const handleDelete = async () => {
    if (!firebase || !profile) return;
    if (!window.confirm(strings.confirmDelete)) return;
    setDeleting(true);
    try {
      await deleteAnimalRecord(firebase.db, profile, animal);
      onClose();
    } catch (err: unknown) {
      showToast((err as { message?: string })?.message ?? 'Delete failed');
    } finally {
      setDeleting(false);
    }
  };

  const handleClaimIntoTeam = async (targetTeamId: string) => {
    if (!firebase || !profile || actionBusy) return;
    setActionBusy(true);
    try {
      await claimAnimalToTeam(firebase.db, profile, animal.id, targetTeamId, {
        onFailure: (error) => showToast(`${strings.offlineWriteFailed}: ${error.message}`)
      });
      setClaimPickerOpen(false);
      clearAreaSearch();
      retryDirectAnimalLookup();
      if (userTeamIds.length > 0) void refreshMyTeamAnimals(true);
      showToast(strings.teamClaimedSuccess);
    } catch (err: unknown) {
      showToast((err as { message?: string })?.message ?? 'Claim failed');
    } finally {
      setActionBusy(false);
    }
  };

  const handleReleaseFromTeam = async () => {
    if (!firebase || !profile || actionBusy) return;
    setMoreMenuOpen(false);
    setActionBusy(true);
    try {
      await releaseAnimalFromTeam(firebase.db, profile, animal.id, {
        onFailure: (error) => showToast(`${strings.offlineWriteFailed}: ${error.message}`)
      });
      clearAreaSearch();
      retryDirectAnimalLookup();
      if (userTeamIds.length > 0) void refreshMyTeamAnimals(true);
      showToast(strings.teamReleasedSuccess);
    } catch (err: unknown) {
      showToast((err as { message?: string })?.message ?? 'Release failed');
    } finally {
      setActionBusy(false);
    }
  };

  const handleConfirmMarkDuplicate = async () => {
    if (!firebase || !profile || actionBusy) return;
    setDuplicateConfirmOpen(false);
    setActionBusy(true);
    const archivedAnimalId = animal.id;
    const archivedAnimalName = animal.name;
    try {
      await markDuplicate(firebase.db, profile, archivedAnimalId, archivedAnimalName, {
        onFailure: (error) => showToast(`${strings.offlineWriteFailed}: ${error.message}`)
      });
      clearAreaSearch();
      if (userTeamIds.length > 0) void refreshMyTeamAnimals(true);
      onClose();
      showToast(strings.duplicateArchivedToast, {
        label: strings.undo_action,
        onClick: async () => {
          try {
            await restoreAnimal(firebase.db, profile, archivedAnimalId, archivedAnimalName, {
              onFailure: (error) => showToast(`${strings.offlineWriteFailed}: ${error.message}`)
            });
            clearAreaSearch();
            if (userTeamIds.length > 0) void refreshMyTeamAnimals(true);
            showToast(strings.cardRestoredToast);
          } catch (err: unknown) {
            showToast((err as { message?: string })?.message ?? 'Restore failed');
          }
        }
      });
    } catch (err: unknown) {
      showToast((err as { message?: string })?.message ?? 'Archive failed');
    } finally {
      setActionBusy(false);
    }
  };

  const handleShare = async () => {
    const url = new URL(window.location.href);
    url.searchParams.set('animal', animal.id);
    const shareText = [
      `${animal.urgentAdoption ? '🚨 ' : '🐾 '}${animal.name} (${strings.speciesLabels[animal.species]} — ${strings.statusLabels[animal.status]})`,
      animal.urgentReason ? `${strings.urgentReasonLabel}: ${animal.urgentReason}` : '',
      animal.locationLabel ? `📍 ${animal.locationLabel}` : '',
      animal.tags.length ? animal.tags.map((t) => `#${t}`).join(' ') : '',
      url.toString()
    ]
      .filter(Boolean)
      .join('\n');

    if (typeof navigator !== 'undefined' && typeof navigator.share === 'function') {
      try {
        await navigator.share({
          title: `PawGuard: ${animal.name}`,
          text: shareText,
          url: url.toString()
        });
        if (animal.isPrivate) {
          showToast(strings.private_share_toast);
        }
        return;
      } catch {
        // User canceled or share unsupported; fall back to clipboard
      }
    }

    try {
      await navigator.clipboard.writeText(shareText);
      showToast(animal.isPrivate ? strings.private_share_toast : strings.copiedToClipboard);
    } catch {
      showToast(animal.isPrivate ? strings.private_share_toast : url.toString());
    }
  };

  return (
    <div
      data-testid="animal_detail_view"
      className="fixed inset-0 z-[1000] flex flex-col bg-bg app-shell-dvh"
    >
      {/* Top sticky bar */}
      <header className="safe-top border-b border-border bg-surface/95 px-3 py-2.5 backdrop-blur">
        <div className="mx-auto flex w-full max-w-xl items-center justify-between gap-2">
        <button
          type="button"
          onClick={onClose}
          data-testid="detail_back_button"
          className="flex min-h-[48px] items-center gap-1.5 rounded-xl px-2.5 text-sm font-semibold text-primary hover:bg-surface-variant"
        >
          <ArrowLeft className="h-5 w-5" />
          <span>{strings.back}</span>
        </button>

        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={() => void handleShare()}
            data-testid="detail_share_button"
            aria-label={strings.shareUrgent}
            className="flex h-12 w-12 items-center justify-center rounded-xl border border-border bg-bg text-primary hover:bg-surface-variant"
          >
            <Share2 className="h-5 w-5" />
          </button>

          {canEditThis && (
            <button
              type="button"
              onClick={() => onEdit(animal, media)}
              data-testid="detail_edit_button"
              aria-label={strings.editAnimal}
              className="flex h-12 w-12 items-center justify-center rounded-xl bg-primary text-on-primary shadow-sm"
            >
              <Edit3 className="h-5 w-5" />
            </button>
          )}

          {canDeleteThis && (
            <button
              type="button"
              disabled={deleting}
              onClick={() => void handleDelete()}
              data-testid="detail_delete_button"
              aria-label={strings.deleteAnimal}
              className="flex h-12 w-12 items-center justify-center rounded-xl border border-red-500/30 bg-red-500/10 text-red-600 dark:text-red-300"
            >
              <Trash2 className="h-5 w-5" />
            </button>
          )}

          {showOverflowMenu && (
            <div className="relative">
              <button
                type="button"
                disabled={actionBusy}
                data-testid="detail_more_menu_btn"
                aria-label={strings.moreActionsLabel}
                aria-expanded={moreMenuOpen}
                onClick={() => setMoreMenuOpen((prev) => !prev)}
                className="flex h-12 w-12 items-center justify-center rounded-xl border border-border bg-bg text-fg hover:bg-surface-variant"
              >
                <MoreHorizontal className="h-5 w-5" />
              </button>

              {moreMenuOpen && (
                <div
                  role="menu"
                  data-testid="detail_more_menu"
                  className="absolute right-0 top-14 z-[1120] w-56 rounded-2xl border border-border bg-surface p-1.5 shadow-2xl"
                >
                  {canReleaseTeam && (
                    <button
                      type="button"
                      role="menuitem"
                      data-testid="detail_release_team_action"
                      onClick={() => void handleReleaseFromTeam()}
                      className="flex min-h-[44px] w-full items-center gap-2 rounded-xl px-3 py-2 text-left text-xs font-semibold text-fg hover:bg-surface-variant"
                    >
                      <Users className="h-4 w-4 text-primary" aria-hidden="true" />
                      <span>{strings.release_team_action}</span>
                    </button>
                  )}
                  {canMarkDuplicate && (
                    <button
                      type="button"
                      role="menuitem"
                      data-testid="detail_mark_duplicate_action"
                      onClick={() => {
                        setMoreMenuOpen(false);
                        setDuplicateConfirmOpen(true);
                      }}
                      className="flex min-h-[44px] w-full items-center gap-2 rounded-xl px-3 py-2 text-left text-xs font-semibold text-amber-800 hover:bg-amber-500/10 dark:text-amber-200"
                    >
                      <Archive className="h-4 w-4" aria-hidden="true" />
                      <span>{strings.mark_duplicate_action}</span>
                    </button>
                  )}
                </div>
              )}
            </div>
          )}
        </div>
        </div>
      </header>

      {/* Scrollable body */}
      <div className="safe-bottom flex-1 overflow-y-auto px-4 py-4">
        <div className="mx-auto max-w-xl space-y-4">
          {animal.isArchived && (
            <div
              role="status"
              data-testid="detail_archived_banner"
              className="flex items-center gap-2.5 rounded-2xl border border-amber-500/40 bg-amber-500/15 px-4 py-3 text-xs font-semibold text-amber-900 dark:text-amber-100"
            >
              <Archive className="h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{strings.card_archived_banner}</span>
            </div>
          )}
          {/* Gallery */}
          {galleryBase64List.length > 0 ? (
            <div className="no-scrollbar flex items-center gap-2.5 overflow-x-auto pb-1">
              {galleryBase64List.map((b64, idx) => {
                const isPortrait = photoOrientations[idx] === 'portrait';
                return (
                  <button
                    key={idx}
                    type="button"
                    data-testid={`detail_photo_${idx}`}
                    data-orientation={isPortrait ? 'portrait' : 'landscape'}
                    onClick={() => setLightboxImage(b64)}
                    className={`relative shrink-0 overflow-hidden rounded-2xl border border-border bg-surface-variant ${
                      isPortrait ? 'h-64 w-48' : 'h-56 w-72'
                    }`}
                  >
                    <BlobImage
                      base64={b64}
                      alt={`${animal.name} photo ${idx + 1}`}
                      onDimensions={(w, h) => {
                        const next = h > w ? 'portrait' : 'landscape';
                        setPhotoOrientations((prev) =>
                          prev[idx] === next ? prev : { ...prev, [idx]: next }
                        );
                      }}
                      className="h-full w-full object-cover"
                    />
                  </button>
                );
              })}
            </div>
          ) : (
            <div className="flex h-40 items-center justify-center rounded-2xl border border-dashed border-border bg-surface text-xs text-muted-fg">
              {strings.noPhotos}
            </div>
          )}

          {/* Title & status */}
          <section className="rounded-2xl border border-border bg-surface p-4 shadow-sm">
            <div className="flex flex-wrap items-start justify-between gap-2">
              <div>
                <h1
                  data-testid="detail_animal_name"
                  className="font-display text-2xl font-extrabold text-fg"
                >
                  {animal.name}
                </h1>
                <p className="mt-0.5 text-sm text-muted-fg">
                  {strings.speciesLabels[animal.species]} • {strings.sexLabels[animal.sex]}
                  {animal.age ? ` • ${animal.age}` : ''}
                </p>
              </div>
              <span
                className="rounded-full px-3 py-1 text-xs font-bold text-white"
                style={{ backgroundColor: STATUS_COLORS[animal.status] }}
              >
                {strings.statusLabels[animal.status]}
              </span>
            </div>

            <div className="mt-2.5 flex flex-wrap items-center gap-2">
              <span
                data-testid={`sterilization_badge_${animal.sterilizationStatus}`}
                className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold ${
                  animal.sterilizationStatus === 'sterilized'
                    ? 'border-emerald-600/30 bg-emerald-500/15 text-emerald-700 dark:text-emerald-300'
                    : animal.sterilizationStatus === 'not_sterilized'
                      ? 'border-amber-600/30 bg-amber-500/15 text-amber-700 dark:text-amber-300'
                      : 'border-border bg-surface-variant text-muted-fg'
                }`}
              >
                {strings.sterilizationLabels[animal.sterilizationStatus]}
              </span>
              {teamBadgeName && (
                <span
                  data-testid="detail_team_badge"
                  className="inline-flex items-center gap-1 rounded-full bg-primary-container px-2.5 py-0.5 text-xs font-semibold text-primary"
                >
                  <Users className="h-3 w-3 shrink-0" aria-hidden="true" />
                  <span>{teamBadgeName}</span>
                </span>
              )}
              {animal.isPrivate && (
                <InfoTooltip
                  text={strings.private_badge_tooltip}
                  triggerLabel={strings.private_badge_label}
                  triggerTestId="detail_private_badge"
                  tooltipTestId="detail_private_tooltip"
                  align="left"
                >
                  <span className="inline-flex items-center gap-1 rounded-full border border-amber-500/40 bg-amber-500/15 px-2.5 py-0.5 text-xs font-semibold text-amber-800 dark:text-amber-200">
                    <Lock className="h-3 w-3 shrink-0" aria-hidden="true" />
                    <span>{strings.private_badge_label}</span>
                  </span>
                </InfoTooltip>
              )}
              {formatVolunteerDisplay(animal.createdByName, animal.createdByEmail) && (
                <span
                  data-testid="detail_volunteer_attribution"
                  className="inline-flex items-center gap-1 rounded-full bg-surface-variant px-2.5 py-0.5 text-xs font-medium text-muted-fg"
                >
                  <UserIcon className="h-3 w-3 shrink-0 text-primary" />
                  <span>
                    {strings.reportedByLabel}:{' '}
                    {formatVolunteerDisplay(animal.createdByName, animal.createdByEmail)}
                  </span>
                </span>
              )}
            </div>

            {/* "Take under care" CTA + ⓘ tooltip (shown ONLY for unowned cards when user has >= 1 active team) */}
            {canClaimTeam && (
              <div className="mt-3 flex items-center gap-2">
                <button
                  type="button"
                  disabled={actionBusy}
                  data-testid="detail_claim_team_btn"
                  onClick={() => {
                    if (userActiveTeams.length === 1) {
                      void handleClaimIntoTeam(userActiveTeams[0].id);
                    } else {
                      setClaimPickerOpen(true);
                    }
                  }}
                  className="inline-flex min-h-[44px] items-center gap-1.5 rounded-xl bg-primary px-4 text-xs font-bold text-on-primary shadow-sm hover:opacity-95 disabled:opacity-60"
                >
                  <Users className="h-4 w-4" aria-hidden="true" />
                  <span>{strings.claim_team_btn}</span>
                </button>
                <InfoTooltip
                  text={strings.claim_team_tooltip}
                  triggerLabel={strings.claim_team_btn}
                  triggerTestId="detail_claim_team_info"
                  tooltipTestId="detail_claim_team_tooltip"
                  align="left"
                >
                  <span className="flex h-9 w-9 items-center justify-center rounded-full border border-border bg-bg text-primary hover:bg-surface-variant">
                    <Info className="h-4 w-4" aria-hidden="true" />
                  </span>
                </InfoTooltip>
              </div>
            )}

            {!animal.createdByApprovedUser && (
              <div className="mt-2.5">
                <UnverifiedSubmissionBadge strings={strings} />
              </div>
            )}

            {animal.urgentAdoption && (
              <div className="mt-3 flex items-start gap-2 rounded-xl bg-secondary/15 p-3 text-xs text-fg">
                <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-secondary" />
                <div>
                  <p className="font-bold text-secondary">{strings.urgentAdoptionLabel}</p>
                  {animal.urgentReason && <p className="mt-0.5">{animal.urgentReason}</p>}
                </div>
              </div>
            )}

            {isLockedPlaced && (
              <p className="mt-3 flex items-center gap-1.5 rounded-xl bg-surface-variant px-3 py-2 text-xs text-muted-fg">
                <Lock className="h-3.5 w-3.5 shrink-0" />
                <span>{strings.placedLockedHint}</span>
              </p>
            )}

            {/* Quick status switcher */}
            {canEditThis && (
              <div className="mt-4">
                <label className="text-xs font-semibold uppercase tracking-wide text-muted-fg">
                  {strings.statusLabel}
                </label>
                <div className="mt-1.5 grid grid-cols-2 gap-2">
                  {STATUS_ORDER.map((st) => {
                    const active = animal.status === st;
                    return (
                      <button
                        key={st}
                        type="button"
                        disabled={updatingStatus}
                        onClick={() => handleStatusSelect(st)}
                        className={`min-h-[44px] rounded-xl border px-3 text-xs font-semibold transition ${
                          active
                            ? 'border-transparent text-white shadow-sm'
                            : 'border-border bg-bg text-fg hover:bg-surface-variant'
                        }`}
                        style={active ? { backgroundColor: STATUS_COLORS[st] } : undefined}
                      >
                        {strings.statusLabels[st]}
                      </button>
                    );
                  })}
                </div>

                {shelterPromptStatus === 'IN_SHELTER' && (
                  <div className="mt-3 rounded-xl border border-primary/30 bg-primary-container/40 p-3">
                    <label className="block text-xs font-semibold text-primary">
                      {strings.shelterNameLabel}
                    </label>
                    <input
                      type="text"
                      value={shelterInput}
                      onChange={(e) => setShelterInput(e.target.value)}
                      placeholder={strings.shelterNamePlaceholder}
                      className="mt-1.5 min-h-[44px] w-full rounded-xl border border-border bg-surface px-3 text-base text-fg"
                    />
                    <div className="mt-2 flex gap-2">
                      <button
                        type="button"
                        disabled={updatingStatus}
                        onClick={() => void commitStatusChange('IN_SHELTER', shelterInput)}
                        className="min-h-[44px] flex-1 rounded-xl bg-primary text-xs font-semibold text-on-primary"
                      >
                        {strings.save}
                      </button>
                      <button
                        type="button"
                        onClick={() => setShelterPromptStatus(null)}
                        className="min-h-[44px] rounded-xl border border-border bg-surface px-3 text-xs font-semibold text-fg"
                      >
                        {strings.cancel}
                      </button>
                    </div>
                  </div>
                )}

                {adopterPromptOpen && (
                  <div
                    data-testid="detail_adopter_prompt"
                    className="mt-3 space-y-2.5 rounded-xl border border-emerald-600/30 bg-emerald-500/10 p-3"
                  >
                    <div>
                      <p className="flex items-center gap-1.5 text-xs font-bold text-emerald-700 dark:text-emerald-300">
                        <Home className="h-3.5 w-3.5 shrink-0" />
                        <span>{strings.newOwnerSectionTitle}</span>
                      </p>
                      <p className="mt-0.5 text-[11px] text-muted-fg">
                        {strings.adopterPromptHint}
                      </p>
                    </div>
                    <input
                      type="text"
                      maxLength={120}
                      value={adopterNameInput}
                      data-testid="detail_prompt_adopter_name"
                      onChange={(e) => setAdopterNameInput(e.target.value)}
                      placeholder={`${strings.adopterNameLabel} (${strings.adopterNamePlaceholder})`}
                      className="min-h-[44px] w-full rounded-xl border border-border bg-surface px-3 text-base text-fg"
                    />
                    <input
                      type="tel"
                      inputMode="tel"
                      maxLength={40}
                      value={adopterPhoneInput}
                      data-testid="detail_prompt_adopter_phone"
                      onChange={(e) => setAdopterPhoneInput(e.target.value)}
                      placeholder={`${strings.adopterPhoneLabel} (${strings.adopterPhonePlaceholder})`}
                      className="min-h-[44px] w-full rounded-xl border border-border bg-surface px-3 text-base text-fg"
                    />
                    <textarea
                      rows={2}
                      maxLength={250}
                      value={adopterAddressInput}
                      data-testid="detail_prompt_adopter_address"
                      onChange={(e) => setAdopterAddressInput(e.target.value)}
                      placeholder={`${strings.adopterAddressLabel} (${strings.adopterAddressPlaceholder})`}
                      className="w-full rounded-xl border border-border bg-surface p-3 text-base text-fg"
                    />
                    <div className="flex gap-2">
                      <button
                        type="button"
                        disabled={updatingStatus}
                        data-testid="detail_prompt_adopter_save"
                        onClick={() =>
                          void commitStatusChange('PLACED', '', {
                            adopterName: adopterNameInput,
                            adopterPhone: adopterPhoneInput,
                            adopterAddress: adopterAddressInput
                          })
                        }
                        className="min-h-[44px] flex-1 rounded-xl bg-emerald-600 text-xs font-semibold text-white hover:bg-emerald-700 disabled:opacity-60"
                      >
                        {strings.save}
                      </button>
                      <button
                        type="button"
                        data-testid="detail_prompt_adopter_cancel"
                        onClick={() => setAdopterPromptOpen(false)}
                        className="min-h-[44px] rounded-xl border border-border bg-surface px-3 text-xs font-semibold text-fg"
                      >
                        {strings.cancel}
                      </button>
                    </div>
                  </div>
                )}

                {fosterPromptOpen && (
                  <div
                    data-testid="detail_foster_prompt"
                    className="mt-3 space-y-2.5 rounded-xl border border-blue-600/30 bg-blue-500/10 p-3"
                  >
                    <div>
                      <p className="flex items-center gap-1.5 text-xs font-bold text-blue-700 dark:text-blue-300">
                        <Home className="h-3.5 w-3.5 shrink-0" />
                        <span>{strings.fosterSectionTitle}</span>
                      </p>
                      <p className="mt-0.5 text-[11px] text-muted-fg">
                        {strings.fosterPromptHint}
                      </p>
                    </div>
                    <input
                      type="text"
                      maxLength={120}
                      value={fosterNameInput}
                      data-testid="detail_prompt_foster_name"
                      onChange={(e) => setFosterNameInput(e.target.value)}
                      placeholder={`${strings.fosterNameLabel} (${strings.fosterNamePlaceholder})`}
                      className="min-h-[44px] w-full rounded-xl border border-border bg-surface px-3 text-base text-fg"
                    />
                    <input
                      type="tel"
                      inputMode="tel"
                      maxLength={40}
                      value={fosterPhoneInput}
                      data-testid="detail_prompt_foster_phone"
                      onChange={(e) => setFosterPhoneInput(e.target.value)}
                      placeholder={`${strings.fosterPhoneLabel} (${strings.fosterPhonePlaceholder})`}
                      className="min-h-[44px] w-full rounded-xl border border-border bg-surface px-3 text-base text-fg"
                    />
                    <textarea
                      rows={2}
                      maxLength={250}
                      value={fosterAddressInput}
                      data-testid="detail_prompt_foster_address"
                      onChange={(e) => setFosterAddressInput(e.target.value)}
                      placeholder={`${strings.fosterAddressLabel} (${strings.fosterAddressPlaceholder})`}
                      className="w-full rounded-xl border border-border bg-surface p-3 text-base text-fg"
                    />
                    <div className="flex gap-2">
                      <button
                        type="button"
                        disabled={updatingStatus}
                        data-testid="detail_prompt_foster_save"
                        onClick={() =>
                          void commitStatusChange('IN_FOSTER', '', undefined, {
                            fosterName: fosterNameInput,
                            fosterPhone: fosterPhoneInput,
                            fosterAddress: fosterAddressInput
                          })
                        }
                        className="min-h-[44px] flex-1 rounded-xl bg-blue-600 text-xs font-semibold text-white hover:bg-blue-700 disabled:opacity-60"
                      >
                        {strings.save}
                      </button>
                      <button
                        type="button"
                        data-testid="detail_prompt_foster_cancel"
                        onClick={() => setFosterPromptOpen(false)}
                        className="min-h-[44px] rounded-xl border border-border bg-surface px-3 text-xs font-semibold text-fg"
                      >
                        {strings.cancel}
                      </button>
                    </div>
                  </div>
                )}
              </div>
            )}

            {/* Tags & ID Tag */}
            {(animal.tagNumber || animal.tags.length > 0) && (
              <div className="mt-4 flex flex-wrap gap-1.5">
                {animal.tagNumber && (
                  <button
                    type="button"
                    onClick={() => jumpToTagSearch(animal.tagNumber)}
                    className="inline-flex min-h-[36px] items-center gap-1 rounded-full border border-border bg-bg px-3 text-xs font-semibold text-fg"
                  >
                    ID: {animal.tagNumber}
                  </button>
                )}
                {animal.tags.map((tag) => (
                  <button
                    key={tag}
                    type="button"
                    data-testid={`detail_tag_chip_${tag.toLowerCase()}`}
                    onClick={() => jumpToTagSearch(tag)}
                    className="inline-flex min-h-[36px] items-center gap-1 rounded-full bg-primary-container px-3 text-xs font-semibold text-primary hover:opacity-90"
                  >
                    <Hash className="h-3 w-3" />
                    <span>{tag}</span>
                  </button>
                ))}
              </div>
            )}
          </section>

          {/* New Owner Information Card (PLACED pets) */}
          {animal.status === 'PLACED' && hasAdopterInfo(animal) && (
            <section
              data-testid="detail_adopter_card"
              className="space-y-2.5 rounded-2xl border border-emerald-600/30 bg-emerald-500/10 p-4 shadow-sm"
            >
              <h2 className="flex items-center gap-1.5 font-display text-sm font-bold text-emerald-700 dark:text-emerald-300">
                <Home className="h-4 w-4 shrink-0" />
                <span>{strings.newOwnerSectionTitle}</span>
              </h2>
              {animal.adopterName.trim() && (
                <p
                  data-testid="detail_adopter_name"
                  className="flex items-center gap-2 text-sm font-semibold text-fg"
                >
                  <UserIcon className="h-4 w-4 shrink-0 text-muted-fg" />
                  <span>{animal.adopterName}</span>
                </p>
              )}
              {animal.adopterPhone.trim() && (
                <a
                  href={`tel:${animal.adopterPhone.trim()}`}
                  data-testid="detail_adopter_phone"
                  className="inline-flex min-h-[44px] items-center gap-2 rounded-xl px-1 text-sm font-semibold text-emerald-700 underline decoration-emerald-600/40 underline-offset-2 hover:text-emerald-800 dark:text-emerald-300"
                >
                  <Phone className="h-4 w-4 shrink-0" />
                  <span>{animal.adopterPhone}</span>
                </a>
              )}
              {animal.adopterAddress.trim() && (
                <p
                  data-testid="detail_adopter_address"
                  className="flex items-start gap-2 text-sm text-fg"
                >
                  <MapPin className="mt-0.5 h-4 w-4 shrink-0 text-muted-fg" />
                  <span className="whitespace-pre-wrap">{animal.adopterAddress}</span>
                </p>
              )}
            </section>
          )}

          {/* Foster Care Contact Card (IN_FOSTER pets) */}
          {animal.status === 'IN_FOSTER' && hasFosterInfo(animal) && (
            <section
              data-testid="detail_foster_card"
              className="space-y-2.5 rounded-2xl border border-blue-600/30 bg-blue-500/10 p-4 shadow-sm"
            >
              <h2 className="flex items-center gap-1.5 font-display text-sm font-bold text-blue-700 dark:text-blue-300">
                <Home className="h-4 w-4 shrink-0" />
                <span>{strings.fosterSectionTitle}</span>
              </h2>
              {animal.fosterName.trim() && (
                <p
                  data-testid="detail_foster_name"
                  className="flex items-center gap-2 text-sm font-semibold text-fg"
                >
                  <UserIcon className="h-4 w-4 shrink-0 text-muted-fg" />
                  <span>{animal.fosterName}</span>
                </p>
              )}
              {animal.fosterPhone.trim() && (
                <a
                  href={`tel:${animal.fosterPhone.trim()}`}
                  data-testid="detail_foster_phone"
                  className="inline-flex min-h-[44px] items-center gap-2 rounded-xl px-1 text-sm font-semibold text-blue-700 underline decoration-blue-600/40 underline-offset-2 hover:text-blue-800 dark:text-blue-300"
                >
                  <Phone className="h-4 w-4 shrink-0" />
                  <span>{animal.fosterPhone}</span>
                </a>
              )}
              {animal.fosterAddress.trim() && (
                <p
                  data-testid="detail_foster_address"
                  className="flex items-start gap-2 text-sm text-fg"
                >
                  <MapPin className="mt-0.5 h-4 w-4 shrink-0 text-muted-fg" />
                  <span className="whitespace-pre-wrap">{animal.fosterAddress}</span>
                </p>
              )}
            </section>
          )}

          {/* Location & Maps */}
          <section className="rounded-2xl border border-border bg-surface p-4 shadow-sm">
            <div className="flex items-start justify-between gap-3">
              <div className="min-w-0">
                <p className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-muted-fg">
                  <MapPin className="h-3.5 w-3.5 text-primary" />
                  <span>{strings.locationLabel}</span>
                </p>
                <p className="mt-1 text-sm font-medium text-fg">
                  {animal.shelterName ? `${animal.shelterName} — ` : ''}
                  {animal.locationLabel || `${animal.latitude.toFixed(5)}, ${animal.longitude.toFixed(5)}`}
                </p>
                <p className="mt-0.5 font-mono text-[11px] text-muted-fg">
                  {animal.latitude.toFixed(5)}, {animal.longitude.toFixed(5)}
                </p>
              </div>
              <a
                href={buildExternalMapsUrl(
                  animal.latitude,
                  animal.longitude,
                  animal.locationLabel || animal.name
                )}
                target="_blank"
                rel="noreferrer"
                className="flex min-h-[44px] shrink-0 items-center gap-1.5 rounded-xl bg-primary-container px-3.5 text-xs font-semibold text-primary"
              >
                <Navigation className="h-4 w-4" />
                <span>{strings.openInMaps}</span>
              </a>
            </div>
          </section>

          {/* Health Notes & Vaccinations */}
          {(animal.healthNotes ||
            animal.vaccinations.length > 0 ||
            animal.medicalCardName ||
            animal.medicalCardSummary ||
            medicalDocs.length > 0) && (
            <section className="space-y-3 rounded-2xl border border-border bg-surface p-4 shadow-sm">
              {animal.healthNotes && (
                <div>
                  <h2 className="text-xs font-semibold uppercase tracking-wide text-muted-fg">
                    {strings.healthNotesLabel}
                  </h2>
                  <p className="mt-1 whitespace-pre-wrap text-sm leading-relaxed text-fg">
                    {animal.healthNotes}
                  </p>
                </div>
              )}

              {animal.vaccinations.length > 0 && (
                <div>
                  <h2 className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-muted-fg">
                    <Syringe className="h-3.5 w-3.5 text-primary" />
                    <span>{strings.vaccinationsLabel}</span>
                  </h2>
                  <div className="mt-1.5 flex flex-wrap gap-1.5">
                    {animal.vaccinations.map((v, i) => (
                      <span
                        key={`${v}_${i}`}
                        className="rounded-full bg-surface-variant px-2.5 py-1 text-xs font-medium text-fg"
                      >
                        {v}
                      </span>
                    ))}
                  </div>
                </div>
              )}

              {(animal.medicalCardName || animal.medicalCardSummary || medicalDocs.length > 0) && (
                <div
                  data-testid="detail_medcard_section"
                  className="space-y-2.5 rounded-xl bg-surface-variant p-3 text-xs text-fg"
                >
                  <p className="flex items-center gap-1.5 font-semibold text-primary">
                    <FileText className="h-3.5 w-3.5 shrink-0" />
                    <span>{animal.medicalCardName || strings.medicalCardTitle}</span>
                  </p>
                  {animal.medicalCardSummary && (
                    <p className="whitespace-pre-wrap leading-relaxed">
                      {animal.medicalCardSummary}
                    </p>
                  )}
                  {medicalDocs.length > 0 && (
                    <div className="flex flex-wrap gap-2 pt-0.5">
                      {medicalDocs.map((docItem, idx) => (
                        <button
                          key={docItem.id}
                          type="button"
                          data-testid={`detail_medcard_doc_${idx}`}
                          disabled={!docItem.dataBase64}
                          onClick={() => docItem.dataBase64 && setLightboxImage(docItem.dataBase64)}
                          className="relative h-20 w-20 overflow-hidden rounded-xl border border-border bg-surface text-left"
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
                              <span className="line-clamp-2 break-all">{docItem.fileName || 'PDF'}</span>
                            </div>
                          )}
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              )}
            </section>
          )}

          {/* Record History Timeline */}
          <section
            data-testid="detail_history_card"
            className="rounded-2xl border border-border bg-surface p-4 shadow-sm"
          >
            <h2 className="flex items-center gap-1.5 font-display text-sm font-bold text-fg">
              <Clock className="h-4 w-4 text-primary" />
              <span>{strings.recordHistoryTitle}</span>
            </h2>

            <ol className="mt-3 space-y-2.5 border-l-2 border-primary-container pl-3.5 text-xs">
              {latestNode && (
                <li data-testid="detail_history_latest">
                  <p className="font-semibold text-primary">{strings.latestUpdateLabel}</p>
                  <p className="text-fg">
                    {formatTimestamp(latestNode.timestamp, language)} {strings.byLabel}{' '}
                    <span className="font-medium">{latestNode.actorName}</span>
                  </p>
                </li>
              )}

              {previousNodes.length > 0 && (
                <li>
                  <button
                    type="button"
                    data-testid="detail_history_expand_button"
                    onClick={() => setShowOlderHistory((prev) => !prev)}
                    className="inline-flex min-h-[36px] items-center gap-1 rounded-lg bg-surface-variant px-2.5 text-xs font-semibold text-primary"
                  >
                    {showOlderHistory ? (
                      <ChevronUp className="h-3.5 w-3.5" />
                    ) : (
                      <ChevronDown className="h-3.5 w-3.5" />
                    )}
                    <span>
                      {showOlderHistory ? strings.hideOlderUpdates : strings.showOlderUpdates} (
                      {previousNodes.length})
                    </span>
                  </button>

                  {showOlderHistory && (
                    <ul className="mt-2 space-y-2">
                      {previousNodes.map((node, idx) => (
                        <li
                          key={idx}
                          data-testid={`detail_history_prev_${idx + 1}`}
                          className="rounded-lg bg-bg p-2"
                        >
                          <p className="text-fg">
                            {formatTimestamp(node.timestamp, language)} {strings.byLabel}{' '}
                            <span className="font-medium">{node.actorName}</span>
                          </p>
                        </li>
                      ))}
                    </ul>
                  )}
                </li>
              )}

              {createdNode && (
                <li data-testid="detail_history_created">
                  <p className="font-semibold text-muted-fg">{strings.createdLabel}</p>
                  <p className="text-fg">
                    {formatTimestamp(createdNode.timestamp, language)} {strings.byLabel}{' '}
                    <span className="font-medium">{createdNode.actorName}</span>
                  </p>
                </li>
              )}
            </ol>
          </section>

          {/* Prominent Share CTA */}
          <button
            type="button"
            onClick={() => void handleShare()}
            className="flex min-h-[52px] w-full items-center justify-center gap-2 rounded-2xl bg-secondary px-4 text-sm font-bold text-white shadow-md active:scale-[0.99]"
          >
            <Share2 className="h-4 w-4" />
            <span>{strings.shareUrgent}</span>
          </button>
        </div>
      </div>

      {/* Full-screen lightbox */}
      {lightboxImage && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-[1100] flex items-center justify-center bg-black/90 p-4"
          onClick={() => setLightboxImage(null)}
        >
          <button
            type="button"
            aria-label={strings.dismiss}
            onClick={() => setLightboxImage(null)}
            className="safe-top absolute right-4 top-4 flex h-12 w-12 items-center justify-center rounded-full bg-white/15 text-white"
          >
            <X className="h-6 w-6" />
          </button>
          <BlobImage
            base64={lightboxImage}
            alt={animal.name}
            className="max-h-[85dvh] max-w-full rounded-xl object-contain"
          />
        </div>
      )}
      {/* Multi-team picker modal for "Take under care" */}
      {claimPickerOpen && (
        <div
          role="dialog"
          aria-modal="true"
          data-testid="detail_claim_team_picker"
          className="fixed inset-0 z-[1150] flex items-center justify-center bg-black/60 p-4 backdrop-blur-sm"
        >
          <div className="w-full max-w-sm space-y-3 rounded-2xl border border-border bg-surface p-5 shadow-2xl">
            <h3 className="font-display text-base font-extrabold text-fg">
              {strings.chooseTeamTitle}
            </h3>
            <div className="space-y-2">
              {userActiveTeams.map((team) => (
                <button
                  key={team.id}
                  type="button"
                  disabled={actionBusy}
                  data-testid={`detail_claim_team_option_${team.id}`}
                  onClick={() => void handleClaimIntoTeam(team.id)}
                  className="flex min-h-[48px] w-full items-center justify-between rounded-xl border border-border bg-bg px-4 text-left text-sm font-semibold text-fg hover:border-primary"
                >
                  <span>{team.name}</span>
                  <Users className="h-4 w-4 text-primary" aria-hidden="true" />
                </button>
              ))}
            </div>
            <button
              type="button"
              onClick={() => setClaimPickerOpen(false)}
              className="min-h-[44px] w-full rounded-xl border border-border bg-bg text-xs font-semibold text-muted-fg"
            >
              {strings.cancel}
            </button>
          </div>
        </div>
      )}

      {/* Mark as duplicate confirmation modal */}
      {duplicateConfirmOpen && (
        <div
          role="dialog"
          aria-modal="true"
          data-testid="detail_duplicate_confirm_dialog"
          className="fixed inset-0 z-[1150] flex items-center justify-center bg-black/60 p-4 backdrop-blur-sm"
        >
          <div className="w-full max-w-md space-y-4 rounded-2xl border border-border bg-surface p-5 shadow-2xl">
            <p className="text-sm font-semibold leading-relaxed text-fg">
              {strings.mark_duplicate_confirm}
            </p>
            <div className="flex items-center justify-end gap-2">
              <button
                type="button"
                data-testid="detail_duplicate_confirm_cancel"
                onClick={() => setDuplicateConfirmOpen(false)}
                className="min-h-[44px] rounded-xl border border-border bg-bg px-4 text-xs font-semibold text-fg"
              >
                {strings.cancel}
              </button>
              <button
                type="button"
                disabled={actionBusy}
                data-testid="detail_duplicate_confirm_accept"
                onClick={() => void handleConfirmMarkDuplicate()}
                className="min-h-[44px] rounded-xl bg-amber-600 px-4 text-xs font-bold text-white hover:bg-amber-700"
              >
                {strings.mark_duplicate_action}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
