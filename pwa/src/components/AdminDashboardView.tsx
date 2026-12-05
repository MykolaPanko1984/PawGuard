import React, { useMemo, useState } from 'react';
import {
  Ban,
  CheckCircle2,
  Download,
  LockOpen,
  Search,
  Shield,
  Users,
  X
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import {
  AnimalStatus,
  STATUS_COLORS,
  UserProfile,
  UserRole,
  UserStatus,
  escapeCsvCell,
  formatTimestamp,
  isProtectedAdminProfile
} from '../types/models';
import { logReportExported, updateUserRole } from '../firebase/repository';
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

  const userCounts = useMemo(() => {
    let pending = 0;
    let approved = 0;
    let blocked = 0;
    for (const u of allUsers) {
      if (u.status === 'pending') pending += 1;
      else if (u.status === 'blocked') blocked += 1;
      else approved += 1;
    }
    return { all: allUsers.length, pending, approved, blocked };
  }, [allUsers]);

  const filteredUsers = useMemo(() => {
    const q = userSearch.trim().toLowerCase();
    const order: Record<UserStatus, number> = { pending: 0, approved: 1, blocked: 2 };
    return allUsers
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
  }, [allUsers, userSearch, userFilter]);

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

        {/* User Directory & Moderation */}
        <section
          data-testid="admin_user_directory_section"
          className="space-y-3 rounded-2xl border border-border bg-surface p-4"
        >
          <h2 className="flex items-center gap-1.5 font-display text-sm font-bold text-fg">
            <Users className="h-4 w-4 text-primary" />
            <span>{strings.userDirectoryTitle}</span>
          </h2>

          {/* Search input */}
          <div className="relative">
            <Search
              className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-fg"
              aria-hidden="true"
            />
            <input
              type="search"
              value={userSearch}
              onChange={(e) => setUserSearch(e.target.value)}
              placeholder={strings.searchUsersPlaceholder}
              data-testid="admin_user_search_input"
              className="min-h-[44px] w-full rounded-xl border border-border bg-bg pl-9 pr-9 text-sm text-fg focus:border-primary focus:outline-none"
            />
            {userSearch && (
              <button
                type="button"
                aria-label={strings.clearFilters}
                onClick={() => setUserSearch('')}
                className="absolute right-1 top-1/2 flex h-9 w-9 -translate-y-1/2 items-center justify-center rounded-full text-muted-fg hover:bg-surface-variant"
              >
                <X className="h-4 w-4" />
              </button>
            )}
          </div>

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

                    <div className="flex flex-wrap items-center gap-2 pt-0.5">
                      <select
                        disabled={!canChangeRole}
                        value={member.role}
                        data-testid={`user_role_dropdown_${member.uid}`}
                        onChange={async (e) => {
                          if (!firebase || !profile) return;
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
    </div>
  );
};
