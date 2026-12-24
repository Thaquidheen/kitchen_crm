/** Raise a ticket: a bug in the CRM or a new feature, described in words, screenshots or a voice message. */
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import toast from 'react-hot-toast';
import { ArrowLeft, Bug, Lightbulb } from 'lucide-react';
import { ticketError, useRaiseTicketMutation } from '@/features/tickets/ticketsAPI';
import { BODY_MAX, PAGE_MAX, PRIORITY_LABEL, textLength, TITLE_MAX } from '@/features/tickets/ticketRules';
import { TicketFilesInput } from '@/features/tickets/components/TicketFilesInput';
import { useTicketFiles } from '@/features/tickets/components/useTicketFiles';
import type { TicketKind, TicketPriority } from '@/features/tickets/types';
import { FIELD, Panel } from '@/features/attendance/components/MonthSwitcher';
import { getTicketRoute, ROUTES } from '@/routes/routes.config';

const choice = (active: boolean): React.CSSProperties =>
  active
    ? {
        borderColor: 'var(--color-primary-600)',
        background: 'color-mix(in oklab, var(--color-primary-600) 16%, transparent)',
        color: 'var(--color-text-900)',
      }
    : { borderColor: 'var(--color-background-600)', background: 'var(--color-background-900)', color: 'var(--color-text-700)' };

const LABEL = 'block text-[12.5px] font-medium text-text-700 mb-1.5';

