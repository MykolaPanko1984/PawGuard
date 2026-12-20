import React, { useMemo, useState } from 'react';
import {
  AlertTriangle,
  Archive,
  Ban,
  CheckCircle2,
  Download,
  Edit3,
  LockOpen,
  Plus,
  RotateCcw,
  Search,
  Shield,
  Users,
  X
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import {
  AnimalRecord,
  AnimalStatus,
  MAX_TEAMS_LIMIT,
  STATUS_COLORS,
  UserProfile,
  UserRole,
  UserStatus,
  escapeCsvCell,
  formatTimestamp,
  isProtectedAdminProfile,
  isValidTeamId
} from '../types/models';
import { logReportExported, updateUserRole } from '../firebase/repository';
import {
  createTeam,
  findUserByExactEmailForAdmin,
  listArchivedAnimalsForAdmin,
  restoreAnimal,
  updateTeam,
  updateUserTeams
} from '../firebase/v1DataLayer';
import { AccountStatusPill } from './Banners';

const STATUSES: AnimalStatus[] = ['ON_STREET', 'IN_SHELTER', 'IN_FOSTER', 'PLACED'];
const ROLES: UserRole[] = ['admin', 'volunteer', 'viewer'];
type UserStatusFilter = 'all' | UserStatus;

export const AdminDashboardView: React.FC = () => {
  const {
    firebase,
    profile,
    isAdmin,
    animals,
    allUsers,
    activityLogs,
    teamsMap,
    teamsList,
    activeTeams,
    refreshTeamsDirectory,
    refreshMyTeamAnimals,
    clearAreaSearch,
    approveUser,
    blockUser,
    unblockUser,
    language,
    strings,
    showToast
  } = useApp();

  const [updatingUid, setUpdatingUid] = useState<string | null>(null);
  const [userSearch, setUserSearch] = useState('');
  const [userFilter, setUserFilter] = useState<UserStatusFilter>('all');
  const [blockingUser, setBlockingUser] = useState<UserProfile | null>(null);
  const [blockReason, setBlockReason] = useState('');

  // Exact email lookup result (1-doc bounded read)
  const [emailLookupBusy, setEmailLookupBusy] = useState(false);
  const [emailLookupResult, setEmailLookupResult] = useState<UserProfile | null>(null);
  const [emailLookupNotFound, setEmailLookupNotFound] = useState(false);

  // Teams CRUD state
  const [newTeamId, setNewTeamId] = useState('');
  const [newTeamName, setNewTeamName] = useState('');
  const [teamBusy, setTeamBusy] = useState(false);
  const [teamFormError, setTeamFormError] = useState<string | null>(null);
  const [renamingTeamId, setRenamingTeamId] = useState<string | null>(null);
  const [renamingTeamName, setRenamingTeamName] = useState('');

  // Edit user teams modal state
  const [editingTeamsUser, setEditingTeamsUser] = useState<UserProfile | null>(null);
  const [selectedUserTeamIds, setSelectedUserTeamIds] = useState<string[]>([]);
  const [savingUserTeams, setSavingUserTeams] = useState(false);

  // Archived animals section state
  const [showArchived, setShowArchived] = useState(false);
  const [archivedAnimals, setArchivedAnimals] = useState<AnimalRecord[]>([]);
  const [archivedLoading, setArchivedLoading] = useState(false);
  const [restoringAnimalId, setRestoringAnimalId] = useState<string | null>(null);

  const isTeamLimitReached = teamsList.length >= MAX_TEAMS_LIMIT;

  const metrics = useMemo(() => {
    const total = animals.length;
    const urgent = animals.filter((a) => a.urgentAdoption).length;
    const vaccinated = animals.filter((a) => a.vaccinations.length > 0).length;
    const vaccPct = total > 0 ? Math.round((vaccinated / total) * 100) : 0;
    const byStatus: Record<AnimalStatus, number> = {
      ON_STREET: 0,
      IN_SHELTER: 0,
      IN_FOSTER: 0,
      PLACED: 0
    };
    for (const a of animals) {
      byStatus[a.status] += 1;
    }
    return { total, urgent, vaccPct, byStatus };
  }, [animals]);

  const combinedUsers = useMemo(() => {
    if (!emailLookupResult) return allUsers;
    if (allUsers.some((u) => u.uid === emailLookupResult.uid)) return allUsers;
    return [emailLookupResult, ...allUsers];
  }, [allUsers, emailLookupResult]);

  const userCounts = useMemo(() => {
    let pending = 0;
    let approved = 0;
    let blocked = 0;
    for (const u of combinedUsers) {
      if (u.status === 'pending') pending += 1;
      else if (u.status === 'blocked') blocked += 1;
      else approved += 1;
    }
    return { all: combinedUsers.length, pending, approved, blocked };
  }, [combinedUsers]);

  const filteredUsers = useMemo(() => {
    const q = userSearch.trim().toLowerCase();
    const order: Record<UserStatus, number> = { pending: 0, approved: 1, blocked: 2 };
    return combinedUsers
      .filter((u) => {
        const matchesStatus = userFilter === 'all' || u.status === userFilter;
        const matchesQuery =
          !q ||
          u.displayName.toLowerCase().includes(q) ||
          u.email.toLowerCase().includes(q);
        return matchesStatus && matchesQuery;
      })
      .sort(
        (a, b) =>
          order[a.status] - order[b.status] || a.displayName.localeCompare(b.displayName)
      );
  }, [combinedUsers, userSearch, userFilter]);

  if (!isAdmin) {
    return (
      <div className="flex h-full items-center justify-center p-6 text-center">
        <div className="max-w-sm rounded-3xl border border-border bg-surface p-6">
          <Shield className="mx-auto h-10 w-10 text-muted-fg" />
          <p className="mt-3 text-sm font-semibold text-fg">{strings.viewerReadOnlyHint}</p>
        </div>
      </div>
    );
  }

  const handleExportCsv = async () => {
    const header = [
      'ID',
      'Name',
      'Species',
      'Status',
      'Shelter',
      'AdopterName',
      'AdopterPhone',
      'AdopterAddress',
      'FosterName',
      'FosterPhone',
      'FosterAddress',
      'Age',
      'Sex',
      'TagNumber',
      'Tags',
      'Urgent',
      'VerifiedSubmission',
      'Location',
      'Latitude',
      'Longitude',
      'UpdatedAt'
    ];
    const rows = animals.map((a) =>
      [
        a.id,
        a.name,
        a.species,
        a.status,
        a.shelterName,
        a.status === 'PLACED' ? a.adopterName : '',
        a.status === 'PLACED' ? a.adopterPhone : '',
        a.status === 'PLACED' ? a.adopterAddress : '',
        a.status === 'IN_FOSTER' ? a.fosterName : '',
        a.status === 'IN_FOSTER' ? a.fosterPhone : '',
        a.status === 'IN_FOSTER' ? a.fosterAddress : '',
        a.age,
        a.sex,
        a.tagNumber,
        a.tags.join('; '),
        a.urgentAdoption ? 'YES' : 'NO',
        a.createdByApprovedUser ? 'YES' : 'NO',
        a.locationLabel,
        String(a.latitude),
        String(a.longitude),
        a.updatedAt ? a.updatedAt.toDate().toISOString() : ''
      ]
        .map(escapeCsvCell)
        .join(',')
    );
    const csv = [header.join(','), ...rows].join('\n');
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `pawguard-export-${new Date().toISOString().slice(0, 10)}.csv`;
    link.click();
    URL.revokeObjectURL(url);

    if (firebase && profile) {
      try {
        await logReportExported(firebase.db, profile, animals.length);
      } catch {
        // Non-blocking audit log
      }
    }
    showToast(`${strings.exportCsv}: ${animals.length}`);
  };

  const handleConfirmBlock = async () => {
    if (!blockingUser) return;
    const target = blockingUser;
    const reason = blockReason.trim();
    setBlockingUser(null);
    setUpdatingUid(target.uid);
    try {
      await blockUser(target, reason);
    } catch (err: unknown) {
      showToast((err as { message?: string })?.message ?? 'Block failed');
    } finally {
      setUpdatingUid(null);
    }
  };

  const handleCreateTeam = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!firebase || !profile || teamBusy || isTeamLimitReached) return;
    const cleanId = newTeamId.trim().toLowerCase();
    const cleanName = newTeamName.trim();
    if (!isValidTeamId(cleanId)) {
      setTeamFormError(strings.adminTeamIdInvalidError);
      return;
    }
    if (cleanName.length < 2 || cleanName.length > 80) {
      setTeamFormError(strings.adminTeamNameInvalidError);
      return;
    }
    setTeamFormError(null);
    setTeamBusy(true);
    try {
      await createTeam(firebase.db, profile, cleanId, cleanName);
      setNewTeamId('');
      setNewTeamName('');
      await refreshTeamsDirectory(true);
      showToast(`${strings.adminCreateTeamAction}: ${cleanName}`);
    } catch (err: unknown) {
      const msg = (err as { message?: string })?.message ?? 'Create team failed';
      setTeamFormError(msg);
      showToast(msg);
    } finally {
      setTeamBusy(false);
    }
  };

  const handleSaveRenameTeam = async (teamId: string, isActive: boolean) => {
    if (!firebase || !profile || teamBusy) return;
    const cleanName = renamingTeamName.trim();
    if (cleanName.length < 2 || cleanName.length > 80) {
      setTeamFormError(strings.adminTeamNameInvalidError);
      return;
    }
    setTeamFormError(null);
    setTeamBusy(true);
    try {
      await updateTeam(firebase.db, profile, teamId, cleanName, isActive);
      setRenamingTeamId(null);
      setRenamingTeamName('');
      await refreshTeamsDirectory(true);
      showToast(`${cleanName}`);
    } catch (err: unknown) {
      showToast((err as { message?: string })?.message ?? 'Rename failed');
    } finally {
      setTeamBusy(false);
    }
  };

  const handleToggleTeamActive = async (teamId: string, teamName: string, currentActive: boolean) => {
    if (!firebase || !profile || teamBusy) return;
    setTeamBusy(true);
    try {
      await updateTeam(firebase.db, profile, teamId, teamName, !currentActive);
      await refreshTeamsDirectory(true);
      showToast(
        !currentActive
          ? `${teamName} — ${strings.admin_team_reactivate_action}`
          : `${teamName} — ${strings.admin_team_deactivate_action}`
      );
    } catch (err: unknown) {
      showToast((err as { message?: string })?.message ?? 'Team update failed');
    } finally {
      setTeamBusy(false);
    }
  };

  const handleExactEmailLookup = async () => {
    if (!firebase || !userSearch.trim() || emailLookupBusy) return;
    setEmailLookupBusy(true);
    setEmailLookupNotFound(false);
    try {
      const found = await findUserByExactEmailForAdmin(firebase.db, userSearch);
      setEmailLookupResult(found);
      if (!found) {
        setEmailLookupNotFound(true);
      }
    } catch (err: unknown) {
      showToast((err as { message?: string })?.message ?? 'Email lookup failed');
    } finally {
      setEmailLookupBusy(false);
    }
  };

  const handleSaveUserTeams = async () => {
    if (!firebase || !profile || !editingTeamsUser || savingUserTeams) return;
    setSavingUserTeams(true);
    try {
      await updateUserTeams(firebase.db, profile, editingTeamsUser, selectedUserTeamIds);
      if (emailLookupResult && emailLookupResult.uid === editingTeamsUser.uid) {
        setEmailLookupResult({ ...editingTeamsUser, teamIds: [...selectedUserTeamIds] });
      }
      setEditingTeamsUser(null);
      if (editingTeamsUser.uid === profile.uid) {
        await refreshMyTeamAnimals(true);
      }
      showToast(`${editingTeamsUser.displayName} — ${strings.adminTeamsTitle}`);
    } catch (err: unknown) {
      showToast((err as { message?: string })?.message ?? 'Failed to update user teams');
    } finally {
      setSavingUserTeams(false);
    }
  };

  const handleToggleArchived = async () => {
    const next = !showArchived;
    setShowArchived(next);
    if (!next || !firebase) return;
    setArchivedLoading(true);
    try {
      const list = await listArchivedAnimalsForAdmin(firebase.db);
      setArchivedAnimals(list);
    } catch (err: unknown) {
      showToast((err as { message?: string })?.message ?? 'Failed to load archived cards');
    } finally {
      setArchivedLoading(false);
    }
  };

  const handleRestoreArchivedAnimal = async (animal: AnimalRecord) => {
    if (!firebase || !profile || restoringAnimalId) return;
    setRestoringAnimalId(animal.id);
    try {
      await restoreAnimal(firebase.db, profile, animal.id, animal.name, {
        onFailure: (error) => showToast(`${strings.offlineWriteFailed}: ${error.message}`)
      });
      setArchivedAnimals((prev) => prev.filter((item) => item.id !== animal.id));
      clearAreaSearch();
      await refreshMyTeamAnimals(true);
      showToast(strings.cardRestoredToast);
    } catch (err: unknown) {
      showToast((err as { message?: string })?.message ?? 'Restore failed');
    } finally {
      setRestoringAnimalId(null);
    }
  };

  return (
    <div className="h-full overflow-y-auto bg-bg px-4 pb-24 pt-4">
      <div className="mx-auto max-w-xl space-y-4">
        <div className="flex items-center justify-between">
          <h1 className="font-display text-xl font-extrabold text-fg">
            {strings.adminAnalyticsTitle}
          </h1>
          <button
            type="button"
            onClick={() => void handleExportCsv()}
            data-testid="admin_export_csv_button"
            className="inline-flex min-h-[44px] items-center gap-1.5 rounded-xl bg-primary px-3.5 text-xs font-semibold text-on-primary"
          >
            <Download className="h-4 w-4" />
            <span>{strings.exportCsv}</span>
          </button>
        </div>

        {/* KPI Cards */}
        <div className="grid grid-cols-3 gap-2.5">
          <div className="rounded-2xl border border-border bg-surface p-3.5">
            <p className="text-[11px] font-medium text-muted-fg">{strings.totalAnimals}</p>
            <p className="mt-1 font-display text-2xl font-extrabold text-primary">
              {metrics.total}
            </p>
          </div>
          <div className="rounded-2xl border border-border bg-surface p-3.5">
            <p className="text-[11px] font-medium text-muted-fg">{strings.urgentCount}</p>
            <p className="mt-1 font-display text-2xl font-extrabold text-secondary">
              {metrics.urgent}
            </p>
          </div>
          <div className="rounded-2xl border border-border bg-surface p-3.5">
            <p className="text-[11px] font-medium text-muted-fg">{strings.vaccinatedRate}</p>
            <p className="mt-1 font-display text-2xl font-extrabold text-accent">
              {metrics.vaccPct}%
            </p>
          </div>
        </div>

        {/* Status Breakdown */}
        <section className="rounded-2xl border border-border bg-surface p-4">
          <h2 className="font-display text-sm font-bold text-fg">{strings.statusBreakdown}</h2>
          <div className="mt-3 space-y-2.5">
            {STATUSES.map((st) => {
              const count = metrics.byStatus[st];
              const pct = metrics.total > 0 ? Math.round((count / metrics.total) * 100) : 0;
              return (
                <div key={st}>
                  <div className="flex justify-between text-xs">
                    <span className="font-medium text-fg">{strings.statusLabels[st]}</span>
                    <span className="font-semibold text-muted-fg">
                      {count} ({pct}%)
                    </span>
                  </div>
                  <div className="mt-1 h-2 overflow-hidden rounded-full bg-surface-variant">
                    <div
                      className="h-full rounded-full transition-all"
                      style={{ width: `${pct}%`, backgroundColor: STATUS_COLORS[st] }}
                    />
                  </div>
                </div>
              );
            })}
          </div>
        </section>

        {/* Teams Management (v1: create, rename, soft deactivate/reactivate, 50-team Spark limit) */}
        <section
          data-testid="admin_teams_section"
          className="space-y-3 rounded-2xl border border-border bg-surface p-4"
        >
          <div className="flex items-center justify-between gap-2">
            <h2 className="flex items-center gap-1.5 font-display text-sm font-bold text-fg">
              <Users className="h-4 w-4 text-primary" aria-hidden="true" />
              <span>
                {strings.adminTeamsTitle} ({teamsList.length}/{MAX_TEAMS_LIMIT})
              </span>
            </h2>
          </div>

          {isTeamLimitReached && (
            <div
              role="alert"
              data-testid="admin_teams_limit_warning"
              className="flex items-start gap-2 rounded-xl border border-amber-500/40 bg-amber-500/15 px-3 py-2.5 text-xs font-semibold text-amber-900 dark:text-amber-100"
            >
              <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{strings.admin_teams_limit_warning}</span>
            </div>
          )}

          <form onSubmit={(e) => void handleCreateTeam(e)} className="space-y-2">
            <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
              <input
                type="text"
                value={newTeamId}
                disabled={teamBusy || isTeamLimitReached}
                onChange={(e) => {
                  setTeamFormError(null);
                  setNewTeamId(e.target.value);
                }}
                placeholder={strings.adminTeamIdLabel}
                data-testid="admin_new_team_id_input"
                aria-label={strings.adminTeamIdLabel}
                className="min-h-[44px] w-full rounded-xl border border-border bg-bg px-3 text-sm text-fg disabled:opacity-60"
              />
              <input
                type="text"
                maxLength={80}
                value={newTeamName}
                disabled={teamBusy || isTeamLimitReached}
                onChange={(e) => {
                  setTeamFormError(null);
                  setNewTeamName(e.target.value);
                }}
                placeholder={strings.adminTeamNameLabel}
                data-testid="admin_new_team_name_input"
                aria-label={strings.adminTeamNameLabel}
                className="min-h-[44px] w-full rounded-xl border border-border bg-bg px-3 text-sm text-fg disabled:opacity-60"
              />
            </div>
            {teamFormError && (
              <p
                role="alert"
                data-testid="admin_team_form_error"
                className="text-xs font-medium text-red-600 dark:text-red-300"
              >
                {teamFormError}
              </p>
            )}
            <button
              type="submit"
              disabled={teamBusy || isTeamLimitReached}
              data-testid="admin_create_team_btn"
              className="inline-flex min-h-[44px] items-center gap-1.5 rounded-xl bg-primary px-4 text-xs font-bold text-on-primary shadow-sm transition hover:opacity-95 disabled:cursor-not-allowed disabled:opacity-50"
            >
              <Plus className="h-4 w-4" aria-hidden="true" />
              <span>{strings.adminCreateTeamAction}</span>
            </button>
          </form>

          {teamsList.length === 0 ? (
            <p className="text-xs text-muted-fg">{strings.adminNoTeamsYet}</p>
          ) : (
            <div className="space-y-2">
              {teamsList.map((team) => {
                const isRenaming = renamingTeamId === team.id;
                return (
                  <div
                    key={team.id}
                    data-testid={`admin_team_row_${team.id}`}
                    className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-border bg-bg p-3"
                  >
                    <div className="min-w-0 flex-1">
                      {isRenaming ? (
                        <div className="flex items-center gap-2">
                          <input
                            type="text"
                            maxLength={80}
                            value={renamingTeamName}
                            data-testid={`admin_rename_team_input_${team.id}`}
                            onChange={(e) => setRenamingTeamName(e.target.value)}
                            className="min-h-[40px] flex-1 rounded-lg border border-border bg-surface px-2.5 text-sm text-fg"
                          />
                          <button
                            type="button"
                            disabled={teamBusy}
                            data-testid={`admin_rename_team_save_${team.id}`}
                            onClick={() => void handleSaveRenameTeam(team.id, team.isActive)}
                            className="min-h-[40px] rounded-lg bg-primary px-3 text-xs font-bold text-on-primary"
                          >
                            {strings.save}
                          </button>
                          <button
                            type="button"
                            onClick={() => setRenamingTeamId(null)}
                            className="min-h-[40px] rounded-lg border border-border bg-surface px-2.5 text-xs font-semibold text-muted-fg"
                          >
                            {strings.cancel}
                          </button>
                        </div>
                      ) : (
                        <>
                          <div className="flex flex-wrap items-center gap-1.5">
                            <span
                              data-testid={`admin_team_name_${team.id}`}
                              className="truncate text-sm font-bold text-fg"
                            >
                              {team.name}
                            </span>
                            {!team.isActive && (
                              <span
                                data-testid={`admin_team_inactive_badge_${team.id}`}
                                className="rounded-full bg-surface-variant px-2 py-0.5 text-[10px] font-bold text-muted-fg"
                              >
                                {strings.admin_team_inactive_badge}
                              </span>
                            )}
                          </div>
                          <p className="font-mono text-[11px] text-muted-fg">{team.id}</p>
                        </>
                      )}
                    </div>

                    {!isRenaming && (
                      <div className="flex items-center gap-1.5">
                        <button
                          type="button"
                          disabled={teamBusy}
                          data-testid={`admin_rename_team_${team.id}`}
                          onClick={() => {
                            setRenamingTeamId(team.id);
                            setRenamingTeamName(team.name);
                          }}
                          className="inline-flex min-h-[40px] items-center gap-1 rounded-xl border border-border bg-surface px-2.5 text-xs font-semibold text-fg hover:bg-surface-variant"
                        >
                          <Edit3 className="h-3.5 w-3.5" aria-hidden="true" />
                          <span>{strings.adminRenameAction}</span>
                        </button>
                        <button
                          type="button"
                          disabled={teamBusy}
                          data-testid={`admin_toggle_team_${team.id}`}
                          onClick={() => void handleToggleTeamActive(team.id, team.name, team.isActive)}
                          className={`min-h-[40px] rounded-xl px-3 text-xs font-bold transition ${
                            team.isActive
                              ? 'border border-amber-500/40 bg-amber-500/10 text-amber-800 hover:bg-amber-500/20 dark:text-amber-200'
                              : 'bg-emerald-600 text-white hover:bg-emerald-700'
                          }`}
                        >
                          {team.isActive
                            ? strings.admin_team_deactivate_action
                            : strings.admin_team_reactivate_action}
                        </button>
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          )}
        </section>

        {/* User Directory & Moderation */}
        <section
          data-testid="admin_user_directory_section"
          className="space-y-3 rounded-2xl border border-border bg-surface p-4"
        >
          <h2 className="flex items-center gap-1.5 font-display text-sm font-bold text-fg">
            <Users className="h-4 w-4 text-primary" />
            <span>{strings.userDirectoryTitle}</span>
          </h2>

          {/* Search input + exact email lookup */}
          <div className="flex gap-2">
            <div className="relative flex-1">
              <Search
                className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-fg"
                aria-hidden="true"
              />
              <input
                type="search"
                value={userSearch}
                onChange={(e) => {
                  setUserSearch(e.target.value);
                  setEmailLookupNotFound(false);
                }}
                placeholder={strings.searchUsersPlaceholder}
                data-testid="admin_user_search_input"
                className="min-h-[44px] w-full rounded-xl border border-border bg-bg pl-9 pr-9 text-sm text-fg focus:border-primary focus:outline-none"
              />
              {userSearch && (
                <button
                  type="button"
                  aria-label={strings.clearFilters}
                  onClick={() => {
                    setUserSearch('');
                    setEmailLookupNotFound(false);
                  }}
                  className="absolute right-1 top-1/2 flex h-9 w-9 -translate-y-1/2 items-center justify-center rounded-full text-muted-fg hover:bg-surface-variant"
                >
                  <X className="h-4 w-4" />
                </button>
              )}
            </div>
            <button
              type="button"
              disabled={emailLookupBusy || !userSearch.trim()}
              data-testid="admin_email_lookup_btn"
              onClick={() => void handleExactEmailLookup()}
              className="min-h-[44px] shrink-0 rounded-xl border border-border bg-bg px-3 text-xs font-semibold text-primary hover:bg-surface-variant disabled:opacity-50"
            >
              {strings.adminFindUserAction}
            </button>
          </div>
          {emailLookupNotFound && (
            <p className="text-xs text-muted-fg">{strings.adminUserNotFoundByEmail}</p>
          )}

          {/* Filter pills */}
          <div className="no-scrollbar flex items-center gap-1.5 overflow-x-auto pb-0.5">
            {(
              [
                { id: 'all', label: `${strings.filterAllUsers} (${userCounts.all})` },
                { id: 'pending', label: `${strings.filterPendingUsers} (${userCounts.pending})` },
                { id: 'approved', label: `${strings.filterApprovedUsers} (${userCounts.approved})` },
                { id: 'blocked', label: `${strings.filterBlockedUsers} (${userCounts.blocked})` }
              ] as const
            ).map((tab) => {
              const active = userFilter === tab.id;
              return (
                <button
                  key={tab.id}
                  type="button"
                  data-testid={`admin_user_filter_${tab.id}`}
                  onClick={() => setUserFilter(tab.id)}
                  className={`min-h-[36px] shrink-0 rounded-full px-3 text-xs font-semibold transition ${
                    active
                      ? 'bg-primary text-on-primary shadow-sm'
                      : 'bg-surface-variant text-muted-fg hover:text-fg'
                  }`}
                >
                  {tab.label}
                </button>
              );
            })}
          </div>

          {filteredUsers.length === 0 ? (
            <p className="text-xs text-muted-fg">{strings.noUsersMatchFilter}</p>
          ) : (
            <div className="space-y-2.5">
              {filteredUsers.map((member) => {
                const isSelf = member.uid === profile?.uid;
                const isProtected = isProtectedAdminProfile(member);
                const busy = updatingUid === member.uid;
                const canChangeRole = !busy && !isSelf && !isProtected && member.status === 'approved';
                const canBlock =
                  !busy &&
                  !isSelf &&
                  !isProtected &&
                  member.role === 'volunteer' &&
                  member.status !== 'blocked';

                return (
                  <div
                    key={member.uid}
                    data-testid={`admin_user_card_${member.uid}`}
                    className="space-y-2.5 rounded-xl border border-border bg-bg p-3"
                  >
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0 flex-1">
                        <div className="flex flex-wrap items-center gap-1.5">
                          <p className="truncate text-sm font-bold text-fg">
                            {member.displayName || member.email}
                          </p>
                          {isSelf && (
                            <span className="rounded-full bg-primary-container px-2 py-0.5 text-[10px] font-bold text-primary">
                              {strings.currentYouBadge}
                            </span>
                          )}
                        </div>
                        <p className="truncate text-xs text-muted-fg">{member.email}</p>
                      </div>
                      <AccountStatusPill status={member.status} strings={strings} />
                    </div>

                    {isProtected && (
                      <div className="flex items-center gap-1 text-[11px] font-semibold text-primary">
                        <Shield className="h-3.5 w-3.5" aria-hidden="true" />
                        <span>{strings.protectedAdminBadge}</span>
                      </div>
                    )}

                    {member.blockReason && (
                      <p className="text-xs text-red-600 dark:text-red-300">
                        {strings.blockedReasonLabel}: {member.blockReason}
                      </p>
                    )}

                    {member.statusUpdatedAt && (
                      <p className="text-[11px] text-muted-fg">
                        {strings.statusUpdatedByPrefix}:{' '}
                        {formatTimestamp(member.statusUpdatedAt, language)}
                      </p>
                    )}

                    <div
                      data-testid={`admin_user_teams_${member.uid}`}
                      className="flex flex-wrap items-center gap-1.5"
                    >
                      {member.teamIds && member.teamIds.length > 0 ? (
                        member.teamIds.map((tid) => {
                          const info = teamsMap.get(tid);
                          return (
                            <span
                              key={tid}
                              className="inline-flex items-center gap-1 rounded-full bg-primary-container/70 px-2 py-0.5 text-[11px] font-semibold text-primary"
                            >
                              <span>{info?.name ?? tid}</span>
                              {info && !info.isActive && (
                                <span className="text-[10px] text-muted-fg">
                                  ({strings.admin_team_inactive_badge})
                                </span>
                              )}
                            </span>
                          );
                        })
                      ) : (
                        <span className="rounded-full bg-surface-variant px-2 py-0.5 text-[11px] font-medium text-muted-fg">
                          {strings.team_none}
                        </span>
                      )}
                    </div>

                    <div className="flex flex-wrap items-center gap-2 pt-0.5">
                      <select
                        disabled={!canChangeRole}
                        value={member.role}
                        data-testid={`user_role_dropdown_${member.uid}`}
                        onChange={async (e) => {
                          if (!firebase || !profile) return;
                          if (isSelf) {
                            showToast(strings.adminSelfDemoteBlocked);
                            return;
                          }
                          const nextRole = e.target.value as UserRole;
                          setUpdatingUid(member.uid);
                          try {
                            await updateUserRole(firebase.db, profile, member, nextRole);
                            showToast(`${member.displayName} → ${strings.roleLabels[nextRole]}`);
                          } catch (err: unknown) {
                            showToast((err as { message?: string })?.message ?? 'Role update failed');
                          } finally {
                            setUpdatingUid(null);
                          }
                        }}
                        className="min-h-[40px] rounded-xl border border-border bg-surface px-2.5 text-xs font-semibold text-fg disabled:opacity-60"
                      >
                        {ROLES.map((r) => (
                          <option key={r} value={r}>
                            {strings.roleLabels[r]}
                          </option>
                        ))}
                      </select>

                      <button
                        type="button"
                        disabled={busy}
                        data-testid={`admin_edit_teams_${member.uid}`}
                        onClick={() => {
                          setEditingTeamsUser(member);
                          setSelectedUserTeamIds(member.teamIds ?? []);
                        }}
                        className="inline-flex min-h-[40px] items-center gap-1.5 rounded-xl border border-primary/40 bg-primary/10 px-3 text-xs font-bold text-primary hover:bg-primary/15 disabled:opacity-60"
                      >
                        <Users className="h-3.5 w-3.5" aria-hidden="true" />
                        <span>{strings.adminEditTeamsAction}</span>
                      </button>

                      {member.role === 'admin' && (
                        <span
                          data-testid={`admin_also_volunteer_badge_${member.uid}`}
                          className="inline-flex min-h-[32px] items-center rounded-full bg-primary-container/70 px-2.5 text-[11px] font-semibold text-primary"
                        >
                          + {strings.roleLabels.volunteer}
                        </span>
                      )}

                      {member.status === 'pending' && !isSelf && !isProtected && (
                        <button
                          type="button"
                          disabled={busy}
                          data-testid={`admin_approve_user_${member.uid}`}
                          onClick={async () => {
                            setUpdatingUid(member.uid);
                            try {
                              await approveUser(member);
                            } catch (err: unknown) {
                              showToast((err as { message?: string })?.message ?? 'Approve failed');
                            } finally {
                              setUpdatingUid(null);
                            }
                          }}
                          className="inline-flex min-h-[40px] items-center gap-1.5 rounded-xl bg-emerald-600 px-3 text-xs font-bold text-white shadow-sm hover:bg-emerald-700 disabled:opacity-60"
                        >
                          <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
                          <span>{strings.approveAction}</span>
                        </button>
                      )}

                      {canBlock && (
                        <button
                          type="button"
                          disabled={busy}
                          data-testid={`admin_block_user_${member.uid}`}
                          onClick={() => {
                            setBlockingUser(member);
                            setBlockReason('');
                          }}
                          className="inline-flex min-h-[40px] items-center gap-1.5 rounded-xl border border-red-500/40 bg-red-500/10 px-3 text-xs font-bold text-red-700 hover:bg-red-500/20 disabled:opacity-60 dark:text-red-300"
                        >
                          <Ban className="h-3.5 w-3.5" aria-hidden="true" />
                          <span>{strings.blockAction}</span>
                        </button>
                      )}

                      {member.status === 'blocked' && !isSelf && !isProtected && (
                        <button
                          type="button"
                          disabled={busy}
                          data-testid={`admin_unblock_user_${member.uid}`}
                          onClick={async () => {
                            setUpdatingUid(member.uid);
                            try {
                              await unblockUser(member);
                            } catch (err: unknown) {
                              showToast((err as { message?: string })?.message ?? 'Unblock failed');
                            } finally {
                              setUpdatingUid(null);
                            }
                          }}
                          className="inline-flex min-h-[40px] items-center gap-1.5 rounded-xl bg-primary px-3 text-xs font-bold text-on-primary shadow-sm hover:opacity-95 disabled:opacity-60"
                        >
                          <LockOpen className="h-3.5 w-3.5" aria-hidden="true" />
                          <span>{strings.unblockAction}</span>
                        </button>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </section>

        {/* Archived Animals Viewer & Restore */}
        <section
          data-testid="admin_archived_section"
          className="space-y-3 rounded-2xl border border-border bg-surface p-4"
        >
          <div className="flex items-center justify-between gap-2">
            <h2 className="flex items-center gap-1.5 font-display text-sm font-bold text-fg">
              <Archive className="h-4 w-4 text-primary" aria-hidden="true" />
              <span>{strings.admin_archived_filter}</span>
            </h2>
            <button
              type="button"
              data-testid="admin_archived_filter_toggle"
              aria-pressed={showArchived}
              onClick={() => void handleToggleArchived()}
              className={`min-h-[40px] rounded-xl px-3.5 text-xs font-bold transition ${
                showArchived
                  ? 'bg-primary text-on-primary shadow-sm'
                  : 'border border-border bg-bg text-fg hover:bg-surface-variant'
              }`}
            >
              {strings.admin_archived_filter}
            </button>
          </div>

          {showArchived && (
            <div data-testid="admin_archived_list" className="space-y-2">
              {archivedLoading ? (
                <div className="h-16 animate-pulse rounded-xl bg-surface-variant" />
              ) : archivedAnimals.length === 0 ? (
                <p data-testid="admin_archived_empty" className="text-xs text-muted-fg">
                  {strings.adminArchivedEmpty}
                </p>
              ) : (
                archivedAnimals.map((item) => (
                  <div
                    key={item.id}
                    data-testid={`admin_archived_card_${item.id}`}
                    className="flex items-center justify-between gap-3 rounded-xl border border-border bg-bg p-3"
                  >
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-sm font-bold text-fg">{item.name}</p>
                      <p className="truncate text-xs text-muted-fg">
                        {strings.statusLabels[item.status]}
                        {item.teamId
                          ? ` • ${teamsMap.get(item.teamId)?.name ?? item.teamId}`
                          : ''}
                      </p>
                    </div>
                    <button
                      type="button"
                      disabled={restoringAnimalId === item.id}
                      data-testid={`admin_restore_animal_${item.id}`}
                      onClick={() => void handleRestoreArchivedAnimal(item)}
                      className="inline-flex min-h-[40px] shrink-0 items-center gap-1.5 rounded-xl bg-primary px-3.5 text-xs font-bold text-on-primary shadow-sm hover:opacity-95 disabled:opacity-60"
                    >
                      <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>{strings.admin_restore_action}</span>
                    </button>
                  </div>
                ))
              )}
            </div>
          )}
        </section>

        {/* Activity Audit Log */}
        <section className="rounded-2xl border border-border bg-surface p-4">
          <h2 className="font-display text-sm font-bold text-fg">{strings.activityLogTitle}</h2>
          <div className="mt-3 space-y-2">
            {activityLogs.slice(0, 30).map((log) => (
              <div key={log.id} className="rounded-xl bg-bg p-2.5 text-xs">
                <div className="flex items-center justify-between gap-2">
                  <span className="font-semibold text-primary">{log.action}</span>
                  <span className="text-[11px] text-muted-fg">
                    {formatTimestamp(log.createdAt, language)}
                  </span>
                </div>
                <p className="mt-0.5 font-medium text-fg">
                  {log.targetName} — {log.actorName}
                </p>
                {log.details && <p className="mt-0.5 text-muted-fg">{log.details}</p>}
              </div>
            ))}
          </div>
        </section>
      </div>

      {/* Block User Reason Modal */}
      {blockingUser && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-[1100] flex items-center justify-center bg-black/60 p-4 backdrop-blur-sm"
        >
          <div className="w-full max-w-md space-y-3 rounded-2xl border border-border bg-surface p-5 shadow-2xl">
            <h3 className="font-display text-lg font-extrabold text-fg">
              {strings.blockUserDialogTitle}
            </h3>
            <p className="text-xs font-semibold text-fg">
              {blockingUser.displayName} ({blockingUser.email})
            </p>
            <p className="text-xs leading-relaxed text-muted-fg">
              {strings.blockUserDialogBody}
            </p>
            <textarea
              rows={3}
              maxLength={300}
              value={blockReason}
              onChange={(e) => setBlockReason(e.target.value)}
              placeholder={strings.blockReasonPlaceholder}
              data-testid="block_reason_input"
              className="w-full rounded-xl border border-border bg-bg p-3 text-sm text-fg focus:border-primary focus:outline-none"
            />
            <div className="flex items-center justify-end gap-2 pt-1">
              <button
                type="button"
                onClick={() => setBlockingUser(null)}
                className="min-h-[44px] rounded-xl border border-border bg-bg px-4 text-xs font-semibold text-fg"
              >
                {strings.cancel}
              </button>
              <button
                type="button"
                data-testid="confirm_block_user_btn"
                onClick={() => void handleConfirmBlock()}
                className="min-h-[44px] rounded-xl bg-red-600 px-4 text-xs font-bold text-white shadow-sm hover:bg-red-700"
              >
                {strings.blockAction}
              </button>
            </div>
          </div>
        </div>
      )}
      {/* Edit User Teams Modal */}
      {editingTeamsUser && (
        <div
          role="dialog"
          aria-modal="true"
          data-testid="admin_edit_teams_modal"
          className="fixed inset-0 z-[1100] flex items-center justify-center bg-black/60 p-4 backdrop-blur-sm"
        >
          <div className="w-full max-w-md space-y-3 rounded-2xl border border-border bg-surface p-5 shadow-2xl">
            <h3 className="font-display text-lg font-extrabold text-fg">
              {strings.adminEditTeamsAction}
            </h3>
            <p className="text-xs font-semibold text-fg">
              {editingTeamsUser.displayName} ({editingTeamsUser.email})
            </p>

            <div className="max-h-60 space-y-1.5 overflow-y-auto rounded-xl border border-border bg-bg p-2.5">
              {(() => {
                const assignedDeactivated = (editingTeamsUser.teamIds ?? [])
                  .filter((id) => !activeTeams.some((t) => t.id === id))
                  .map((id) => ({
                    id,
                    name: teamsMap.get(id)?.name ?? id,
                    isActive: false
                  }));
                const options = [...activeTeams, ...assignedDeactivated];
                if (options.length === 0) {
                  return <p className="p-2 text-xs text-muted-fg">{strings.adminNoTeamsYet}</p>;
                }
                return options.map((team) => {
                  const checked = selectedUserTeamIds.includes(team.id);
                  return (
                    <label
                      key={team.id}
                      className="flex min-h-[44px] cursor-pointer items-center justify-between gap-2 rounded-lg px-2.5 hover:bg-surface-variant"
                    >
                      <span className="flex items-center gap-2 text-xs font-semibold text-fg">
                        <span>{team.name}</span>
                        {!team.isActive && (
                          <span className="rounded-full bg-surface-variant px-2 py-0.5 text-[10px] text-muted-fg">
                            {strings.admin_team_inactive_badge}
                          </span>
                        )}
                      </span>
                      <input
                        type="checkbox"
                        checked={checked}
                        data-testid={`admin_user_team_checkbox_${team.id}`}
                        onChange={(e) => {
                          if (e.target.checked) {
                            setSelectedUserTeamIds((prev) =>
                              prev.includes(team.id) ? prev : [...prev, team.id]
                            );
                          } else {
                            setSelectedUserTeamIds((prev) => prev.filter((id) => id !== team.id));
                          }
                        }}
                        className="h-5 w-5 accent-primary"
                      />
                    </label>
                  );
                });
              })()}
            </div>

            {/* Always-visible helper text under team checkboxes */}
            <p
              data-testid="admin_teams_helper_text"
              className="text-xs leading-relaxed text-muted-fg"
            >
              {strings.admin_teams_helper}
            </p>

            <div className="flex items-center justify-end gap-2 pt-1">
              <button
                type="button"
                onClick={() => setEditingTeamsUser(null)}
                className="min-h-[44px] rounded-xl border border-border bg-bg px-4 text-xs font-semibold text-fg"
              >
                {strings.cancel}
              </button>
              <button
                type="button"
                disabled={savingUserTeams}
                data-testid="admin_save_user_teams_btn"
                onClick={() => void handleSaveUserTeams()}
                className="min-h-[44px] rounded-xl bg-primary px-4 text-xs font-bold text-on-primary shadow-sm disabled:opacity-60"
              >
                {savingUserTeams ? strings.saving : strings.save}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
