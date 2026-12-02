import React, { useMemo, useState } from 'react';
import { Download, Shield, Users } from 'lucide-react';
import { useApp } from '../context/AppContext';
import {
  AnimalStatus,
  STATUS_COLORS,
  UserRole,
  escapeCsvCell,
  formatTimestamp
} from '../types/models';
import { logReportExported, updateUserRole } from '../firebase/repository';

const STATUSES: AnimalStatus[] = ['ON_STREET', 'IN_SHELTER', 'IN_FOSTER', 'PLACED'];
const ROLES: UserRole[] = ['admin', 'volunteer', 'viewer'];

export const AdminDashboardView: React.FC = () => {
  const {
    firebase,
    profile,
    isAdmin,
    animals,
    allUsers,
    activityLogs,
    language,
    strings,
    showToast
  } = useApp();
  const [updatingUid, setUpdatingUid] = useState<string | null>(null);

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
      'Age',
      'Sex',
      'TagNumber',
      'Tags',
      'Urgent',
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
        a.age,
        a.sex,
        a.tagNumber,
        a.tags.join('; '),
        a.urgentAdoption ? 'YES' : 'NO',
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

        {/* Team Roles */}
        <section className="rounded-2xl border border-border bg-surface p-4">
          <h2 className="flex items-center gap-1.5 font-display text-sm font-bold text-fg">
            <Users className="h-4 w-4 text-primary" />
            <span>{strings.teamRolesTitle}</span>
          </h2>
          <div className="mt-3 space-y-2.5">
            {allUsers.map((member) => (
              <div
                key={member.uid}
                className="flex items-center justify-between gap-2 rounded-xl border border-border bg-bg p-3"
              >
                <div className="min-w-0">
                  <p className="truncate text-sm font-semibold text-fg">{member.displayName}</p>
                  <p className="truncate text-xs text-muted-fg">{member.email}</p>
                </div>
                <select
                  disabled={updatingUid === member.uid || member.uid === profile?.uid}
                  value={member.role}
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
                  className="min-h-[40px] rounded-xl border border-border bg-surface px-2.5 text-xs font-semibold text-fg"
                >
                  {ROLES.map((r) => (
                    <option key={r} value={r}>
                      {strings.roleLabels[r]}
                    </option>
                  ))}
                </select>
              </div>
            ))}
          </div>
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
    </div>
  );
};
