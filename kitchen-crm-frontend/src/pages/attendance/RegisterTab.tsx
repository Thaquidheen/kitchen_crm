/**
 * "Register": every staff member against every day of the month, with short codes and colours,
 * the month's totals, and the Excel export for salary. Chips above the grid narrow it to the days
 * of one kind (absent, leave without pay, outside the office, corrected…): only the people with
 * such a day stay listed and their other days fade, so the eye finds them. Approved leave reads
 * as paid (LV) while the month's paid leave days last and as loss of pay (LOP) after; the totals
 * carry the paid leave left and the loss of pay days the salary goes by. A day checked in outside
 * the office or without a location carries a mark, and the day shows where, with the place in
 * words once the server has looked it up, and the photos taken. A cell opens the day; with attendance.correct its times
 * can be set or cleared there, with a reason the register keeps.
 *
 * On a phone the grid scrolls sideways while the names stay put.
 */
import { useMemo, useState } from 'react';
import toast from 'react-hot-toast';
import { Download, Pencil, Search } from 'lucide-react';
import { FilterChips } from '@/components/shared/FilterChips';
import { Modal, ModalBody, ModalFooter } from '@/components/ui/Modal';
import { Button } from '@/components/ui/Button';
import { useAppSelector } from '@/app/hooks';
import {
  errorText,
  useCorrectRecordMutation,
  useDownloadRegisterMutation,
  useGetRegisterQuery,
  useServerToday,
} from '@/features/attendance/attendanceAPI';
import {
  correctionProblem,
  dayMatches,
  dayOfMonth,
  filterLabel,
  fmtClock,
  fmtDate,
  fmtHours,
  fmtSpan,
  fmtTotal,
  leaveDayText,
  MAX_REASON,
  monthDays,
  monthLabel,
  monthOf,
  ON_LEAVE,
  ownRulesText,
  REGISTER_FILTERS,
  STATUS_FILTERS,
  statusChips,
  statusMeta,
  stColours,
  stFg,
  toHHmm,
  TOTAL_COLUMNS,
  weekdayShort,
} from '@/features/attendance/attendanceRules';
import type { StatusFilter } from '@/features/attendance/attendanceRules';
import type { AttendanceDay, RegisterStaff } from '@/features/attendance/types';
import { FIELD, MonthSwitcher, Panel } from '@/features/attendance/components/MonthSwitcher';
import { StatusLegend, StatusPill } from '@/features/attendance/components/StatusPill';
import { PlaceAttribution, PlaceBadge } from '@/features/attendance/components/PlaceBadge';
import { PhotoThumb } from '@/features/attendance/components/PhotoThumb';
import { TimeInput12 } from '@/features/attendance/components/TimeInput12';
import { anyAddress, fmtDistance, issueText, placeFlag } from '@/features/attendance/location';

interface Picked {
  staff: RegisterStaff;
  day: AttendanceDay;
}

export function RegisterTab({ canCorrect }: { canCorrect: boolean }) {
  // The month to open on is the server's, not the browser's: wait for its today.
  const serverToday = useServerToday();
  if (!serverToday) {
    return (
      <Panel>
        <div className="py-10 text-center text-[13px] text-text-500">Loading…</div>
      </Panel>
    );
  }
  return <Register serverToday={serverToday} canCorrect={canCorrect} />;
}

