/**
 * "Today": who is in, who is late, who has not come yet, who is away, and where each check-in and
 * check-out was done from (office, outside with the distance, or no location), with the place in
 * words once the server has looked it up, and the photo taken then. The count cards and the chips under them narrow the
 * table to one group (checked in, late, absent, outside the office…). Re-read every minute so the
 * board fills up as people check in.
 */
import { useMemo, useState, type CSSProperties } from 'react';
import { FilterChips } from '@/components/shared/FilterChips';
import { useGetTodayBoardQuery } from '@/features/attendance/attendanceAPI';
import {
  countToday,
  dayMatches,
  filterLabel,
  fmtClock,
  fmtHours,
  ownRulesText,
  sortTodayRows,
  STATUS_FILTERS,
  statusChips,
  stFg,
  TODAY_FILTERS,
  type StatusFilter,
} from '@/features/attendance/attendanceRules';
import { Panel } from '@/features/attendance/components/MonthSwitcher';
import { StatusPill } from '@/features/attendance/components/StatusPill';
import { PlaceAttribution, PlaceBadge } from '@/features/attendance/components/PlaceBadge';
import { PhotoThumb } from '@/features/attendance/components/PhotoThumb';
import { anyAddress } from '@/features/attendance/location';

const thClass = 'px-3 py-[9px] text-left text-[11px] font-[650] tracking-[0.05em] uppercase text-text-500';

/** The card whose group the table is narrowed to looks like an active filter chip. */
const ACTIVE_CARD: CSSProperties = {
  borderColor: 'var(--color-primary-600)',
  background: 'color-mix(in oklab, var(--color-primary-600) 16%, transparent)',
};

/** What the empty table says when the chosen group has nobody in it, in words that fit each group. */
const NOBODY: Partial<Record<StatusFilter, string>> = {
  CHECKED_IN: 'Nobody has checked in yet.',
  IN: 'Nobody is working right now.',
  PRESENT: 'Nobody has finished for the day yet.',
  LATE: 'Nobody is late today.',
  HALF_DAY: 'Nobody is on a half day today.',
  NO_CHECKOUT: 'Nobody is missing a check-out.',
  NOT_IN_YET: 'Nobody is still to come in.',
  ABSENT: 'Nobody is absent today.',
  ON_LEAVE: 'Nobody is on leave today.',
  LEAVE_UNPAID: 'Nobody is on leave without pay today.',
  HOLIDAY: 'Nobody has a holiday today.',
  WEEKLY_OFF: 'Nobody has a weekly off today.',
  OUTSIDE: 'Nobody has checked in outside the office today.',
  NO_LOCATION: 'Nobody has checked in without a location today.',
  NO_PHOTO: 'Nobody has checked in or out without a photo today.',
  REMOTE: 'Nobody works remotely.',
};

const nobodyText = (filter: StatusFilter): string =>
  NOBODY[filter] ?? `Nobody is ${filterLabel(filter).toLowerCase()} right now.`;

