/**
 * The top-bar Check in / Check out button.
 *
 * Only for staff allowed attendance.mark; the administrator does not check in. The time is the
 * server's, stamped when the call arrives — the browser only says "now", so a phone with the
 * wrong clock cannot move anyone's day. The state is re-read every five minutes and when the
 * window gets focus back, so a phone left open overnight shows the new day.
 *
 * Before checking in or out a photo is taken with the front camera (PhotoCapture), of everyone,
 * remote or not. A camera that will not open does not stop a check-in: it is marked "no photo".
 *
 * Then the phone is asked where it is. When it will not say, the person is asked to turn on GPS
 * and allow it for the site, with Try again; they can still go on without it, and the server marks
 * the day "no location". The location never stops a check-in.
 */
import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { CheckCircle2, Loader2, LogIn, LogOut } from 'lucide-react';
import toast from 'react-hot-toast';
import { useIsSuperAdmin } from '@/features/auth/useIsSuperAdmin';
import { usePermissions } from '@/features/permissions/usePermissions';
import { Modal, ModalBody, ModalFooter } from '@/components/ui/Modal';
import { Button } from '@/components/ui/Button';
import { TextArea } from '@/components/ui/TextArea';
import { ROUTES } from '@/routes/routes.config';
import { errorText, useCheckInMutation, useCheckOutMutation, useGetMyTodayQuery } from '../attendanceAPI';
import { checkButtonState, fmtClock, fmtHours, stColours } from '../attendanceRules';
import { fixIssue, fixUnanswered, getPhoneLocation, placeToast, type PhoneIssue } from '../location';
import type { Shot } from '../camera';
import type { CheckBody } from '../types';
import { WorkSummaryCard } from './WorkSummaryCard';
import { LocationPrompt } from './LocationPrompt';
import { PhotoCapture } from './PhotoCapture';

const FIVE_MINUTES = 5 * 60 * 1000;