function Register({ serverToday, canCorrect }: { serverToday: string; canCorrect: boolean }) {
  const [month, setMonth] = useState(monthOf(serverToday));
  const [search, setSearch] = useState('');
  const [filter, setFilter] = useState<StatusFilter>('');
  const [picked, setPicked] = useState<Picked | null>(null);
  const { data, isLoading, isFetching, isError } = useGetRegisterQuery(month);
  const [download, { isLoading: downloading }] = useDownloadRegisterMutation();
  // The register's own today is the freshest (re-read with it); the settings' until it has come.
  const today = data?.today ?? serverToday;
  const currentMonth = monthOf(today);
  // Nobody corrects their own times (the server refuses it), so the dialog does not offer it.
  const myId = useAppSelector((state) => state.auth.user?.id);

  const days = data?.days?.length ? data.days : monthDays(month);
  const staff = useMemo(() => {
    const q = search.trim().toLowerCase();
    const list = data?.staff ?? [];
    return q ? list.filter((s) => s.name.toLowerCase().includes(q)) : list;
  }, [data, search]);
  // The chips count days, not people: "Absent 14" is fourteen absent days among the people listed.
  const allDays = useMemo(() => staff.flatMap((s) => s.days), [staff]);
  const chips = useMemo(() => {
    const list = statusChips(allDays, REGISTER_FILTERS);
    // A filter left on from another month or search that keeps nothing stays, so it can be turned off.
    if (filter && !list.some((c) => c.key === filter)) {
      list.push({ key: filter, label: filterLabel(filter), st: STATUS_FILTERS.find((f) => f.key === filter)?.st, count: 0 });
    }
    return list;
  }, [allDays, filter]);
  // With a filter on, only the people who have such a day are listed; their other days fade in the grid.
  const shown = useMemo(
    () => (filter ? staff.filter((s) => s.days.some((d) => dayMatches(filter, d))) : staff),
    [staff, filter],
  );
  const matching = chips.find((c) => c.key === filter)?.count ?? 0;

  const exportExcel = async () => {
    try {
      await download(month).unwrap();
    } catch (e) {
      toast.error(errorText(e, 'Could not export the register'));
    }
  };

  const stickyCell = 'sticky left-0 z-10 bg-background-800';

  return (
    <div className="space-y-4">
      <Panel
        title={<MonthSwitcher month={month} current={currentMonth} onChange={setMonth} />}
        right={
          <div className="flex items-center gap-2 flex-wrap">
            <div className="relative">
              <Search size={14} className="absolute left-2.5 top-1/2 -translate-y-1/2 text-text-500 pointer-events-none" />
              <input
                className={`${FIELD} pl-8 w-[180px]`}
                placeholder="Find a name"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
              />
            </div>
            <Button
              variant="secondary"
              size="sm"
              onClick={exportExcel}
              isLoading={downloading}
              leftIcon={<Download size={14} />}
            >
              Export to Excel
            </Button>
          </div>
        }
      >
        {!isError && !isLoading && chips.length > 1 && (
          <div className="px-4 pt-3 pb-2 space-y-1.5">
            <FilterChips items={chips} value={filter} onChange={(k) => setFilter(k as StatusFilter)} />
            {filter && (
              <div className="text-[11.5px] text-text-500">
                {shown.length} staff · {matching} day{matching === 1 ? '' : 's'}
              </div>
            )}
          </div>
        )}
        {isError ? (
          <div className="py-10 text-center text-[13px] text-text-700">The register could not be loaded.</div>
        ) : isLoading ? (
          <div className="py-10 text-center text-[13px] text-text-500">Loading…</div>
        ) : staff.length === 0 ? (
          <div className="py-10 text-center text-[13px] text-text-500">
            {search ? 'Nobody by that name.' : 'No staff in this month.'}
          </div>
        ) : shown.length === 0 ? (
          <div className="py-10 text-center text-[13px] text-text-500">No days of that kind in {monthLabel(month)}.</div>
        ) : (
          <div className={`overflow-x-auto ${isFetching ? 'opacity-70' : ''}`}>
            <table className="border-collapse text-[12px]">
              <thead>
                <tr className="border-b border-background-600">
                  <th
                    className={`${stickyCell} px-3 py-2 text-left text-[11px] font-[650] uppercase tracking-[0.05em] text-text-500 min-w-[130px] sm:min-w-[170px] border-r border-background-600`}
                  >
                    Staff
                  </th>
                  {days.map((d) => (
                    <th
                      key={d}
                      className={`px-0.5 py-1.5 min-w-[30px] text-center font-semibold ${
                        d === today ? 'text-primary-600' : 'text-text-500'
                      }`}
                    >
                      <div className="text-[11.5px] tabular-nums">{dayOfMonth(d)}</div>
                      <div className="text-[9.5px] font-medium">{weekdayShort(d).slice(0, 2)}</div>
                    </th>
                  ))}
                  {TOTAL_COLUMNS.map((c) => (
                    <th
                      key={c.key}
                      title={c.title}
                      className="px-2 py-1.5 text-center text-[11px] font-[650] text-text-500 border-l border-background-600 whitespace-nowrap"
                    >
                      {c.label}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {shown.map((s) => {
                  const byDate = new Map(s.days.map((d) => [d.date, d]));
                  const rules = ownRulesText(s);
                  return (
                    <tr key={s.userId} className="border-b border-background-600 last:border-0">
                      <td className={`${stickyCell} px-3 py-1.5 border-r border-background-600`}>
                        <div className="text-[12.5px] font-semibold text-text-900 truncate max-w-[150px] sm:max-w-[200px]">{s.name}</div>
                        {s.staffTypeLabel && <div className="text-[10.5px] text-text-500">{s.staffTypeLabel}</div>}
                        {rules && (
                          <div
                            className="text-[10.5px] leading-tight text-text-500 whitespace-normal max-w-[150px] sm:max-w-[200px]"
                            title={rules}
                          >
                            {rules}
                          </div>
                        )}
                      </td>
                      {days.map((date) => {
                        const day = byDate.get(date);
                        const m = statusMeta(day ? day.status : 'FUTURE');
                        const flag = placeFlag(day?.checkInLocation);
                        // The days the filter does not keep fade, so the kept ones stand out along the row.
                        const faded = !!filter && !(day && dayMatches(filter, day));
                        const where =
                          flag === 'outside'
                            ? ` · checked in outside the office${
                                fmtDistance(day?.checkInLocation?.distanceMeters)
                                  ? ` (${fmtDistance(day?.checkInLocation?.distanceMeters)})`
                                  : ''
                              }`
                            : flag === 'none'
                              ? ` · no location (${issueText(day?.checkInLocation?.issue)})`
                              : '';
                        return (
                          <td key={date} className="p-[2px]">
                            <button
                              onClick={() => day && setPicked({ staff: s, day })}
                              disabled={!day}
                              title={`${fmtDate(date)}${m.label ? ` · ${m.label}` : ''}${
                                day?.checkInAt ? ` · ${fmtSpan(day.checkInAt, day.checkOutAt)}` : ''
                              }${day?.checkInLocation?.place === 'REMOTE' ? ' · remote' : ''}${where}${day?.corrected ? ' · corrected' : ''}`}
                              className={`relative w-[28px] h-[26px] rounded-[6px] text-[10.5px] font-bold flex items-center justify-center hover:ring-1 hover:ring-primary-600 disabled:hover:ring-0 ${
                                faded ? 'opacity-30' : ''
                              }`}
                              style={stColours(m.st)}
                            >
                              {m.code}
                              {day?.corrected && (
                                <span
                                  className="absolute top-[2px] right-[2px] w-[5px] h-[5px] rounded-full bg-primary-600"
                                  aria-label="corrected"
                                />
                              )}
                              {flag && (
                                <span
                                  className="absolute bottom-[2px] left-[2px] w-[6px] h-[6px] rounded-full"
                                  style={
                                    flag === 'outside'
                                      ? { background: stFg('potential') }
                                      : { border: `1.5px solid ${stFg('lost')}` }
                                  }
                                  aria-label={flag === 'outside' ? 'outside office' : 'no location'}
                                />
                              )}
                            </button>
                          </td>
                        );
                      })}
                      {TOTAL_COLUMNS.map((c, i) => (
                        <td
                          key={c.key}
                          className={`px-2 py-1.5 text-center tabular-nums text-text-900 whitespace-nowrap ${
                            i === 0 ? 'border-l border-background-600 font-semibold' : ''
                          }`}
                        >
                          {fmtTotal(c.key, s.totals)}
                        </td>
                      ))}
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
        <div className="px-4 py-3 border-t border-background-600 space-y-1.5">
          <StatusLegend />
          <div className="text-[11.5px] text-text-500">
            LV and ½LV are paid leave; LOP and ½LOP are leave without pay, taken once the month's paid leave
            days (PL left in the totals) are used up. LOP days are the absent days plus the leave without pay.
            A dot on a day means its times were set by hand. At the bottom left, an orange dot means the
            check-in was outside the office, a red ring that it was done without a location. A dash is a
            day that does not count: before
            attendance started or the person joined, or after they left. Click a day for its times
            {canCorrect ? ' or to correct them' : ''}.
          </div>
        </div>
      </Panel>

      {picked && (
        <DayDialog
          key={`${picked.staff.userId}-${picked.day.date}`}
          picked={picked}
          canCorrect={canCorrect}
          own={myId !== undefined && picked.staff.userId === myId}
          onClose={() => setPicked(null)}
        />
      )}
    </div>
  );
}

function DayDialog({
  picked,
  canCorrect,
  own,
  onClose,
}: {
  picked: Picked;
  canCorrect: boolean;
  /** The signed-in person's own row. */
  own: boolean;
  onClose: () => void;
}) {
  const { staff, day } = picked;
  const future = day.status === 'FUTURE';
  const [editing, setEditing] = useState(false);
  const [checkInAt, setCheckInAt] = useState(toHHmm(day.checkInAt));
  const [checkOutAt, setCheckOutAt] = useState(toHHmm(day.checkOutAt));
  const [reason, setReason] = useState('');
  const [correct, { isLoading: saving }] = useCorrectRecordMutation();

  const removing = !checkInAt && !checkOutAt && !!day.checkInAt;

  const save = async () => {
    if (!checkInAt && !checkOutAt && !day.checkInAt && !day.checkOutAt) {
      toast.error('Set the check-in time');
      return;
    }
    const problem = correctionProblem({ checkInAt, checkOutAt, reason }, future);
    if (problem) {
      toast.error(problem);
      return;
    }
    try {
      await correct({
        userId: staff.userId,
        date: day.date,
        checkInAt: checkInAt || null,
        checkOutAt: checkOutAt || null,
        reason: reason.trim(),
      }).unwrap();
      toast.success(removing ? 'Times removed' : 'Times saved');
      onClose();
    } catch (e) {
      toast.error(errorText(e, 'Could not save the times'));
    }
  };

  return (
    <Modal isOpen onClose={onClose} title={staff.name} size="sm">
      <ModalBody>
        <div className="space-y-3 text-[13px]">
          <div className="flex items-center gap-2.5 flex-wrap">
            <span className="font-semibold text-text-900">{fmtDate(day.date)}</span>
            <StatusPill status={day.status} small />
          </div>
          {!editing ? (
            <>
              <div className="grid grid-cols-3 gap-2">
                {[
                  ['In', fmtClock(day.checkInAt) || '—'],
                  ['Out', fmtClock(day.checkOutAt) || '—'],
                  ['Hours', day.checkInAt ? fmtHours(day.hours) : '—'],
                ].map(([k, v]) => (
                  <div key={k} className="rounded-[10px] bg-background-700 border border-background-600 px-3 py-2">
                    <div className="text-[11px] uppercase tracking-[0.05em] text-text-500">{k}</div>
                    <div className="text-[14px] font-semibold text-text-900 tabular-nums">{v}</div>
                  </div>
                ))}
              </div>
              {ON_LEAVE.has(day.status ?? '') && <div className="text-[12px] text-text-500">{leaveDayText(day.status)}</div>}
              {(day.checkInPhoto || day.checkOutPhoto) && (
                <div className="flex items-start gap-x-4 gap-y-2 flex-wrap text-[12px] text-text-500">
                  {day.checkInPhoto && (
                    <span className="inline-flex items-start gap-1.5">
                      In <PhotoThumb photo={day.checkInPhoto} title={`${staff.name} · In ${fmtClock(day.checkInAt)}`} size={96} />
                    </span>
                  )}
                  {day.checkOutPhoto && (
                    <span className="inline-flex items-start gap-1.5">
                      Out <PhotoThumb photo={day.checkOutPhoto} title={`${staff.name} · Out ${fmtClock(day.checkOutAt)}`} size={96} />
                    </span>
                  )}
                </div>
              )}
              {(day.checkInLocation || day.checkOutLocation) && (
                // Top-aligned: with the place in words a badge is two lines, and "In" belongs beside the first.
                <div className="flex items-start gap-x-3 gap-y-1.5 flex-wrap text-[12px] text-text-500">
                  {day.checkInLocation && (
                    <span className="inline-flex items-start gap-1.5">
                      In <PlaceBadge location={day.checkInLocation} address />
                    </span>
                  )}
                  {day.checkOutLocation && (
                    <span className="inline-flex items-start gap-1.5">
                      Out <PlaceBadge location={day.checkOutLocation} address />
                    </span>
                  )}
                </div>
              )}
              {day.corrected && (
                <div className="text-[12px] text-text-500">
                  Times set by hand{day.correctedByName ? ` by ${day.correctedByName}` : ''}
                  {day.correctionReason ? ` — ${day.correctionReason}` : ''}
                </div>
              )}
              {canCorrect && own && !future && (
                <div className="text-[12px] text-text-500">Someone else has to correct your own times.</div>
              )}
              {anyAddress([day.checkInLocation, day.checkOutLocation]) && (
                <div className="text-[10.5px]">
                  <PlaceAttribution />
                </div>
              )}
            </>
          ) : (
            <>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div className="flex flex-col gap-1 text-[12px] text-text-700">
                  Check-in
                  <TimeInput12 label="Check-in" value={checkInAt} onChange={setCheckInAt} allowEmpty />
                </div>
                <div className="flex flex-col gap-1 text-[12px] text-text-700">
                  Check-out
                  <TimeInput12 label="Check-out" value={checkOutAt} onChange={setCheckOutAt} allowEmpty />
                </div>
              </div>
              <button
                type="button"
                onClick={() => {
                  setCheckInAt('');
                  setCheckOutAt('');
                }}
                className="text-[12px] text-text-700 hover:text-error"
              >
                Clear both times (removes the day's record)
              </button>
              <label className="flex flex-col gap-1 text-[12px] text-text-700">
                Reason
                <input
                  className={FIELD}
                  value={reason}
                  maxLength={MAX_REASON}
                  onChange={(e) => setReason(e.target.value)}
                  placeholder="e.g. Forgot to check out, left at 6:30"
                />
              </label>
            </>
          )}
        </div>
      </ModalBody>
      <ModalFooter>
        {editing ? (
          <>
            <Button variant="ghost" onClick={() => setEditing(false)} disabled={saving}>
              Back
            </Button>
            <Button variant={removing ? 'danger' : 'primary'} onClick={save} isLoading={saving}>
              {removing ? 'Remove times' : 'Save times'}
            </Button>
          </>
        ) : (
          <>
            <Button variant="ghost" onClick={onClose}>
              Close
            </Button>
            {canCorrect && !own && !future && (
              <Button onClick={() => setEditing(true)} leftIcon={<Pencil size={14} />}>
                Correct times
              </Button>
            )}
          </>
        )}
      </ModalFooter>
    </Modal>
  );
}
