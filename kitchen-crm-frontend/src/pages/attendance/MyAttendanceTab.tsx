/**
 * "My attendance": the signed-in staff member's own month (a calendar coloured by status, their
 * totals and how much of the month's paid leave is used up) and, when allowed, their leave — ask
 * for it and see or take back their requests, each with how much of it is paid. A picked day
 * shows where it was checked in and out from and, for a leave day, whether it was paid or is
 * leave without pay. Under today's line: the day's work summary, which the administrator reads on
 * "Daily work".
 */
import { useMemo, useState } from 'react';
import toast from 'react-hot-toast';
import { Clock, Send, X } from 'lucide-react';
import { ConfirmDialog } from '@/components/shared/ConfirmDialog';
import {
  errorText,
  useAskLeaveMutation,
  useCancelLeaveMutation,
  useGetMyLeaveQuery,
  useGetMyMonthQuery,
  useGetMyTodayQuery,
  useServerToday,
} from '@/features/attendance/attendanceAPI';
import {
  calendarWeeks,
  canCancelLeave,
  countTotals,
  dayOfMonth,
  fmtClock,
  fmtDate,
  fmtDays,
  fmtHours,
  fmtRange,
  fmtSpan,
  fmtTotal,
  leaveDays,
  leaveProblem,
  monthOf,
  paidLeaveBalanceText,
  paidLeaveText,
  statusMeta,
  stColours,
  toNumber,
  TOTAL_COLUMNS,
} from '@/features/attendance/attendanceRules';
import type { AttendanceDay, LeaveRequest } from '@/features/attendance/types';
import { CheckInButton } from '@/features/attendance/components/CheckInButton';
import { WorkSummaryCard } from '@/features/attendance/components/WorkSummaryCard';
import { FIELD, MonthSwitcher, Panel } from '@/features/attendance/components/MonthSwitcher';
import { LeaveStatusPill, StatusLegend, StatusPill } from '@/features/attendance/components/StatusPill';
import { PlaceAttribution, PlaceBadge } from '@/features/attendance/components/PlaceBadge';
import { PhotoThumb } from '@/features/attendance/components/PhotoThumb';
import { anyAddress } from '@/features/attendance/location';

const WEEK_HEAD = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];

export function MyAttendanceTab({ canMark, canLeave }: { canMark: boolean; canLeave: boolean }) {
  const { data: today } = useGetMyTodayQuery(undefined, { skip: !canMark });
  // The server's today, never the browser's: the button's answer (re-read every few minutes) when
  // there is one, else the settings' answer. Until either has come there is nothing to go by.
  const settingsToday = useServerToday();
  const todayDate = today?.date ?? settingsToday;
  if (!todayDate) {
    return (
      <Panel>
        <div className="py-10 text-center text-[13px] text-text-500">Loading…</div>
      </Panel>
    );
  }
  const currentMonth = monthOf(todayDate);

  return (
    <div className="space-y-4">
      {canMark && (
        <>
          {today && (
            <Panel>
              <div className="flex items-center gap-4 flex-wrap px-4 py-3.5">
                <div>
                  <div className="text-[11px] font-semibold uppercase tracking-[0.06em] text-text-500">Today</div>
                  <div className="text-[14px] font-semibold text-text-900 mt-0.5">{fmtDate(today.date)}</div>
                </div>
                <StatusPill status={today.status} />
                <div className="text-[12.5px] text-text-700 flex items-center gap-1.5">
                  <Clock size={13} className="text-text-500" />
                  {today.checkInAt ? (
                    <>
                      {fmtSpan(today.checkInAt, today.checkOutAt)}
                      {typeof today.hoursWorked === 'number' && <span className="text-text-500">· {fmtHours(today.hoursWorked)}</span>}
                      <PlaceBadge location={today.checkInLocation} small />
                    </>
                  ) : (
                    <span>Not checked in</span>
                  )}
                </div>
                <div className="text-[12px] text-text-500">
                  {today.ownHours ? 'Your hours' : 'Office'} {fmtClock(today.officeStart)}–{fmtClock(today.officeEnd)}
                  {today.remote ? ' · Remote' : ''}
                </div>
                <div className="flex-1" />
                <CheckInButton />
              </div>
            </Panel>
          )}
          <WorkSummaryCard today={todayDate} />
          <MyMonth key={currentMonth} currentMonth={currentMonth} />
        </>
      )}
      {canLeave && <MyLeave todayDate={todayDate} canMark={canMark} />}
    </div>
  );
}