export const CheckInButton: React.FC = () => {
  const isSuperAdmin = useIsSuperAdmin();
  const { can, ready } = usePermissions();
  const allowed = !isSuperAdmin && ready && can('attendance.mark');
  const { data: today, refetch } = useGetMyTodayQuery(undefined, {
    skip: !allowed,
    pollingInterval: FIVE_MINUTES,
    refetchOnFocus: true,
  });
  const [checkIn, { isLoading: checkingIn }] = useCheckInMutation();
  const [checkOut, { isLoading: checkingOut }] = useCheckOutMutation();
  const [confirmOpen, setConfirmOpen] = useState(false);
  /** Checked out: the day's work summary is offered (optional), with a voice button. */
  const [summaryFor, setSummaryFor] = useState<string | null>(null);
  /** A voice message is being recorded or saved in it: the window stays open until that is done. */
  const [summaryBusy, setSummaryBusy] = useState(false);
  const closeSummary = () => {
    if (!summaryBusy) {setSummaryFor(null);}
  };
  const [note, setNote] = useState('');
  /** The photo is being taken, for a check-in or a check-out. */
  const [camera, setCamera] = useState<'in' | 'out' | null>(null);
  /** Asking the phone where it is, for a check-in or a check-out. */
  const [locating, setLocating] = useState<'in' | 'out' | null>(null);
  /** The phone gave no location: the "turn on GPS" question is open. */
  const [prompt, setPrompt] = useState<{
    action: 'in' | 'out';
    /** The photo already taken, sent whichever way the location question ends. */
    shot: Shot;
    issue: PhoneIssue;
    unanswered: boolean;
  } | null>(null);

  // Hidden only while there is no answer at all: a background refetch that fails keeps the last
  // answer (and the button) on screen rather than making it vanish on a flaky connection.
  if (!allowed || !today) {return null;}
  const state = checkButtonState(today);
  if (state.kind === 'none') {return null;}

  /** Sends the check-in or check-out with the photo and where the phone was, or why there is none. */
  const send = async (action: 'in' | 'out', where: CheckBody) => {
    if (action === 'in') {
      try {
        const t = await checkIn(where).unwrap();
        const opens = t.ownHours ? 'your day starts at' : 'the office opens at';
        const late = t.status === 'LATE' || t.late === true ? ` — late, ${opens} ${fmtClock(t.officeStart)}` : '';
        toast.success(`Checked in at ${fmtClock(t.checkInAt)}${placeToast(t.checkInLocation)}${late}`);
      } catch (e) {
        toast.error(errorText(e, 'Could not check in'));
      }
      return;
    }
    try {
      const t = await checkOut(note.trim() ? { ...where, note: note.trim() } : where).unwrap();
      toast.success(`Checked out at ${fmtClock(t.checkOutAt)}${placeToast(t.checkOutLocation)} · ${fmtHours(t.hoursWorked)} today`);
      setNote('');
      // What they did today: offered now, never required (the owner's choice, 2026-12-26).
      if (t.date) {setSummaryFor(t.date);}
    } catch (e) {
      toast.error(errorText(e, 'Could not check out'));
    }
  };

  /**
   * Asks the phone first; without an answer, asks the person to turn GPS on. Someone who works
   * remotely is not asked: their check-ins are "Remote" wherever they are.
   */
  const locateThen = async (action: 'in' | 'out', shot: Shot) => {
    setLocating(action);
    if (today.remote) {
      // The flag may have been turned off since the screen last asked: ask again before skipping GPS.
      // If that fails, ask the phone as for anyone (the server still marks a remote person Remote).
      let stillRemote = false;
      try {
        const fresh = await refetch();
        stillRemote = !!(fresh.isSuccess && fresh.data?.remote);
      } catch {
        stillRemote = false;
      }
      if (stillRemote) {
        setLocating(null);
        await send(action, shot);
        return;
      }
    }
    const fix = await getPhoneLocation();
    setLocating(null);
    const issue = fixIssue(fix);
    if (issue === null && 'latitude' in fix) {
      setPrompt(null);
      await send(action, { ...shot, latitude: fix.latitude, longitude: fix.longitude, accuracy: fix.accuracy });
      return;
    }
    setPrompt({ action, shot, issue: issue ?? 'UNAVAILABLE', unanswered: fixUnanswered(fix) });
  };

  const doCheckIn = () => setCamera('in');

  const doCheckOut = () => {
    setConfirmOpen(false);
    setCamera('out');
  };

  const photoDone = (shot: Shot) => {
    if (!camera) {return;}
    setCamera(null);
    void locateThen(camera, shot);
  };

  const skipLocation = async () => {
    if (!prompt) {return;}
    await send(prompt.action, { ...prompt.shot, locationIssue: prompt.issue });
    setPrompt(null);
  };

  const busy = camera !== null || locating !== null || checkingIn || checkingOut;

  const base =
    'inline-flex items-center gap-1.5 h-[34px] px-2 sm:px-3 rounded-[10px] text-[12.5px] font-semibold whitespace-nowrap transition-colors disabled:opacity-60';

  let button: React.ReactNode;
  if (state.kind === 'in') {
    button = (
      <button onClick={doCheckIn} disabled={busy} className={`${base} btn-raised-accent`} title="Check in now">
        {locating === 'in' ? <Loader2 size={15} className="animate-spin" /> : <LogIn size={15} />}
        {locating === 'in' ? 'Finding location…' : 'Check in'}
      </button>
    );
  } else if (state.kind === 'out') {
    button = (
      <button
        onClick={() => setConfirmOpen(true)}
        disabled={busy}
        className={`${base} border`}
        style={{ ...stColours('quote'), borderColor: 'var(--st-quote-fg)' }}
        title={`Checked in at ${state.since}. Check out when you leave.`}
      >
        {locating === 'out' ? <Loader2 size={15} className="animate-spin" /> : <LogOut size={15} />}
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
        disabled={busy}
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
          <p className="text-[12px] text-text-500 mb-3">
            {today.remote
              ? 'A photo is taken with the check-out.'
              : "A photo and your phone's location are taken with the check-out."}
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
      <Modal
        isOpen={summaryFor !== null}
        onClose={closeSummary}
        closeOnOverlayClick={!summaryBusy}
        title="What did you do today?"
        size="md"
      >
        <ModalBody>
          <p className="m-0 mb-3 text-[12.5px] text-text-700">
            Record a voice message or write a few lines for the admin. You can also do it later from My attendance.
          </p>
          {summaryFor && <WorkSummaryCard today={summaryFor} onBusyChange={setSummaryBusy} />}
          {summaryBusy && (
            <p className="m-0 mt-2 text-[12px] text-text-500">Stop the recording and wait until it is saved.</p>
          )}
        </ModalBody>
        <ModalFooter>
          <Button variant="ghost" onClick={closeSummary} disabled={summaryBusy}>
            Later
          </Button>
          <Button onClick={closeSummary} disabled={summaryBusy}>
            Done
          </Button>
        </ModalFooter>
      </Modal>
      {camera && <PhotoCapture action={camera} onDone={photoDone} onClose={() => setCamera(null)} />}
      {prompt && (
        <LocationPrompt
          issue={prompt.issue}
          unanswered={prompt.unanswered}
          action={prompt.action}
          retrying={locating !== null}
          sending={prompt.action === 'in' ? checkingIn : checkingOut}
          onRetry={() => void locateThen(prompt.action, prompt.shot)}
          onSkip={() => void skipLocation()}
          onClose={() => setPrompt(null)}
        />
      )}
    </>
  );
};

export default CheckInButton;
