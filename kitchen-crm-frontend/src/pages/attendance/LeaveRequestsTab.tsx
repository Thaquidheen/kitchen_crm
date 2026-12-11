/**
 * "Leave requests": what staff asked for, waiting ones first. Approve or refuse with a note; only
 * a waiting request can be answered, and never by the person who asked (the server refuses both).
 * Each request says how much of it the month's paid leave days pay for and how much is leave
 * without pay (the server works that out). An approver can also record leave for someone else,
 * approved at once and up to a year back: leave the person could not ask for themselves, or an
 * absence that should count as leave. Approved leave, past or ahead, can be revoked (a recording
 * for the wrong person or days, an approval that was a mistake); the days then read as they would
 * without it.
 */
import { useMemo, useState } from 'react';
import toast from 'react-hot-toast';
import { CalendarPlus, Check, Undo2, X } from 'lucide-react';
import { FilterChips } from '@/components/shared/FilterChips';
import { Modal, ModalBody, ModalFooter } from '@/components/ui/Modal';
import { Button } from '@/components/ui/Button';
import { useAppSelector } from '@/app/hooks';
import {
  errorText,
  useDecideLeaveMutation,
  useGetLeaveRequestsQuery,
  useGetLeaveStaffQuery,
  useRecordLeaveMutation,
  useRevokeLeaveMutation,
  useServerToday,
} from '@/features/attendance/attendanceAPI';
import {
  fmtDate,
  fmtRange,
  leaveDays,
  leaveProblem,
  MAX_LEAVE_DAYS_BACK_RECORDED,
  paidLeaveText,
  sortLeaveRequests,
  toNumber,
} from '@/features/attendance/attendanceRules';
import type { LeaveRequest } from '@/features/attendance/types';
import { FIELD, Panel } from '@/features/attendance/components/MonthSwitcher';
import { LeaveStatusPill } from '@/features/attendance/components/StatusPill';

export function LeaveRequestsTab() {
  const [filter, setFilter] = useState<'PENDING' | 'ALL'>('PENDING');
  const { data = [], isLoading, isError } = useGetLeaveRequestsQuery(filter);
  const { data: pending = [] } = useGetLeaveRequestsQuery('PENDING');
  const list = useMemo(() => sortLeaveRequests(data), [data]);
  const [deciding, setDeciding] = useState<{ request: LeaveRequest; approve: boolean } | null>(null);
  const [revoking, setRevoking] = useState<LeaveRequest | null>(null);
  const [recording, setRecording] = useState(false);
  const myId = useAppSelector((state) => state.auth.user?.id);

  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between gap-2 flex-wrap">
        <FilterChips
          items={[
            { key: 'PENDING', label: 'Waiting', st: 'potential', count: pending.length },
            { key: 'ALL', label: 'All requests' },
          ]}
          value={filter}
          onChange={(k) => setFilter(k as 'PENDING' | 'ALL')}
        />
        <Button size="sm" variant="secondary" leftIcon={<CalendarPlus size={14} />} onClick={() => setRecording(true)}>
          Record leave
        </Button>
      </div>
      <Panel>
        {isError ? (
          <div className="py-10 text-center text-[13px] text-text-700">Leave requests could not be loaded.</div>
        ) : isLoading ? (
          <div className="py-10 text-center text-[13px] text-text-500">Loading…</div>
        ) : list.length === 0 ? (
          <div className="py-10 text-center text-[13px] text-text-500">
            {filter === 'PENDING' ? 'Nothing waiting for an answer.' : 'No leave asked for yet.'}
          </div>
        ) : (
          <div className="divide-y divide-background-600">
            {list.map((r) => (
              <div key={r.id} className="px-4 py-3 flex items-start gap-3 flex-wrap">
                <div className="flex-1 min-w-[220px]">
                  <div className="text-[13.5px] font-semibold text-text-900">{r.name ?? 'Staff member'}</div>
                  <div className="text-[13px] text-text-900 mt-0.5">
                    {fmtRange(r.startDate, r.endDate)}
                    <span className="ml-2 text-[12px] text-text-500">
                      {r.halfDay ? 'half day' : `${r.days ?? leaveDays(r.startDate, r.endDate, false)} day(s)`}
                    </span>
                    <PaidSplit request={r} />
                  </div>
                  {r.reason && <div className="text-[12.5px] text-text-700 mt-0.5">{r.reason}</div>}
                  <div className="text-[11.5px] text-text-500 mt-1">
                    {r.createdAt ? `Asked ${fmtDate(r.createdAt.slice(0, 10))}` : ''}
                    {(r.status === 'APPROVED' || r.status === 'REFUSED') && r.decidedByName ? ` · Answered by ${r.decidedByName}` : ''}
                    {r.decisionNote ? ` — ${r.decisionNote}` : ''}
                  </div>
                </div>
                <LeaveStatusPill status={r.status} />
                {r.status === 'PENDING' && myId !== undefined && r.userId === myId ? (
                  <div className="text-[12px] text-text-500 self-center">Someone else has to approve your own leave.</div>
                ) : r.status === 'PENDING' && (
                  <div className="flex gap-2">
                    <Button size="sm" variant="secondary" leftIcon={<X size={14} />} onClick={() => setDeciding({ request: r, approve: false })}>
                      Refuse
                    </Button>
                    <Button size="sm" leftIcon={<Check size={14} />} onClick={() => setDeciding({ request: r, approve: true })}>
                      Approve
                    </Button>
                  </div>
                )}
                {/* Approved leave can be taken back by an approver, not by the person it is for (the server refuses that too). */}
                {r.status === 'APPROVED' && !(myId !== undefined && r.userId === myId) && (
                  <Button
                    size="sm"
                    variant="ghost"
                    leftIcon={<Undo2 size={14} />}
                    onClick={() => setRevoking(r)}
                    title="Take this approved leave back"
                  >
                    Revoke
                  </Button>
                )}
              </div>
            ))}
          </div>
        )}
      </Panel>

      {deciding && (
        <DecideDialog
          key={`${deciding.request.id}-${deciding.approve}`}
          request={deciding.request}
          approve={deciding.approve}
          onClose={() => setDeciding(null)}
        />
      )}
      {revoking && <RevokeDialog key={revoking.id} request={revoking} onClose={() => setRevoking(null)} />}
      {recording && <RecordLeaveDialog myId={myId} onClose={() => setRecording(false)} />}
    </div>
  );
}

