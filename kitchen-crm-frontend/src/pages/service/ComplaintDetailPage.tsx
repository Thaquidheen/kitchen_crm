/**
 * One complaint: who called and how to call them back, what is wrong, the whole timeline (notes,
 * photos, voice messages, every change of status) and the next step. The server says which steps
 * this person may take; this page only shows them.
 */
import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import toast from 'react-hot-toast';
import { ArrowLeft, ArrowRight, Phone, Trash2 } from 'lucide-react';
import {
  serviceError,
  useComplaintStepMutation,
  useDeleteComplaintMutation,
  useEditComplaintMutation,
  useGetComplaintFileQuery,
  useGetComplaintQuery,
} from '@/features/service/serviceAPI';
import {
  ACTION_BUTTON,
  CATEGORIES,
  CATEGORY_LABEL,
  CHANNELS,
  CHANNEL_LABEL,
  entryText,
  mainStep,
  needsSomething,
  STATUS_LABEL,
  telOf,
} from '@/features/service/serviceRules';
import { ComplaintStatusPill } from '@/features/service/components/ComplaintBits';
import type {
  ComplaintAction,
  ComplaintCategory,
  ComplaintChannel,
  ComplaintDetail,
  ComplaintProjectType,
} from '@/features/service/types';
import { BODY_MAX, textLength } from '@/features/tickets/ticketRules';
import { SavedFiles } from '@/features/tickets/components/TicketBits';
import { TicketFilesInput } from '@/features/tickets/components/TicketFilesInput';
import { useTicketFiles } from '@/features/tickets/components/useTicketFiles';
import { ProjectTypeTags } from '@/features/customers/components/ProjectTypeTags';
import { ConfirmDialog } from '@/components/shared/ConfirmDialog';
import { FIELD, Panel } from '@/features/attendance/components/MonthSwitcher';
import { fmtReminderDateTime } from '@/utils/reminderFormat';
import { getCustomerDetailRoute, ROUTES } from '@/routes/routes.config';

type Step = 'START' | 'RESOLVE' | 'REOPEN';

const initialOf = (name?: string | null) => (name ?? '').trim().charAt(0).toUpperCase() || '?';

function hintOf(c: ComplaintDetail): string | null {
  if (c.status === 'OPEN') {
    return 'Start work when someone takes it up, or mark it resolved if it was sorted on the phone.';
  }
  if (c.status === 'IN_PROGRESS') {
    return 'When it is fixed, mark it resolved and say what was done.';
  }
  return null;
}

function Composer({ complaint }: { complaint: ComplaintDetail }) {
  const [step, { isLoading: saving }] = useComplaintStepMutation();
  const [body, setBody] = useState('');
  const files = useTicketFiles('photo');
  const [pending, setPending] = useState<Step | 'NOTE' | null>(null);
  const len = textLength(body);
  const tooLong = len > BODY_MAX;
  const steps = complaint.actions.filter((a): a is Step => a === 'START' || a === 'RESOLVE' || a === 'REOPEN');
  const busy = saving || files.busy || files.voice.recording;
  const hasSomething = len > 0 || files.hasAny;
  const main = mainStep(complaint.actions);
  const hint = hintOf(complaint);

  const send = async (action: Step | 'NOTE') => {
    if (busy || tooLong) {
      return;
    }
    if (needsSomething(action as ComplaintAction) && !hasSomething) {
      toast.error(
        action === 'NOTE'
          ? 'Write something, add a photo or record a voice message'
          : 'Say what is wrong again: write it, add a photo or record a voice message',
      );
      return;
    }
    setPending(action);
    try {
      await step({
        id: complaint.id,
        action: action === 'NOTE' ? undefined : action,
        body: body.trim() || undefined,
        ...files.payload(),
      }).unwrap();
      setBody('');
      files.reset();
      toast.success(action === 'NOTE' ? 'Note added' : action === 'RESOLVE' ? 'Marked resolved' : `${ACTION_BUTTON[action]}: done`);
    } catch (e) {
      toast.error(serviceError(e, 'Could not save'));
    } finally {
      setPending(null);
    }
  };

  if (!complaint.canEdit) {
    return <div className="text-[12.5px] text-text-500 px-1">You can read this complaint, but not add to it.</div>;
  }

  return (
    <Panel title="Add to this complaint">
      <div className="p-3 sm:p-4 space-y-3" onPaste={files.onPaste}>
        {hint && (
          <div className="text-[12.5px] rounded-[10px] px-3 py-2" style={{ background: 'var(--st-nego-bg)', color: 'var(--st-nego-fg)' }}>
            {hint}
          </div>
        )}
        <div>
          <label htmlFor="complaint-note" className="sr-only">
            Note
          </label>
          <textarea
            id="complaint-note"
            value={body}
            onChange={(e) => setBody(e.target.value)}
            rows={3}
            placeholder={complaint.status === 'RESOLVED' ? 'Called again? Say what is wrong now…' : 'What was done, who is going, when…'}
            aria-invalid={tooLong || undefined}
            disabled={saving}
            className="w-full min-h-[90px] px-3 py-2.5 rounded-[10px] border border-background-600 bg-background-900 text-text-900 text-[13.5px] leading-relaxed outline-none focus:border-primary-600 transition-colors resize-y disabled:opacity-60"
          />
          {len > 0 && (
            <div className="text-right text-[11.5px] tabular-nums" style={{ color: tooLong ? 'var(--color-error)' : 'var(--color-text-500)' }}>
              {tooLong ? `Too long: remove ${len - BODY_MAX} · ` : ''}
              {len} / {BODY_MAX}
            </div>
          )}
        </div>
        <TicketFilesInput files={files} disabled={saving} noun="photo" />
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
            >
              {pending === s ? 'Saving…' : ACTION_BUTTON[s]}
            </button>
          ))}
          <button
            type="button"
            onClick={() => void send('NOTE')}
            disabled={busy || tooLong || !hasSomething}
            className="inline-flex items-center h-[38px] px-4 rounded-[11px] border border-background-600 text-[13px] font-medium text-text-700 hover:bg-background-700 disabled:opacity-50"
          >
            {pending === 'NOTE' ? 'Saving…' : 'Add note only'}
          </button>
        </div>
        {steps.length > 0 && (
          <div className="text-[11.5px] text-text-500">The note, photos and voice message go with the button you press.</div>
        )}
      </div>
    </Panel>
  );
}