function MyMonth({ currentMonth }: { currentMonth: string }) {
  const [month, setMonth] = useState(currentMonth);
  const [selected, setSelected] = useState<string | null>(null);
  const { data, isLoading, isError } = useGetMyMonthQuery(month);

  const byDate = useMemo(() => {
    const m = new Map<string, AttendanceDay>();
    (data?.days ?? []).forEach((d) => m.set(d.date, d));
    return m;
  }, [data]);
  const totals = data?.totals ?? countTotals(data?.days ?? []);
  // '' while the server has not said how much paid leave the month has (the fallback totals do not know).
  const balance = paidLeaveBalanceText(totals);
  const lossOfPay = toNumber(totals.lossOfPayDays) ?? 0;
  const picked = selected ? byDate.get(selected) : undefined;
  const paidLeaveDay = picked?.status === 'LEAVE' || picked?.status === 'HALF_LEAVE';
  const unpaidLeaveDay = picked?.status === 'LEAVE_UNPAID' || picked?.status === 'HALF_LEAVE_UNPAID';

  return (
    <Panel
      title="My month"
      right={
        <MonthSwitcher
          month={month}
          current={currentMonth}
          onChange={(m) => {
            setMonth(m);
            setSelected(null);
          }}
        />
      }
    >
      <div className="p-3 sm:p-4 space-y-4">
        {isError ? (
          <div className="text-[13px] text-text-700 py-6 text-center">Your month could not be loaded.</div>
        ) : isLoading ? (
          <div className="text-[13px] text-text-500 py-6 text-center">Loading…</div>
        ) : (
          <>
            {/* Totals, with the month's paid leave above them when the server has sent it */}
            <div className="space-y-2">
              {balance && (
                <div className="rounded-[10px] bg-background-700 border border-background-600 px-3 py-2 text-[12.5px] text-text-700">
                  <span className="text-text-500">Paid leave this month:</span>{' '}
                  <span className="font-semibold text-text-900">{balance}</span>
                  {lossOfPay > 0 && (
                    <>
                      {' · '}
                      <span className="text-text-500">Loss of pay:</span>{' '}
                      <span className="font-semibold text-text-900">{fmtDays(lossOfPay)} day(s)</span>
                    </>
                  )}
                </div>
              )}
              <div className="flex flex-wrap gap-2">
                {TOTAL_COLUMNS.map((c) => (
                  <div
                    key={c.key}
                    title={c.title}
                    className="px-3 py-1.5 rounded-[10px] bg-background-700 border border-background-600 text-[12px]"
                  >
                    <span className="text-text-500">{c.title.split(' (')[0]}</span>{' '}
                    <span className="font-semibold text-text-900 tabular-nums">{fmtTotal(c.key, totals)}</span>
                  </div>
                ))}
              </div>
              <div className="text-[11.5px] text-text-500">
                Approved leave is paid while your paid leave days of the month last; after that it is leave without
                pay (LOP). A weekly off or holiday inside a leave spends none. Unused days lapse with the month.
              </div>
            </div>

            {/* Calendar: seven narrow columns fit a phone; times show from tablet width up. */}
            <div className="grid grid-cols-7 gap-1 sm:gap-1.5">
              {WEEK_HEAD.map((d) => (
                <div key={d} className="text-center text-[10.5px] font-semibold uppercase tracking-[0.05em] text-text-500 pb-0.5">
                  {d}
                </div>
              ))}
              {calendarWeeks(month).flat().map((date, i) => {
                if (!date) {return <div key={`blank-${i}`} />;}
                const day = byDate.get(date);
                // No day sent = nothing to show; a day that does not count (before the start, after leaving) is a dash.
                const m = statusMeta(day ? day.status : 'FUTURE');
                const active = selected === date;
                return (
                  <button
                    key={date}
                    onClick={() => setSelected(active ? null : date)}
                    className="min-h-[52px] sm:min-h-[66px] rounded-[9px] border text-left px-1.5 py-1 flex flex-col transition-colors"
                    style={{
                      ...stColours(m.st),
                      borderColor: active ? 'var(--color-primary-600)' : 'var(--color-background-600)',
                    }}
                    title={m.label || undefined}
                  >
                    <span className="text-[11.5px] font-semibold text-text-900 tabular-nums">{dayOfMonth(date)}</span>
                    <span className="text-[11px] font-bold">{m.code}</span>
                    {day?.checkInAt && (
                      // In and out on their own lines: 12-hour times side by side do not fit a day's cell.
                      <span className="hidden sm:block text-[10.5px] leading-[1.25] text-text-700 tabular-nums mt-auto whitespace-nowrap">
                        <span className="block">{fmtClock(day.checkInAt)}</span>
                        <span className="block">{fmtClock(day.checkOutAt) || '–'}</span>
                      </span>
                    )}
                  </button>
                );
              })}
            </div>

            {picked && (
              <div className="rounded-[11px] border border-background-600 bg-background-700 px-3.5 py-3 text-[13px] space-y-1.5">
                <div className="flex items-center gap-2.5 flex-wrap">
                  <span className="font-semibold text-text-900">{fmtDate(picked.date)}</span>
                  <StatusPill status={picked.status} small />
                </div>
                {picked.checkInAt && (
                  <div className="text-text-700">
                    In {fmtClock(picked.checkInAt)} · Out {fmtClock(picked.checkOutAt) || '—'} · {fmtHours(picked.hours)}
                  </div>
                )}
                {(picked.checkInPhoto || picked.checkOutPhoto) && (
                  <div className="flex items-start gap-x-4 gap-y-2 flex-wrap text-[12px] text-text-500">
                    {picked.checkInPhoto && (
                      <span className="inline-flex items-start gap-1.5">
                        In <PhotoThumb photo={picked.checkInPhoto} title={`In ${fmtClock(picked.checkInAt)}`} size={72} />
                      </span>
                    )}
                    {picked.checkOutPhoto && (
                      <span className="inline-flex items-start gap-1.5">
                        Out <PhotoThumb photo={picked.checkOutPhoto} title={`Out ${fmtClock(picked.checkOutAt)}`} size={72} />
                      </span>
                    )}
                  </div>
                )}
                {(picked.checkInLocation || picked.checkOutLocation) && (
                  // Top-aligned: the place in words goes under a badge, and "In" belongs beside the badge, not the address.
                  <div className="flex items-start gap-x-3 gap-y-1.5 flex-wrap text-[12px] text-text-500">
                    {picked.checkInLocation && (
                      <span className="inline-flex items-start gap-1.5">
                        In <PlaceBadge location={picked.checkInLocation} small address />
                      </span>
                    )}
                    {picked.checkOutLocation && (
                      <span className="inline-flex items-start gap-1.5">
                        Out <PlaceBadge location={picked.checkOutLocation} small address />
                      </span>
                    )}
                  </div>
                )}
                {anyAddress([picked.checkInLocation, picked.checkOutLocation]) && (
                  <div>
                    <PlaceAttribution />
                  </div>
                )}
                {picked.leave && (
                  <div className="text-text-700">
                    Leave{picked.leave.halfDay ? ' (half day)' : ''}
                    {picked.leave.reason ? `: ${picked.leave.reason}` : ''}
                    {paidLeaveDay ? ' · paid' : ''}
                  </div>
                )}
                {unpaidLeaveDay && (
                  // The leave itself may not be sent for these days, so this stands on its own.
                  <div className="text-text-700">
                    Leave without pay: your paid leave days of the month were used up before this day.
                  </div>
                )}
                {picked.corrected && (
                  <div className="text-text-500 text-[12px]">
                    Times set by {picked.correctedByName ?? 'the office'}
                    {picked.correctionReason ? ` — ${picked.correctionReason}` : ''}
                  </div>
                )}
              </div>
            )}

            <StatusLegend />
          </>
        )}
      </div>
    </Panel>
  );
}

