/**
 * "Leave requests": what staff asked for, waiting ones first. Approve or refuse with a note; only
 * a waiting request can be answered, and never by the person who asked (the server refuses both).
 */
import { useMemo, useState } from 'react';
import toast from 'react-hot-toast';
import { Check, X } from 'lucide-react';
import { FilterChips } from '@/components/shared/FilterChips';
import { Modal, ModalBody, ModalFooter } from '@/components/ui/Modal';
import { Button } from '@/components/ui/Button';
import { useAppSelector } from '@/app/hooks';
import { errorText, useDecideLeaveMutation, useGetLeaveRequestsQuery } from '@/features/attendance/attendanceAPI';
import { fmtDate, fmtRange, leaveDays, sortLeaveRequests } from '@/features/attendance/attendanceRules';
import type { LeaveRequest } from '@/features/attendance/types';
import { FIELD, Panel } from '@/features/attendance/components/MonthSwitcher';
import { LeaveStatusPill } from '@/features/attendance/components/StatusPill';

export function LeaveRequestsTab() {
  const [filter, setFilter] = useState<'PENDING' | 'ALL'>('PENDING');
  const { data = [], isLoading, isError } = useGetLeaveRequestsQuery(filter);
  const { data: pending = [] } = useGetLeaveRequestsQuery('PENDING');
  const list = useMemo(() => sortLeaveRequests(data), [data]);
  const [deciding, setDeciding] = useState<{ request: LeaveRequest; approve: boolean } | null>(null);
  const myId = useAppSelector((state) => state.auth.user?.id);

  return (
    <div className="space-y-3">
      <FilterChips
        items={[
          { key: 'PENDING', label: 'Waiting', st: 'potential', count: pending.length },
          { key: 'ALL', label: 'All requests' },
        ]}
        value={filter}
        onChange={(k) => setFilter(k as 'PENDING' | 'ALL')}
      />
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
    </div>
  );
}

function DecideDialog({ request, approve, onClose }: { request: LeaveRequest; approve: boolean; onClose: () => void }) {
  const [note, setNote] = useState('');
  const [decide, { isLoading }] = useDecideLeaveMutation();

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