/** Correct what was registered: category, kitchen or wardrobe, how it came in. */
function Corrections({ complaint }: { complaint: ComplaintDetail }) {
  const [edit, { isLoading }] = useEditComplaintMutation();
  const change = async (body: { category?: ComplaintCategory; projectType?: ComplaintProjectType | ''; reportedVia?: ComplaintChannel }) => {
    try {
      await edit({ id: complaint.id, ...body }).unwrap();
    } catch (e) {
      toast.error(serviceError(e, 'Could not change the complaint'));
    }
  };
  const small = `${FIELD} h-[32px] text-[12.5px] pr-7`;
  return (
    <div className="flex flex-wrap items-center gap-2">
      <select
        aria-label="What it is about"
        value={complaint.category}
        disabled={isLoading}
        onChange={(e) => void change({ category: e.target.value as ComplaintCategory })}
        className={small}
      >
        {CATEGORIES.map((c) => (
          <option key={c} value={c}>
            {CATEGORY_LABEL[c]}
          </option>
        ))}
      </select>
      {complaint.customerProjectTypes.length > 1 && (
        <select
          aria-label="Kitchen or wardrobe"
          value={complaint.projectType ?? ''}
          disabled={isLoading}
          onChange={(e) => void change({ projectType: e.target.value as ComplaintProjectType | '' })}
          className={small}
        >
          <option value="">Kitchen or wardrobe?</option>
          <option value="KITCHEN">Kitchen</option>
          <option value="WARDROBE">Wardrobe</option>
        </select>
      )}
      <select
        aria-label="How they told us"
        value={complaint.reportedVia}
        disabled={isLoading}
        onChange={(e) => void change({ reportedVia: e.target.value as ComplaintChannel })}
        className={small}
      >
        {CHANNELS.map((c) => (
          <option key={c} value={c}>
            {CHANNEL_LABEL[c]}
          </option>
        ))}
      </select>
    </div>
  );
}