export default function NewTicketPage() {
  const navigate = useNavigate();
  const [raise, { isLoading: saving }] = useRaiseTicketMutation();
  const [kind, setKind] = useState<TicketKind | null>(null);
  const [title, setTitle] = useState('');
  const [page, setPage] = useState('');
  const [priority, setPriority] = useState<TicketPriority>('NORMAL');
  const [body, setBody] = useState('');
  const files = useTicketFiles();
  const [tried, setTried] = useState(false);

  const titleLen = textLength(title);
  const bodyLen = textLength(body);
  const problems = {
    kind: !kind ? 'Choose bug or new feature' : null,
    title: titleLen === 0 ? 'Give it a short title' : titleLen > TITLE_MAX ? `Keep the title within ${TITLE_MAX} characters` : null,
    page: textLength(page) > PAGE_MAX ? `Keep this within ${PAGE_MAX} characters` : null,
    body:
      bodyLen > BODY_MAX
        ? `Keep the text within ${BODY_MAX} characters`
        : bodyLen === 0 && !files.hasAny
          ? 'Describe it: write it, add a screenshot or record a voice message'
          : null,
  };
  const ok = !problems.kind && !problems.title && !problems.page && !problems.body;
  const busy = saving || files.busy || files.voice.recording;

  const submit = async () => {
    setTried(true);
    if (!ok || !kind || busy) {return;}
    try {
      const t = await raise({
        kind,
        title: title.trim(),
        page: page.trim() || undefined,
        priority,
        body: body.trim() || undefined,
        ...files.payload(),
      }).unwrap();
      toast.success(`Ticket #${t.id} raised`);
      files.reset();
      navigate(getTicketRoute(t.id), { replace: true });
    } catch (e) {
      toast.error(ticketError(e, 'Could not raise the ticket'));
    }
  };

  const err = (m: string | null) =>
    tried && m ? (
      <div className="mt-1 text-[12px]" style={{ color: 'var(--color-error)' }}>
        {m}
      </div>
    ) : null;

  return (
    <div className="w-full max-w-[760px]">
      <button
        type="button"
        onClick={() => navigate(ROUTES.TICKETS)}
        className="mb-3 inline-flex items-center gap-1.5 text-[12.5px] text-text-700 hover:text-text-900"
      >
        <ArrowLeft size={15} />
        Tickets
      </button>
      <div className="mb-[18px]">
        <h1 className="m-0 text-[22px] font-[650] tracking-[-0.01em] text-text-900">New ticket</h1>
        <p className="mt-[5px] mb-0 text-[13px] text-text-700">
          Something not working in the CRM, or an idea to make it better? Tell the administrator here.
        </p>
      </div>

      <Panel>
        <div className="p-4 space-y-4" onPaste={files.onPaste}>
          <div>
            <span className={LABEL} id="ticket-kind-label">
              What is it?
            </span>
            <div className="grid grid-cols-2 gap-2 max-w-[420px]" role="radiogroup" aria-labelledby="ticket-kind-label">
              {(
                [
                  { k: 'BUG', label: 'A bug', hint: 'Something is wrong', icon: <Bug size={16} /> },
                  { k: 'FEATURE', label: 'New feature', hint: 'An idea or a wish', icon: <Lightbulb size={16} /> },
                ] as const
              ).map((o) => (
                <button
                  key={o.k}
                  type="button"
                  role="radio"
                  aria-checked={kind === o.k}
                  onClick={() => setKind(o.k)}
                  className="flex items-start gap-2 p-3 rounded-[11px] border text-left transition-colors"
                  style={choice(kind === o.k)}
                >
                  <span className="mt-[1px]">{o.icon}</span>
                  <span>
                    <span className="block text-[13px] font-semibold">{o.label}</span>
                    <span className="block text-[11.5px] text-text-500">{o.hint}</span>
                  </span>
                </button>
              ))}
            </div>
            {err(problems.kind)}
          </div>

          <div>
            <label htmlFor="ticket-title" className={LABEL}>
              Title
            </label>
            <input
              id="ticket-title"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder={kind === 'FEATURE' ? 'e.g. Send the quotation PDF on WhatsApp' : 'e.g. Saving a quotation shows an error'}
              className={`${FIELD} w-full`}
              maxLength={TITLE_MAX * 2}
            />
            {err(problems.title)}
          </div>

          <div>
            <label htmlFor="ticket-page" className={LABEL}>
              Where in the CRM? <span className="font-normal text-text-500">(optional)</span>
            </label>
            <input
              id="ticket-page"
              value={page}
              onChange={(e) => setPage(e.target.value)}
              placeholder="e.g. Customers → customer page → Finance"
              className={`${FIELD} w-full`}
              maxLength={PAGE_MAX * 2}
            />
            {err(problems.page)}
          </div>

          <div>
            <span className={LABEL} id="ticket-priority-label">
              How urgent?
            </span>
            <div className="flex flex-wrap gap-2" role="radiogroup" aria-labelledby="ticket-priority-label">
              {(['LOW', 'NORMAL', 'HIGH'] as const).map((p) => (
                <button
                  key={p}
                  type="button"
                  role="radio"
                  aria-checked={priority === p}
                  onClick={() => setPriority(p)}
                  className="h-[34px] px-3.5 rounded-[10px] border text-[12.5px] font-medium transition-colors"
                  style={choice(priority === p)}
                >
                  {PRIORITY_LABEL[p]}
                </button>
              ))}
            </div>
          </div>

          <div>
            <label htmlFor="ticket-body" className={LABEL}>
              {kind === 'FEATURE' ? 'Describe the idea' : 'What happened?'}
            </label>
            <textarea
              id="ticket-body"
              value={body}
              onChange={(e) => setBody(e.target.value)}
              rows={6}
              placeholder={
                kind === 'FEATURE'
                  ? 'What should the CRM do, and why would it help?'
                  : 'What did you do, what did you expect, and what happened instead?'
              }
              aria-describedby="ticket-body-count"
              className="w-full min-h-[130px] px-3 py-2.5 rounded-[10px] border border-background-600 bg-background-900 text-text-900 text-[13.5px] leading-relaxed outline-none focus:border-primary-600 transition-colors resize-y"
            />
            <div
              id="ticket-body-count"
              className="mt-1 text-right text-[11.5px] tabular-nums"
              style={{ color: bodyLen > BODY_MAX ? 'var(--color-error)' : 'var(--color-text-500)' }}
            >
              {bodyLen} / {BODY_MAX}
            </div>
            {err(problems.body)}
          </div>

          <div>
            <span className={LABEL}>Screenshots and voice message</span>
            <TicketFilesInput files={files} disabled={saving} />
          </div>

          <div className="flex flex-wrap items-center gap-2 pt-1">
            <button
              type="button"
              onClick={() => void submit()}
              disabled={busy}
              className="btn-raised-accent inline-flex items-center h-[38px] px-5 rounded-[11px] text-[13px] font-semibold disabled:opacity-50"
            >
              {saving ? 'Sending…' : 'Raise ticket'}
            </button>
            <button
              type="button"
              onClick={() => navigate(ROUTES.TICKETS)}
              disabled={saving}
              className="h-[38px] px-4 rounded-[11px] border border-background-600 text-[13px] font-medium text-text-700 hover:bg-background-700"
            >
              Cancel
            </button>
            {files.voice.recording && <span className="text-[12px] text-text-500">Stop the recording first.</span>}
          </div>
        </div>
      </Panel>
    </div>
  );
}