export function TodayTab() {
  const { data = [], isLoading, isError } = useGetTodayBoardQuery(undefined, {
    pollingInterval: 60000,
    refetchOnFocus: true,
  });
  const [filter, setFilter] = useState<StatusFilter>('');
  const rows = useMemo(() => sortTodayRows(data), [data]);
  const shown = useMemo(() => rows.filter((r) => dayMatches(filter, r)), [rows, filter]);
  const chips = useMemo(() => {
    const list = statusChips(data, TODAY_FILTERS);
    // The board re-reads every minute, so the chosen group can empty out under the filter; its
    // chip stays, dot and all, so the filter can still be turned off.
    if (filter && !list.some((chip) => chip.key === filter)) {
      list.push({ key: filter, label: filterLabel(filter), st: STATUS_FILTERS.find((f) => f.key === filter)?.st, count: 0 });
    }
    return list;
  }, [data, filter]);
  const c = countToday(data);

  // Clicking the group that is already chosen shows everyone again.
  const toggle = (key: StatusFilter) => setFilter((current) => (current === key ? '' : key));

  const cards: { label: string; value: number; st: string; filter: StatusFilter }[] = [
    { label: 'In', value: c.in, st: 'confirmed', filter: 'CHECKED_IN' },
    { label: 'Late', value: c.late, st: 'potential', filter: 'LATE' },
    { label: 'Not in yet', value: c.notIn, st: 'draft', filter: 'NOT_IN_YET' },
    { label: 'Absent', value: c.absent, st: 'lost', filter: 'ABSENT' },
    { label: 'On leave', value: c.onLeave, st: 'lead', filter: 'ON_LEAVE' },
    { label: 'Outside office', value: c.outside, st: 'potential', filter: 'OUTSIDE' },
  ];

  if (isError) {
    return <Panel><div className="py-10 text-center text-[13px] text-text-700">Today's board could not be loaded.</div></Panel>;
  }

  const addresses = anyAddress(shown.flatMap((r) => [r.checkInLocation, r.checkOutLocation]));

  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-2.5">
        {cards.map((k) => {
          const active = filter === k.filter;
          // The "without location" line is a button of its own, so it sits beside the card's
          // button rather than inside it (a button may not hold another button).
          const noLocation = k.label === 'Outside office' && c.noLocation > 0;
          return (
            <div
              key={k.label}
              className="flex flex-col bg-background-800 border border-background-600 rounded-[12px] transition-colors hover:border-primary-600/50"
              style={active ? ACTIVE_CARD : undefined}
            >
              <button
                onClick={() => toggle(k.filter)}
                aria-pressed={active}
                title={active ? 'Show everyone' : 'Show only these people'}
                className="flex-1 text-left px-3.5 pt-3 pb-3 rounded-[12px]"
              >
                <div className="flex items-center gap-1.5 text-[11.5px] font-semibold uppercase tracking-[0.05em] text-text-500">
                  <span className="w-[7px] h-[7px] rounded-full" style={{ background: stFg(k.st) }} />
                  {k.label}
                </div>
                <div className="text-[24px] font-[650] text-text-900 tabular-nums mt-0.5">
                  {k.value}
                  {k.label === 'In' && <span className="text-[13px] font-medium text-text-500"> / {c.staff}</span>}
                </div>
              </button>
              {noLocation && (
                <button
                  onClick={() => toggle('NO_LOCATION')}
                  aria-pressed={filter === 'NO_LOCATION'}
                  title={filter === 'NO_LOCATION' ? 'Show everyone' : 'Show only who checked in without a location'}
                  className={`text-left px-3.5 pb-2.5 -mt-2 text-[11.5px] hover:underline ${
                    filter === 'NO_LOCATION' ? 'font-semibold text-primary-600' : 'text-text-500 hover:text-primary-600'
                  }`}
                >
                  + {c.noLocation} without location
                </button>
              )}
            </div>
          );
        })}
      </div>

      {!isLoading && rows.length > 0 && (
        <FilterChips items={chips} value={filter} onChange={(key) => setFilter(key as StatusFilter)} />
      )}

      <Panel>
        {isLoading ? (
          <div className="py-10 text-center text-[13px] text-text-500">Loading…</div>
        ) : rows.length === 0 ? (
          <div className="py-10 text-center text-[13px] text-text-500">No staff yet.</div>
        ) : shown.length === 0 ? (
          <div className="py-10 text-center text-[13px] text-text-500">
            {nobodyText(filter)}{' '}
            <button onClick={() => setFilter('')} className="font-medium text-primary-600 hover:underline">
              Show everyone
            </button>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[620px] border-collapse">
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
                {shown.map((r) => {
                  const rules = ownRulesText(r);
                  return (
                    <tr key={r.userId} className="border-b border-background-600 last:border-0">
                      <td className="px-3 py-2.5">
                        <div className="text-[13px] font-semibold text-text-900">{r.name}</div>
                        {r.staffTypeLabel && <div className="text-[11.5px] text-text-500">{r.staffTypeLabel}</div>}
                        {rules && (
                          <div className="text-[11px] leading-tight text-text-500 max-w-[240px]" title={rules}>
                            {rules}
                          </div>
                        )}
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
                      {/* No nowrap on the cell: the place in words under the badge wraps within its own width. */}
                      <td className="px-3 py-2.5 text-[13px] text-text-900 tabular-nums">
                        <div className="flex items-start gap-2">
                          <PhotoThumb photo={r.checkInPhoto} title={`${r.name} · In ${fmtClock(r.checkInAt)}`} />
                          <div className="min-w-0">
                            <div className="whitespace-nowrap">{fmtClock(r.checkInAt) || '—'}</div>
                            <PlaceBadge location={r.checkInLocation} small address />
                          </div>
                        </div>
                      </td>
                      <td className="px-3 py-2.5 text-[13px] text-text-900 tabular-nums">
                        <div className="flex items-start gap-2">
                          <PhotoThumb photo={r.checkOutPhoto} title={`${r.name} · Out ${fmtClock(r.checkOutAt)}`} />
                          <div className="min-w-0">
                            <div className="whitespace-nowrap">{fmtClock(r.checkOutAt) || '—'}</div>
                            <PlaceBadge location={r.checkOutLocation} small address />
                          </div>
                        </div>
                      </td>
                      <td className="px-3 py-2.5 text-[13px] text-text-700 tabular-nums">
                        {r.checkInAt ? fmtHours(r.hours) : '—'}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
        {addresses && (
          <div className="px-4 py-3 border-t border-background-600">
            <PlaceAttribution />
          </div>
        )}
      </Panel>
    </div>
  );
}