export default function ComplaintDetailPage() {
  const navigate = useNavigate();
  const params = useParams();
  const id = Number(params.id);
  const valid = Number.isInteger(id) && id > 0;
  const { data: c, isLoading, isError, error } = useGetComplaintQuery(id, { skip: !valid, pollingInterval: 60000 });
  const [remove, { isLoading: removing }] = useDeleteComplaintMutation();
  const [confirmDelete, setConfirmDelete] = useState(false);

  const back = (
    <button
      type="button"
      onClick={() => navigate(ROUTES.SERVICE)}
      className="mb-3 inline-flex items-center gap-1.5 text-[12.5px] text-text-700 hover:text-text-900"
    >
      <ArrowLeft size={15} />
      Service
    </button>
  );

  if (!valid || isError) {
    const notFound = !valid || (error as { status?: number } | undefined)?.status === 404;
    return (
      <div className="w-full max-w-[860px]">
        {back}
        <Panel>
          <div className="py-10 px-4 text-center text-[13px] text-text-700">
            {notFound ? 'This complaint does not exist.' : 'The complaint could not be loaded.'}
          </div>
        </Panel>
      </div>
    );
  }
  if (isLoading || !c) {
    return (
      <div className="w-full max-w-[860px]">
        {back}
        <Panel>
          <div className="py-10 text-center text-[13px] text-text-500">Loading…</div>
        </Panel>
      </div>
    );
  }

  const tel = telOf(c.customerPhone);
  const doDelete = async () => {
    try {
      await remove(c.id).unwrap();
      toast.success(`Complaint #${c.id} deleted`);
      navigate(ROUTES.SERVICE, { replace: true });
    } catch (e) {
      toast.error(serviceError(e, 'Could not delete the complaint'));
    }
  };

  return (
    <div className="w-full max-w-[860px]">
      {back}
      <div className="mb-4">
        <h1 className="m-0 text-[20px] sm:text-[22px] font-[650] tracking-[-0.01em] text-text-900 break-words">
          <span className="text-text-500 tabular-nums">#{c.id}</span> {c.title}
        </h1>
        <div className="mt-2 flex flex-wrap items-center gap-1.5">
          <ComplaintStatusPill status={c.status} />
          {c.projectType && <ProjectTypeTags types={[c.projectType]} />}
          {!c.canEdit && <span className="text-[12px] text-text-700">{CATEGORY_LABEL[c.category]}</span>}
          {c.canEdit && <Corrections complaint={c} />}
        </div>
        <div className="mt-3 flex flex-wrap items-center gap-2 px-3 py-2.5 rounded-[12px] border border-background-600 bg-background-800">
          <div className="min-w-0 flex-1">
            <Link to={getCustomerDetailRoute(c.customerId)} className="text-[14px] font-semibold text-text-900 hover:text-primary-600">
              {c.customerName ?? 'Customer'}
            </Link>
            <div className="text-[12.5px] text-text-600">
              {[c.customerPhone, c.customerPlace].filter(Boolean).join(' · ') || '—'}
            </div>
          </div>
          {tel && (
            <a
              href={`tel:${tel}`}
              className="inline-flex items-center gap-1.5 h-9 px-3.5 rounded-[10px] border border-background-600 text-[12.5px] font-medium text-text-900 hover:bg-background-700"
            >
              <Phone size={14} /> Call
            </a>
          )}
        </div>
        <div className="mt-2 text-[12.5px] text-text-500 flex flex-wrap gap-x-3 gap-y-1">
          <span>
            Registered by {c.registeredByName ?? 'someone'}, {fmtReminderDateTime(c.createdAt)} · {CHANNEL_LABEL[c.reportedVia]}
          </span>
          {c.status === 'RESOLVED' && c.resolvedAt && (
            <span>
              Resolved {fmtReminderDateTime(c.resolvedAt)}
              {c.resolvedByName ? ` by ${c.resolvedByName}` : ''}
            </span>
          )}
        </div>
      </div>

      <Panel title="Timeline" className="mb-4">
        <ol className="m-0 p-0 list-none">
          {c.entries.map((e) => (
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
                  {e.body && <div className="mt-1.5 text-[13.5px] text-text-900 whitespace-pre-wrap break-words">{e.body}</div>}
                  <SavedFiles files={e.attachments} useFile={useGetComplaintFileQuery} />
                </div>
              </div>
            </li>
          ))}
        </ol>
      </Panel>

      <Composer key={c.id} complaint={c} />

      {c.canDelete && (
        <div className="mt-6 flex justify-end">
          <button
            type="button"
            onClick={() => setConfirmDelete(true)}
            className="inline-flex items-center gap-1.5 h-8 px-3 rounded-[9px] text-[12.5px] font-medium hover:bg-background-700"
            style={{ color: 'var(--st-lost-fg)' }}
          >
            <Trash2 size={13} /> Delete complaint
          </button>
        </div>
      )}
      <ConfirmDialog
        isOpen={confirmDelete}
        onClose={() => !removing && setConfirmDelete(false)}
        onConfirm={() => void doDelete()}
        title={`Delete complaint #${c.id}?`}
        message="Only for a complaint registered by mistake. Its notes, photos and voice messages go with it. This cannot be undone."
        confirmText="Delete"
        cancelText="Keep"
        type="danger"
      />
    </div>
  );
}
