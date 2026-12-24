/** Words and colours for tickets, kept apart from the screens so they can be tested. */
import type { TicketAction, TicketEntry, TicketKind, TicketPriority, TicketRow, TicketStatus } from './types';

export const KIND_LABEL: Record<TicketKind, string> = { BUG: 'Bug', FEATURE: 'New feature' };

export const PRIORITY_LABEL: Record<TicketPriority, string> = { LOW: 'Low', NORMAL: 'Normal', HIGH: 'High' };

export const STATUS_LABEL: Record<TicketStatus, string> = {
  NEW: 'New',
  IN_PROGRESS: 'In progress',
  TO_VERIFY: 'To verify',
  REOPENED: 'Reopened',
  CLOSED: 'Closed',
};

/** The house --st-* colour token for each status and kind. */
export const STATUS_ST: Record<TicketStatus, string> = {
  NEW: 'lead',
  IN_PROGRESS: 'design',
  TO_VERIFY: 'nego',
  REOPENED: 'lost',
  CLOSED: 'confirmed',
};
export const KIND_ST: Record<TicketKind, string> = { BUG: 'lost', FEATURE: 'quote' };

/** The button for each step, as the person sees it. */
export const ACTION_BUTTON: Record<Exclude<TicketAction, 'RAISED' | 'NOTE'>, string> = {
  START: 'Start work',
  SEND_TO_VERIFY: 'Send to verify',
  VERIFY: 'Fixed, close it',
  REOPEN: 'Not fixed, reopen',
  CLOSE: 'Close',
};

/** What a timeline line says happened. */
export const entryText = (e: Pick<TicketEntry, 'action'>): string => {
  switch (e.action) {
    case 'RAISED':
      return 'raised the ticket';
    case 'NOTE':
      return 'added a note';
    case 'START':
      return 'started work';
    case 'SEND_TO_VERIFY':
      return 'sent it to be verified';
    case 'VERIFY':
      return 'confirmed it is fixed';
    case 'REOPEN':
      return 'reopened it';
    case 'CLOSE':
      return 'closed it';
    default:
      return 'updated it';
  }
};

/** The bell's line for a ticket with news. */
export const feedText = (action: TicketAction | null | undefined, by: string | null | undefined): string => {
  const who = by || 'Someone';
  switch (action) {
    case 'RAISED':
      return `${who} raised a new ticket`;
    case 'SEND_TO_VERIFY':
      return `${who} asks you to verify the fix`;
    case 'VERIFY':
      return `${who} confirmed the fix`;
    case 'REOPEN':
      return `${who} says it is not fixed`;
    case 'START':
      return `${who} started work on it`;
    case 'CLOSE':
      return `${who} closed it`;
    default:
      return `${who} added a note`;
  }
};

export type ListFilter = 'OPEN' | 'TO_VERIFY' | 'CLOSED' | 'ALL';

export const isOpen = (s: TicketStatus) => s !== 'CLOSED';

/** Rows for a chip, a kind and a search text. */
export const filterRows = (rows: TicketRow[], show: ListFilter, kind: TicketKind | '', search: string): TicketRow[] => {
  const q = search.trim().toLowerCase();
  return rows.filter((r) => {
    if (show === 'OPEN' && !isOpen(r.status)) {return false;}
    if (show === 'TO_VERIFY' && r.status !== 'TO_VERIFY') {return false;}
    if (show === 'CLOSED' && r.status !== 'CLOSED') {return false;}
    if (kind && r.kind !== kind) {return false;}
    if (q && !r.title.toLowerCase().includes(q) && !`#${r.id}`.includes(q) && !(r.raisedByName ?? '').toLowerCase().includes(q)) {
      return false;
    }
    return true;
  });
};

/** Counted as the server counts: by characters a person sees. */
export const textLength = (text: string): number => Array.from(text.trim()).length;

export const TITLE_MAX = 160;
export const PAGE_MAX = 120;
export const BODY_MAX = 5000;
export const IMAGES_MAX = 6;
/** Five minutes keeps a voice message under the server's 5 MB on every phone. */
export const VOICE_MAX_SECONDS = 300;

/** "1:05" for 65 seconds. */
export const clock = (seconds: number): string => {
  const s = Math.max(0, Math.round(seconds));
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
};
