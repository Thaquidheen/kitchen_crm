/**
 * "Today": who is in, who is late, who has not come yet, who is away. Re-read every minute so the
 * board fills up as people check in.
 */
import { useMemo } from 'react';
import { useGetTodayBoardQuery } from '@/features/attendance/attendanceAPI';
import { countToday, fmtClock, fmtHours, sortTodayRows, stFg } from '@/features/attendance/attendanceRules';
import { Panel } from '@/features/attendance/components/MonthSwitcher';
import { StatusPill } from '@/features/attendance/components/StatusPill';

const thClass = 'px-3 py-[9px] text-left text-[11px] font-[650] tracking-[0.05em] uppercase text-text-500';

export function TodayTab() {
  const { data = [], isLoading, isError } = useGetTodayBoardQuery(undefined, {
    pollingInterval: 60000,
    refetchOnFocus: true,
  });
  const rows = useMemo(() => sortTodayRows(data), [data]);
  const c = countToday(data);

  const cards: { label: string; value: number; st: string }[] = [
    { label: 'In', value: c.in, st: 'confirmed' },
    { label: 'Late', value: c.late, st: 'potential' },
    { label: 'Not in yet', value: c.notIn, st: 'draft' },
    { label: 'Absent', value: c.absent, st: 'lost' },
    { label: 'On leave', value: c.onLeave, st: 'lead' },
  ];

  if (isError) {
    return <Panel><div className="py-10 text-center text-[13px] text-text-700">Today's board could not be loaded.</div></Panel>;
  }

  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 sm:grid-cols-5 gap-2.5">
        {cards.map((k) => (
          <div key={k.label} className="bg-background-800 border border-background-600 rounded-[12px] px-3.5 py-3">
            <div className="flex items-center gap-1.5 text-[11.5px] font-semibold uppercase tracking-[0.05em] text-text-500">
              <span className="w-[7px] h-[7px] rounded-full" style={{ background: stFg(k.st) }} />
              {k.label}
            </div>
            <div className="text-[24px] font-[650] text-text-900 tabular-nums mt-0.5">
              {k.value}
              {k.label === 'In' && <span className="text-[13px] font-medium text-text-500"> / {c.staff}</span>}
            </div>
          </div>
        ))}
      </div>

      <Panel>
        {isLoading ? (
          <div className="py-10 text-center text-[13px] text-text-500">Loading…</div>
        ) : rows.length === 0 ? (
          <div className="py-10 text-center text-[13px] text-text-500">No staff yet.</div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[560px] border-collapse">
              <thead>
                <tr className="border-b border-background-600">
                  <th className={thClass}>Name</th>
                  <th className={thClass}>Status</th>
                  <th className={thClass}>In</th>
                  <th className={thClass}>Out</th>
                  <th className={thClass}>Hours</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((r) => (
                  <tr key={r.userId} className="border-b border-background-600 last:border-0">
                    <td className="px-3 py-2.5">
                      <div className="text-[13px] font-semibold text-text-900">{r.name}</div>
                      {r.staffTypeLabel && <div className="text-[11.5px] text-text-500">{r.staffTypeLabel}</div>}
                    </td>
                    <td className="px-3 py-2.5">
                      <div className="flex items-center gap-1.5">
                        <StatusPill status={r.status} small />
                        {/* Late and still working reads IN; say it was a late start. */}
                        {r.late && r.status !== 'LATE' && (
                          <span className="text-[11px] font-semibold" style={{ color: stFg('potential') }}>
                            late
                          </span>
                        )}
                      </div>
                    </td>
                    <td className="px-3 py-2.5 text-[13px] text-text-900 tabular-nums">{fmtClock(r.checkInAt) || '—'}</td>
                    <td className="px-3 py-2.5 text-[13px] text-text-900 tabular-nums">{fmtClock(r.checkOutAt) || '—'}</td>
                    <td className="px-3 py-2.5 text-[13px] text-text-700 tabular-nums">
                      {r.checkInAt ? fmtHours(r.hours) : '—'}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Panel>
    </div>
  );
}
