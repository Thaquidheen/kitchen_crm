/**
 * The top-bar Check in / Check out button.
 *
 * Only for staff allowed attendance.mark; the administrator does not check in. The time is the
 * server's, stamped when the call arrives — the browser only says "now", so a phone with the
 * wrong clock cannot move anyone's day. The state is re-read every five minutes and when the
 * window gets focus back, so a phone left open overnight shows the new day.
 */
import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { CheckCircle2, LogIn, LogOut } from 'lucide-react';
import toast from 'react-hot-toast';
import { useIsSuperAdmin } from '@/features/auth/useIsSuperAdmin';
import { usePermissions } from '@/features/permissions/usePermissions';
import { Modal, ModalBody, ModalFooter } from '@/components/ui/Modal';
import { Button } from '@/components/ui/Button';
import { TextArea } from '@/components/ui/TextArea';
import { ROUTES } from '@/routes/routes.config';
import { errorText, useCheckInMutation, useCheckOutMutation, useGetMyTodayQuery } from '../attendanceAPI';
import { checkButtonState, fmtClock, fmtHours, stColours } from '../attendanceRules';

const FIVE_MINUTES = 5 * 60 * 1000;

export const CheckInButton: React.FC = () => {
  const isSuperAdmin = useIsSuperAdmin();
  const { can, ready } = usePermissions();
  const allowed = !isSuperAdmin && ready && can('attendance.mark');
  const { data: today } = useGetMyTodayQuery(undefined, {
    skip: !allowed,
    pollingInterval: FIVE_MINUTES,
    refetchOnFocus: true,
  });
  const [checkIn, { isLoading: checkingIn }] = useCheckInMutation();
  const [checkOut, { isLoading: checkingOut }] = useCheckOutMutation();
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [note, setNote] = useState('');

  // Hidden only while there is no answer at all: a background refetch that fails keeps the last
  // answer (and the button) on screen rather than making it vanish on a flaky connection.
  if (!allowed || !today) {return null;}
  const state = checkButtonState(today);
  if (state.kind === 'none') {return null;}

  const doCheckIn = async () => {
    try {
      const t = await checkIn().unwrap();
      const late = t.status === 'LATE' || t.late === true ? ` — late, the office opens at ${fmtClock(t.officeStart)}` : '';
      toast.success(`Checked in at ${fmtClock(t.checkInAt)}${late}`);
    } catch (e) {
      toast.error(errorText(e, 'Could not check in'));
    }
  };

  const doCheckOut = async () => {
    try {
      const t = await checkOut(note.trim() ? { note: note.trim() } : undefined).unwrap();
      toast.success(`Checked out at ${fmtClock(t.checkOutAt)} · ${fmtHours(t.hoursWorked)} today`);
      setConfirmOpen(false);
      setNote('');
    } catch (e) {
      toast.error(errorText(e, 'Could not check out'));
    }
  };

  const base =
    'inline-flex items-center gap-1.5 h-[34px] px-2 sm:px-3 rounded-[10px] text-[12.5px] font-semibold whitespace-nowrap transition-colors disabled:opacity-60';

  let button: React.ReactNode;
  if (state.kind === 'in') {
    button = (
      <button onClick={doCheckIn} disabled={checkingIn} className={`${base} btn-raised-accent`} title="Check in now">
        <LogIn size={15} />
        Check in
      </button>
    );
  } else if (state.kind === 'out') {
    button = (
      <button
        onClick={() => setConfirmOpen(true)}
        disabled={checkingOut}
        className={`${base} border`}
        style={{ ...stColours('quote'), borderColor: 'var(--st-quote-fg)' }}
        title={`Checked in at ${state.since}. Check out when you leave.`}
      >
        <LogOut size={15} />
        {/* Short below desktop width, where the header has no room: the time and "Out" are enough. */}
        <span className="lg:hidden">{state.since} · Out</span>
        <span className="hidden lg:inline">{state.text}</span>
      </button>
    );
  } else {
    // Done for the day. A later check-out still moves the time (last one wins), so it stays a button
    // while the server allows it; otherwise it just leads to the attendance page.
    const content = (
      <>
        <CheckCircle2 size={15} />
        {/* Below desktop width the header has room for one word; the times are on the attendance page. */}
        <span className="lg:hidden">Done</span>
        <span className="hidden lg:inline">{state.text}</span>
      </>
    );
    const style = { ...stColours('confirmed') };
    button = today.canCheckOut ? (
      <button
        onClick={() => setConfirmOpen(true)}
        className={base}
        style={style}
        title="Checked out. Click to check out again if you are still working."
      >
        {content}
      </button>
    ) : (
      <Link to={ROUTES.ATTENDANCE} className={base} style={style} title="Your attendance">
        {content}
      </Link>
    );
  }

  return (
    <>
      {button}
      <Modal isOpen={confirmOpen} onClose={() => setConfirmOpen(false)} title="Check out" size="sm">
        <ModalBody>
          <p className="text-[13.5px] text-text-700 mb-3">
            {today.checkOutAt
              ? `You checked out at ${fmtClock(today.checkOutAt)}. Check out again now? The later time counts.`
              : `Checked in at ${fmtClock(today.checkInAt)}. Check out now? The time is taken from the office clock.`}
          </p>
          <TextArea
            label="Note (optional)"
            rows={2}
            maxLength={255}
            value={note}
            onChange={(e) => setNote(e.target.value)}
            placeholder="e.g. Leaving early for a site visit"
          />
        </ModalBody>
        <ModalFooter>
          <Button variant="ghost" onClick={() => setConfirmOpen(false)} disabled={checkingOut}>
            Cancel
          </Button>
          <Button onClick={doCheckOut} isLoading={checkingOut} leftIcon={<LogOut size={15} />}>
            Check out
          </Button>
        </ModalFooter>
      </Modal>
    </>
  );
};

export default CheckInButton;