/** canMark: the month panel, with its paid leave banner, is on this screen (it is only for someone who checks in). */
function MyLeave({ todayDate, canMark }: { todayDate: string; canMark: boolean }) {
  const { data: mine = [], isLoading } = useGetMyLeaveQuery();
  const [askLeave, { isLoading: sending }] = useAskLeaveMutation();
  const [cancelLeave, { isLoading: cancelling }] = useCancelLeaveMutation();
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');
  const [halfDay, setHalfDay] = useState(false);
  const [reason, setReason] = useState('');
  const [cancelTarget, setCancelTarget] = useState<LeaveRequest | null>(null);

  const oneDay = !!startDate && (!endDate || endDate === startDate);
  const sorted = useMemo(
    () => [...mine].sort((a, b) => b.startDate.localeCompare(a.startDate) || b.id - a.id),
    [mine],
  );

  const submit = async () => {
    const form = { startDate, endDate: endDate || startDate, halfDay: halfDay && oneDay };
    const problem = leaveProblem(form, todayDate, mine);
    if (problem) {
      toast.error(problem);
      return;
    }
    try {
      await askLeave({ ...form, reason: reason.trim() || undefined }).unwrap();
      toast.success('Leave asked for — the administrator will answer');
      setStartDate('');
      setEndDate('');
      setHalfDay(false);
      setReason('');
    } catch (e) {
      toast.error(errorText(e, 'Could not send the request'));
    }
  };

  const doCancel = async () => {
    if (!cancelTarget) {return;}
    try {
      await cancelLeave(cancelTarget.id).unwrap();
      toast.success('Request cancelled');
      setCancelTarget(null);
    } catch (e) {
      toast.error(errorText(e, 'Could not cancel the request'));
    }
  };

  return (
    <Panel title="My leave">
      <div className="p-3 sm:p-4 space-y-4">
        {/* Ask for leave */}
        <div className="grid gap-3 sm:grid-cols-[auto_auto_1fr] items-end">
          <label className="flex flex-col gap-1 text-[12px] text-text-700">
            From
            <input
              type="date"
              className={FIELD}
              value={startDate}
              onChange={(e) => {
                setStartDate(e.target.value);
                if (!endDate || endDate < e.target.value) {setEndDate(e.target.value);}
              }}
            />
          </label>
          <label className="flex flex-col gap-1 text-[12px] text-text-700">
            To
            <input
              type="date"
              className={FIELD}
              value={endDate}
              min={startDate || undefined}
              onChange={(e) => setEndDate(e.target.value)}
            />
          </label>
          <label
            className={`flex items-center gap-2 text-[12.5px] h-[36px] ${oneDay ? 'text-text-900' : 'text-text-500'}`}
            title={oneDay ? undefined : 'A half day is for one day only'}
          >
            <input
              type="checkbox"
              checked={halfDay && oneDay}
              disabled={!oneDay}
              onChange={(e) => setHalfDay(e.target.checked)}
            />
            Half day
          </label>
        </div>
        <div className="space-y-2">
          <div className="flex gap-3 items-end flex-wrap">
            <label className="flex flex-col gap-1 text-[12px] text-text-700 flex-1 min-w-[220px]">
              Reason (optional)
              <input
                className={FIELD}
                value={reason}
                maxLength={500}
                onChange={(e) => setReason(e.target.value)}
                placeholder="e.g. Family function"
              />
            </label>
            <button
              onClick={submit}
              disabled={sending}
              className="btn-raised-accent inline-flex items-center gap-2 h-[36px] px-3.5 rounded-[10px] text-[13px] font-semibold disabled:opacity-60"
            >
              <Send size={14} />
              Ask for leave
              {startDate && (
                <span className="opacity-80 font-medium">
                  · {leaveDays(startDate, endDate || startDate, halfDay && oneDay)} day(s)
                </span>
              )}
            </button>
          </div>
          {/* "Above" only when the month panel is there to point at; someone with the leave right alone has none. */}
          <div className="text-[11.5px] text-text-500">
            Leave is paid while your paid leave days of the month last{canMark ? ' (see Paid leave above)' : ''}; the
            rest is without pay. The administrator sees the split before approving.
          </div>
        </div>

        {/* My requests */}
        <div className="border-t border-background-600 pt-3">
          <div className="text-[12px] font-semibold uppercase tracking-[0.06em] text-text-500 mb-2">My requests</div>
          {isLoading ? (
            <div className="text-[13px] text-text-500">Loading…</div>
          ) : sorted.length === 0 ? (
            <div className="text-[13px] text-text-500">No leave asked for yet.</div>
          ) : (
            <div className="divide-y divide-background-600">
              {sorted.map((r) => {
                // '' until the server has worked out how much of it the month's paid leave pays for.
                const split = paidLeaveText(r);
                return (
                  <div key={r.id} className="py-2.5 flex items-start gap-3 flex-wrap">
                    <div className="flex-1 min-w-[200px]">
                      <div className="text-[13px] font-semibold text-text-900">
                        {fmtRange(r.startDate, r.endDate)}
                        <span className="ml-2 text-[12px] font-medium text-text-500">
                          {r.halfDay ? 'half day' : `${r.days ?? leaveDays(r.startDate, r.endDate, false)} day(s)`}
                        </span>
                        {split && <span className="text-[12px] font-medium text-text-500"> · {split}</span>}
                      </div>
                      {r.reason && <div className="text-[12.5px] text-text-700 mt-0.5">{r.reason}</div>}
                      {(r.decidedByName || r.decisionNote) && r.status !== 'PENDING' && (
                        <div className="text-[12px] text-text-500 mt-0.5">
                          {r.decidedByName ? `By ${r.decidedByName}` : ''}
                          {r.decisionNote ? ` — ${r.decisionNote}` : ''}
                        </div>
                      )}
                    </div>
                    <LeaveStatusPill status={r.status} />
                    {canCancelLeave(r, todayDate) && (
                      <button
                        onClick={() => setCancelTarget(r)}
                        className="inline-flex items-center gap-1 text-[12px] font-medium text-text-700 hover:text-error"
                      >
                        <X size={13} />
                        Cancel
                      </button>
                    )}
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </div>

      <ConfirmDialog
        isOpen={!!cancelTarget}
        onClose={() => setCancelTarget(null)}
        onConfirm={doCancel}
        isLoading={cancelling}
        type="warning"
        title="Cancel this leave?"
        message={
          cancelTarget
            ? `Your ${cancelTarget.status === 'APPROVED' ? 'approved ' : ''}leave for ${fmtRange(cancelTarget.startDate, cancelTarget.endDate)} will be cancelled.`
            : ''
        }
        confirmText="Cancel leave"
        cancelText="Keep it"
      />
    </Panel>
  );
}