/**
 * An approver takes approved leave back, past or ahead. The days go back to what they are without
 * the leave (absent, or worked), and the paid leave days it used are free again for the month. The
 * staff member sees the note with the cancelled request.
 */
function RevokeDialog({ request, onClose }: { request: LeaveRequest; onClose: () => void }) {
  const [note, setNote] = useState('');
  const [revoke, { isLoading }] = useRevokeLeaveMutation();

  const submit = async () => {
    try {
      await revoke({ id: request.id, note: note.trim() || undefined }).unwrap();
      toast.success(`Leave ${fmtRange(request.startDate, request.endDate)} revoked`);
      onClose();
    } catch (e) {
      toast.error(errorText(e, 'Could not revoke the leave'));
    }
  };

  return (
    <Modal isOpen onClose={onClose} title="Revoke leave" size="sm">
      <ModalBody>
        <p className="text-[13.5px] text-text-700 mb-3">
          {request.name ?? 'Staff member'} · {fmtRange(request.startDate, request.endDate)}
          {request.halfDay ? ' (half day)' : ''}
        </p>
        <p className="text-[13px] text-text-700 mb-3">
          The days go back to what they are without this leave (absent, or worked), and the paid leave days it used are
          free again. The staff member sees the note.
        </p>
        <label className="flex flex-col gap-1 text-[12px] text-text-700">
          Note (optional)
          <input
            className={FIELD}
            value={note}
            maxLength={255}
            onChange={(e) => setNote(e.target.value)}
            placeholder="e.g. Recorded for the wrong person"
          />
        </label>
      </ModalBody>
      <ModalFooter>
        <Button variant="ghost" onClick={onClose} disabled={isLoading}>
          Cancel
        </Button>
        <Button variant="danger" onClick={submit} isLoading={isLoading}>
          Revoke
        </Button>
      </ModalFooter>
    </Modal>
  );
}

/**
 * " · 2 paid, 1 without pay" after the days of a request; nothing while the server has not said.
 * Red when any of it costs pay, so such a request stands out in the list.
 */
function PaidSplit({ request }: { request: LeaveRequest }) {
  const text = paidLeaveText(request);
  if (!text) {return null;}
  const costsPay = (toNumber(request.unpaidDays) ?? 0) > 0;
  return (
    <span className="text-[12px] text-text-500" style={costsPay ? { color: 'var(--st-lost-fg)' } : undefined}>
      {' · '}
      {text}
    </span>
  );
}

/** The approve dialog's line on how much of the request the month's paid leave days pay for. */
const splitSentence = (split: string): string => {
  if (split === 'without pay') {return 'The month\'s paid leave days are used up: all of it is leave without pay.';}
  if (split === 'paid') {return 'All of it is paid: the month\'s paid leave days cover it.';}
  if (split === 'no working days') {return 'None of it falls on a working day, so it spends no paid leave.';}
  return `Of these days, ${split}.`;
};

