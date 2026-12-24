/**
 * One ticket: what was raised, its whole timeline (notes, screenshots, voice messages, every
 * change of status), and what this person may do now. The server decides the actions; this page
 * only shows them. Opening it marks everything in it as read for this person.
 */
import { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import toast from 'react-hot-toast';
import { ArrowLeft, ArrowRight, MapPin } from 'lucide-react';
import {
  ticketError,
  useClassifyTicketMutation,
  useGetTicketQuery,
  useMarkTicketSeenMutation,
  useTicketStepMutation,
} from '@/features/tickets/ticketsAPI';
import {
  ACTION_BUTTON,
  BODY_MAX,
  entryText,
  KIND_LABEL,
  PRIORITY_LABEL,
  STATUS_LABEL,
  textLength,
} from '@/features/tickets/ticketRules';
import { KindPill, SavedFiles, StatusPill } from '@/features/tickets/components/TicketBits';
import { TicketFilesInput } from '@/features/tickets/components/TicketFilesInput';
import { useTicketFiles } from '@/features/tickets/components/useTicketFiles';
import type { TicketAction, TicketDetail, TicketKind, TicketPriority } from '@/features/tickets/types';
import { FIELD, Panel } from '@/features/attendance/components/MonthSwitcher';
import { fmtReminderDateTime } from '@/utils/reminderFormat';
import { ROUTES } from '@/routes/routes.config';

type Step = Exclude<TicketAction, 'RAISED' | 'NOTE'>;

const initialOf = (name?: string | null) => (name ?? '').trim().charAt(0).toUpperCase() || '?';

/** A short line above the composer telling this person what is expected of them now. */
function nextStepHint(t: TicketDetail): string | null {
  if (t.mine && t.status === 'TO_VERIFY') {
    return 'The administrator says this is done. Check it in the CRM, then confirm it is fixed, or say what is still wrong.';
  }
  if (t.admin && (t.status === 'NEW' || t.status === 'REOPENED')) {
    return t.status === 'NEW'
      ? 'New ticket. Start work on it, or close it if it will not be done.'
      : 'Reopened: the fix did not work. Read the latest note.';
  }
  if (t.admin && t.status === 'IN_PROGRESS') {
    return 'When it is done, send it to verify: the person who raised it will check it.';
  }
  if (t.admin && t.status === 'TO_VERIFY') {
    return 'Waiting for the person who raised it to check the fix.';
  }
  return null;
}

function Composer({ ticket }: { ticket: TicketDetail }) {
  const [step, { isLoading: saving }] = useTicketStepMutation();
  const [body, setBody] = useState('');
  const files = useTicketFiles();
  const [pending, setPending] = useState<Step | 'NOTE' | null>(null);
  const len = textLength(body);
  const tooLong = len > BODY_MAX;
  const steps = ticket.actions.filter((a): a is Step => a !== 'NOTE' && a !== 'RAISED');
  const canNote = ticket.actions.includes('NOTE');
  const busy = saving || files.busy || files.voice.recording;
  const hasSomething = len > 0 || files.hasAny;
  const hint = nextStepHint(ticket);

  const send = async (action: Step | 'NOTE') => {
    if (busy || tooLong) {return;}
    if ((action === 'NOTE' || action === 'REOPEN') && !hasSomething) {
      toast.error(
        action === 'NOTE'
          ? 'Write something, add a screenshot or record a voice message'
          : 'Say what is still wrong: write it, add a screenshot or record a voice message',
      );
      return;
    }
    setPending(action);
    try {
      await step({
        id: ticket.id,
        action: action === 'NOTE' ? undefined : action,
        body: body.trim() || undefined,
        ...files.payload(),
      }).unwrap();
      setBody('');
      files.reset();
      toast.success(action === 'NOTE' ? 'Note added' : `${ACTION_BUTTON[action]}: done`);
    } catch (e) {
      toast.error(ticketError(e, 'Could not save'));
    } finally {
      setPending(null);
    }
  };

  if (steps.length === 0 && !canNote) {
    return (
      <div className="text-[12.5px] text-text-500 px-1">
        You can read this ticket. Only the person who raised it and the administrator can add to it.
      </div>
    );
  }

  // The step to make stand out: the one the ticket is waiting for.
  const main: Step | null = steps.includes('VERIFY')
    ? 'VERIFY'
    : steps.includes('START')
      ? 'START'
      : steps.includes('SEND_TO_VERIFY')
        ? 'SEND_TO_VERIFY'
        : null;

  return (
    <Panel title="Add to this ticket">
      <div className="p-3 sm:p-4 space-y-3" onPaste={files.onPaste}>
        {hint && (
          <div
            className="text-[12.5px] rounded-[10px] px-3 py-2"
            style={{ background: 'var(--st-nego-bg)', color: 'var(--st-nego-fg)' }}
          >
            {hint}
          </div>
        )}
        <div>
          <label htmlFor="ticket-note" className="sr-only">
            Note
          </label>
          <textarea
            id="ticket-note"
            value={body}
            onChange={(e) => setBody(e.target.value)}
            rows={3}
            placeholder={ticket.mine && ticket.status === 'TO_VERIFY' ? 'What did you check? What is still wrong?' : 'Write a note…'}
            aria-describedby="ticket-note-count"
            aria-invalid={tooLong || undefined}
            disabled={saving}
            className="w-full min-h-[90px] px-3 py-2.5 rounded-[10px] border border-background-600 bg-background-900 text-text-900 text-[13.5px] leading-relaxed outline-none focus:border-primary-600 transition-colors resize-y disabled:opacity-60"
          />
          {len > 0 && (
            <div
              id="ticket-note-count"
              className="text-right text-[11.5px] tabular-nums"
              style={{ color: tooLong ? 'var(--color-error)' : 'var(--color-text-500)' }}
            >
              {tooLong ? `Too long: remove ${len - BODY_MAX} · ` : ''}
              {len} / {BODY_MAX}
            </div>
          )}
        </div>
        <TicketFilesInput files={files} disabled={saving} />
        <div className="flex flex-wrap items-center gap-2 pt-1">
          {steps.map((s) => (
            <button
              key={s}
              type="button"
              onClick={() => void send(s)}
              disabled={busy || tooLong}
              className={
                s === main
                  ? 'btn-raised-accent inline-flex items-center h-[38px] px-4 rounded-[11px] text-[13px] font-semibold disabled:opacity-50'
                  : 'inline-flex items-center h-[38px] px-4 rounded-[11px] border border-background-600 text-[13px] font-medium text-text-900 hover:bg-background-700 disabled:opacity-50'
              }
              style={s === 'REOPEN' || s === 'CLOSE' ? { color: s === 'REOPEN' ? 'var(--st-lost-fg)' : undefined } : undefined}
            >
              {pending === s ? 'Saving…' : s === 'REOPEN' && !ticket.mine ? 'Reopen' : ACTION_BUTTON[s]}
            </button>
          ))}
          {canNote && (
            <button
              type="button"
              onClick={() => void send('NOTE')}
              disabled={busy || tooLong || !hasSomething}
              className="inline-flex items-center h-[38px] px-4 rounded-[11px] border border-background-600 text-[13px] font-medium text-text-700 hover:bg-background-700 disabled:opacity-50"
            >
              {pending === 'NOTE' ? 'Saving…' : 'Add note only'}
            </button>
          )}
        </div>
        {steps.length > 0 && (
          <div className="text-[11.5px] text-text-500">The note, screenshots and voice message go with the button you press.</div>
        )}
      </div>
    </Panel>
  );
}

function AdminClassify({ ticket }: { ticket: TicketDetail }) {
  const [classify, { isLoading }] = useClassifyTicketMutation();
  const change = async (body: { kind?: TicketKind; priority?: TicketPriority }) => {
    try {
      await classify({ id: ticket.id, ...body }).unwrap();
    } catch (e) {
      toast.error(ticketError(e, 'Could not change the ticket'));
    }
  };
  return (
    <div className="flex flex-wrap items-center gap-2">
      <select
        aria-label="Kind"
        value={ticket.kind}
        disabled={isLoading}
        onChange={(e) => void change({ kind: e.target.value as TicketKind })}
        className={`${FIELD} h-[32px] text-[12.5px] pr-7`}
      >
        {(['BUG', 'FEATURE'] as const).map((k) => (
          <option key={k} value={k}>
            {KIND_LABEL[k]}
          </option>
        ))}
      </select>
      <select
        aria-label="Priority"
        value={ticket.priority}
        disabled={isLoading}
        onChange={(e) => void change({ priority: e.target.value as TicketPriority })}
        className={`${FIELD} h-[32px] text-[12.5px] pr-7`}
      >
        {(['LOW', 'NORMAL', 'HIGH'] as const).map((p) => (
          <option key={p} value={p}>
            {PRIORITY_LABEL[p]} priority
          </option>
        ))}
      </select>
    </div>
  );
}

export default function TicketDetailPage() {
  const navigate = useNavigate();
  const params = useParams();
  const id = Number(params.id);
  const valid = Number.isInteger(id) && id > 0;
  const { data: t, isLoading, isError, error } = useGetTicketQuery(id, { skip: !valid, pollingInterval: 60000 });
  const [markSeen] = useMarkTicketSeenMutation();

  // Opened: what the timeline shows is no longer new (again whenever a newer entry arrives). Up
  // to the newest entry shown, so a note written meanwhile stays new until it is on screen.
  const lastEntryId = t?.entries.length ? t.entries[t.entries.length - 1].id : undefined;
  useEffect(() => {
    if (valid && lastEntryId) {
      void markSeen({ id, upTo: lastEntryId });
    }
  }, [valid, id, lastEntryId, markSeen]);

  const back = (
    <button
      type="button"
      onClick={() => navigate(ROUTES.TICKETS)}
      className="mb-3 inline-flex items-center gap-1.5 text-[12.5px] text-text-700 hover:text-text-900"
    >
      <ArrowLeft size={15} />
      Tickets
    </button>
  );

  if (!valid || isError) {
    const notFound = !valid || (error as { status?: number } | undefined)?.status === 404;
    return (
      <div className="w-full max-w-[860px]">
        {back}
        <Panel>
          <div className="py-10 px-4 text-center text-[13px] text-text-700">
            {notFound ? 'This ticket does not exist, or you cannot see it.' : 'The ticket could not be loaded.'}
          </div>
        </Panel>
      </div>
    );
  }
  if (isLoading || !t) {
    return (
      <div className="w-full max-w-[860px]">
        {back}
        <Panel>
          <div className="py-10 text-center text-[13px] text-text-500">Loading…</div>
        </Panel>
      </div>
    );
  }

  return (
    <div className="w-full max-w-[860px]">
      {back}
      <div className="mb-4">
        <h1 className="m-0 text-[20px] sm:text-[22px] font-[650] tracking-[-0.01em] text-text-900 break-words">
          <span className="text-text-500 tabular-nums">#{t.id}</span> {t.title}
        </h1>
        <div className="mt-2 flex flex-wrap items-center gap-1.5">
          <StatusPill status={t.status} closedHow={t.closedHow} />
          {!t.admin && <KindPill kind={t.kind} />}
          {!t.admin && t.priority !== 'NORMAL' && (
            <span className="text-[12px] text-text-700">{PRIORITY_LABEL[t.priority]} priority</span>
          )}
          {t.admin && <AdminClassify ticket={t} />}
        </div>
        <div className="mt-2 text-[12.5px] text-text-500 flex flex-wrap gap-x-3 gap-y-1">
          <span>
            Raised by {t.mine ? 'you' : (t.raisedByName ?? 'someone')}, {fmtReminderDateTime(t.createdAt)}
          </span>
          {t.page && (
            <span className="inline-flex items-start gap-1 min-w-0 max-w-full">
              <MapPin size={12} className="mt-[3px] shrink-0" />
              <span className="min-w-0 [overflow-wrap:anywhere]">{t.page}</span>
            </span>
          )}
        </div>
      </div>

      <Panel title="Timeline" className="mb-4">
        <ol className="m-0 p-0 list-none">
          {t.entries.map((e) => (
            <li key={e.id} className="px-3 sm:px-4 py-3 border-b border-background-600 last:border-b-0">
              <div className="flex items-start gap-2.5">
                <span className="w-[30px] h-[30px] rounded-full bg-background-700 text-text-700 text-[12px] font-semibold flex items-center justify-center shrink-0">
                  {initialOf(e.authorName)}
                </span>
                <div className="min-w-0 flex-1">
                  <div className="text-[12.5px] text-text-700 flex flex-wrap items-center gap-x-1.5 gap-y-0.5">
                    <span className="font-semibold text-text-900">{e.authorName ?? 'Someone'}</span>
                    <span>{entryText(e)}</span>
                    <span className="text-text-500">· {fmtReminderDateTime(e.createdAt)}</span>
                  </div>
                  {e.fromStatus && e.toStatus && (
                    <div className="mt-1 inline-flex items-center gap-1 text-[11.5px] text-text-500">
                      {STATUS_LABEL[e.fromStatus]} <ArrowRight size={11} /> {STATUS_LABEL[e.toStatus]}
                    </div>
                  )}
                  {e.body && (
                    <div className="mt-1.5 text-[13.5px] text-text-900 whitespace-pre-wrap break-words">{e.body}</div>
                  )}
                  <SavedFiles files={e.attachments} />
                </div>
              </div>
            </li>
          ))}
        </ol>
      </Panel>

      <Composer key={t.id} ticket={t} />
    </div>
  );
}
