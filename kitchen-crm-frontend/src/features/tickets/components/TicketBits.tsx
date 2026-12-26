/** Small pieces shared by the Tickets screens: status and kind pills, and saved screenshots and voice messages. */
import { useEffect, useRef, useState } from 'react';
import { Bug, Lightbulb, X } from 'lucide-react';
import { useGetTicketFileQuery } from '../ticketsAPI';
import { clock, KIND_LABEL, KIND_ST, STATUS_LABEL, STATUS_ST } from '../ticketRules';
import type { ClosedHow, TicketAttachment, TicketKind, TicketStatus } from '../types';

const pill = 'inline-flex items-center gap-1 h-[22px] px-2 rounded-full text-[11.5px] font-semibold whitespace-nowrap';

export function StatusPill({ status, closedHow }: { status: TicketStatus; closedHow?: ClosedHow | null }) {
  const st = STATUS_ST[status];
  const label = status === 'CLOSED' && closedHow === 'VERIFIED' ? 'Closed · verified' : STATUS_LABEL[status];
  return (
    <span className={pill} style={{ background: `var(--st-${st}-bg)`, color: `var(--st-${st}-fg)` }}>
      {label}
    </span>
  );
}

export function KindPill({ kind }: { kind: TicketKind }) {
  const st = KIND_ST[kind];
  return (
    <span className={pill} style={{ background: `var(--st-${st}-bg)`, color: `var(--st-${st}-fg)` }}>
      {kind === 'BUG' ? <Bug size={12} /> : <Lightbulb size={12} />}
      {KIND_LABEL[kind]}
    </span>
  );
}

/** A saved screenshot: a thumbnail that opens full size. */
/** How a saved file is fetched: the tickets' own address unless a page passes another (Service). */
export type UseSavedFile = (id: number) => { data?: string; isError: boolean };

function SavedImage({ file, index, useFile }: { file: TicketAttachment; index: number; useFile: UseSavedFile }) {
  const { data, isError } = useFile(file.id);
  const [open, setOpen] = useState(false);
  const opener = useRef<HTMLButtonElement>(null);
  const closer = useRef<HTMLButtonElement>(null);
  useEffect(() => {
    if (!open) {return undefined;}
    // Keyboard focus goes to the viewer's close button, and back to the thumbnail after.
    const back = opener.current;
    closer.current?.focus();
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {setOpen(false);}
    };
    window.addEventListener('keydown', onKey);
    return () => {
      window.removeEventListener('keydown', onKey);
      back?.focus();
    };
  }, [open]);
  return (
    <>
      <button
        ref={opener}
        type="button"
        onClick={() => data && setOpen(true)}
        className="w-[96px] h-[96px] rounded-[10px] overflow-hidden border border-background-600 bg-background-900 flex items-center justify-center"
        aria-label={`Open screenshot ${index + 1}`}
      >
        {data ? (
          <img src={data} alt={`Screenshot ${index + 1}`} className="w-full h-full object-cover" />
        ) : (
          <span className="text-[11px] text-text-500">{isError ? 'Not available' : 'Loading…'}</span>
        )}
      </button>
      {open && data && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label={`Screenshot ${index + 1}`}
          className="fixed inset-0 z-[80] flex items-center justify-center p-3"
          style={{ background: 'rgba(0,0,0,0.85)' }}
          onClick={() => setOpen(false)}
        >
          <img src={data} alt={`Screenshot ${index + 1}`} className="max-w-full max-h-full object-contain rounded-[8px]" />
          <button
            ref={closer}
            type="button"
            onClick={() => setOpen(false)}
            className="absolute top-3 right-3 w-[38px] h-[38px] rounded-full flex items-center justify-center"
            style={{ background: 'rgba(255,255,255,0.15)', color: '#fff' }}
            aria-label="Close"
          >
            <X size={18} />
          </button>
        </div>
      )}
    </>
  );
}

/**
 * A saved voice message. The player gets a blob address made from the fetched file: Safari on an
 * iPhone does not play or seek long data: addresses reliably. Freed when it leaves the screen.
 */
function SavedVoice({ file, useFile }: { file: TicketAttachment; useFile: UseSavedFile }) {
  const { data, isError } = useFile(file.id);
  const [url, setUrl] = useState<string | null>(null);
  useEffect(() => {
    if (!data) {return undefined;}
    let made: string | null = null;
    let alive = true;
    void fetch(data)
      .then((r) => r.blob())
      .then((b) => {
        if (!alive) {return;}
        made = URL.createObjectURL(b);
        setUrl(made);
      })
      .catch(() => {
        if (alive) {setUrl(data);}
      });
    return () => {
      alive = false;
      if (made) {URL.revokeObjectURL(made);}
    };
  }, [data]);
  return (
    <div className="flex items-center gap-2 max-w-full">
      {url ? (
        <audio controls src={url} preload="metadata" className="h-[36px] min-w-0 flex-1 max-w-[320px]" />
      ) : (
        <span className="text-[12px] text-text-500">{isError ? 'Voice message not available' : 'Loading voice message…'}</span>
      )}
      {file.seconds !== null && file.seconds !== undefined && <span className="text-[11.5px] text-text-500 tabular-nums shrink-0">{clock(file.seconds)}</span>}
    </div>
  );
}

export function SavedFiles({ files, useFile = useGetTicketFileQuery }: { files: TicketAttachment[]; useFile?: UseSavedFile }) {
  if (files.length === 0) {return null;}
  const images = files.filter((f) => f.kind === 'IMAGE');
  const voices = files.filter((f) => f.kind === 'AUDIO');
  return (
    <div className="space-y-2 mt-2">
      {images.length > 0 && (
        <div className="flex flex-wrap gap-2">
          {images.map((f, i) => (
            <SavedImage key={f.id} file={f} index={i} useFile={useFile} />
          ))}
        </div>
      )}
      {voices.map((f) => (
        <SavedVoice key={f.id} file={f} useFile={useFile} />
      ))}
    </div>
  );
}