function DecideDialog({ request, approve, onClose }: { request: LeaveRequest; approve: boolean; onClose: () => void }) {
  const [note, setNote] = useState('');
  const [decide, { isLoading }] = useDecideLeaveMutation();
  const split = paidLeaveText(request);

  const submit = async () => {
    try {
      await decide({ id: request.id, approve, note: note.trim() || undefined }).unwrap();
      toast.success(approve ? 'Leave approved' : 'Leave refused');
      onClose();
    } catch (e) {
      toast.error(errorText(e, 'Could not save the decision'));
    }
  };

  return (
    <Modal isOpen onClose={onClose} title={approve ? 'Approve leave' : 'Refuse leave'} size="sm">
      <ModalBody>
        <p className="text-[13.5px] text-text-700 mb-3">
          {request.name ?? 'Staff member'} · {fmtRange(request.startDate, request.endDate)}
          {request.halfDay ? ' (half day)' : ''}
        </p>
        {approve && split && <p className="text-[13px] text-text-700 mb-3">{splitSentence(split)}</p>}
        <label className="flex flex-col gap-1 text-[12px] text-text-700">
          Note {approve ? '(optional)' : '(optional, the staff member sees it)'}
          <input className={FIELD} value={note} maxLength={255} onChange={(e) => setNote(e.target.value)} />
        </label>
      </ModalBody>
      <ModalFooter>
        <Button variant="ghost" onClick={onClose} disabled={isLoading}>
          Cancel
        </Button>
        <Button variant={approve ? 'primary' : 'danger'} onClick={submit} isLoading={isLoading}>
          {approve ? 'Approve' : 'Refuse'}
        </Button>
      </ModalFooter>
    </Modal>
  );
}

/**
 * An approver records someone else's leave. It is approved at once, so the server answers with
 * how much of it is paid and the toast repeats that. The signed-in person is not offered: the
 * server refuses leave recorded for oneself.
 */
function RecordLeaveDialog({ myId, onClose }: { myId: number | undefined; onClose: () => void }) {
  // The server's today, so "how far back" is judged on its calendar, not the browser's.
  const today = useServerToday();
  const { data: staff = [], isError: staffFailed } = useGetLeaveStaffQuery();
  const [recordLeave, { isLoading }] = useRecordLeaveMutation();
  const [userId, setUserId] = useState('');
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');
  const [halfDay, setHalfDay] = useState(false);
  const [reason, setReason] = useState('');

  const others = useMemo(() => staff.filter((s) => s.userId !== myId), [staff, myId]);
  const chosen = others.find((s) => String(s.userId) === userId);
  const oneDay = !!startDate && (!endDate || endDate === startDate);

  const submit = async () => {
    if (!today) {return;}
    if (!chosen) {
      toast.error('Choose whose leave it is');
      return;
    }
    const form = { startDate, endDate: endDate || startDate, halfDay: halfDay && oneDay };
    const problem = leaveProblem(form, today, [], MAX_LEAVE_DAYS_BACK_RECORDED, chosen.name);
    if (problem) {
      toast.error(problem);
      return;
    }
    try {
      const result = await recordLeave({ ...form, userId: chosen.userId, reason: reason.trim() || undefined }).unwrap();
      const split = paidLeaveText(result);
      toast.success(`Leave recorded for ${chosen.name}, ${fmtRange(form.startDate, form.endDate)}${split ? ` (${split})` : ''}`);
      onClose();
    } catch (e) {
      toast.error(errorText(e, 'Could not record the leave'));
    }
  };

  return (
    <Modal isOpen onClose={onClose} title="Record leave for someone" size="sm">
      <ModalBody className="space-y-3">
        <label className="flex flex-col gap-1 text-[12px] text-text-700">
          Staff member
          <select className={FIELD} value={userId} onChange={(e) => setUserId(e.target.value)}>
            <option value="">Choose a staff member</option>
            {others.map((s) => (
              <option key={s.userId} value={s.userId}>
                {s.name}
                {s.staffTypeLabel ? ` · ${s.staffTypeLabel}` : ''}
              </option>
            ))}
          </select>
          {staffFailed && <span className="text-[12px] text-text-700">The staff list could not be loaded.</span>}
        </label>
        {/* Stacked on a phone: two date inputs side by side do not fit a small dialog's width. */}
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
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
        </div>
        <label
          className={`flex items-center gap-2 text-[12.5px] ${oneDay ? 'text-text-900' : 'text-text-500'}`}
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
        <label className="flex flex-col gap-1 text-[12px] text-text-700">
          Reason (optional)
          <input
            className={FIELD}
            value={reason}
            maxLength={500}
            onChange={(e) => setReason(e.target.value)}
            placeholder="e.g. Was sick, informed by phone"
          />
        </label>
        <p className="text-[11.5px] text-text-500">
          Use this for leave the person could not ask for themselves, or an absence that should count as leave. It is
          approved at once and can reach back up to a year. Paid while their paid leave days of the month last; the rest
          is leave without pay.
        </p>
      </ModalBody>
      <ModalFooter>
        <Button variant="ghost" onClick={onClose} disabled={isLoading}>
          Cancel
        </Button>
        <Button onClick={submit} isLoading={isLoading} disabled={!today}>
          Save
        </Button>
      </ModalFooter>
    </Modal>
  );
}
