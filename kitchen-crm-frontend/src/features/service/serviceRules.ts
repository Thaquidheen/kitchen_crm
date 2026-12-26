/** Words and small rules of the Service screens (the server decides what may happen). */
import type { ComplaintAction, ComplaintCategory, ComplaintChannel, ComplaintEntry, ComplaintStatus } from './types';

export const STATUS_LABEL: Record<ComplaintStatus, string> = {
  OPEN: 'Open',
  IN_PROGRESS: 'In progress',
  RESOLVED: 'Resolved',
};

/** The status colours (the app's --st-* pairs). */
export const STATUS_ST: Record<ComplaintStatus, string> = {
  OPEN: 'lost',
  IN_PROGRESS: 'nego',
  RESOLVED: 'confirmed',
};

/** In the order the form offers them. */
export const CATEGORIES: ComplaintCategory[] = [
  'HARDWARE',
  'SHUTTER',
  'COUNTERTOP',
  'APPLIANCE',
  'WATER',
  'ELECTRICAL',
  'FINISH',
  'OTHER',
];

export const CATEGORY_LABEL: Record<ComplaintCategory, string> = {
  HARDWARE: 'Hinges, channels & handles',
  SHUTTER: 'Doors & shutters',
  COUNTERTOP: 'Countertop / quartz',
  APPLIANCE: 'Appliance',
  WATER: 'Water damage / swelling',
  ELECTRICAL: 'Lights & electrical',
  FINISH: 'Finish, colour & scratches',
  OTHER: 'Other',
};

export const CHANNELS: ComplaintChannel[] = ['PHONE', 'WHATSAPP', 'VISIT', 'OTHER'];

export const CHANNEL_LABEL: Record<ComplaintChannel, string> = {
  PHONE: 'Phone call',
  WHATSAPP: 'WhatsApp',
  VISIT: 'On a visit',
  OTHER: 'Other',
};

export const ACTION_BUTTON: Record<'START' | 'RESOLVE' | 'REOPEN', string> = {
  START: 'Start work',
  RESOLVE: 'Mark resolved',
  REOPEN: 'Reopen',
};

export const TITLE_MAX = 160;

/** What a timeline line says the person did. */
export const entryText = (e: Pick<ComplaintEntry, 'action'>): string => {
  switch (e.action) {
    case 'REGISTERED':
      return 'registered the complaint';
    case 'START':
      return 'started work';
    case 'RESOLVE':
      return 'marked it resolved';
    case 'REOPEN':
      return 'reopened it';
    default:
      return 'added a note';
  }
};

/** The step to make stand out: the one the complaint is waiting for. */
export const mainStep = (actions: ComplaintAction[]): 'START' | 'RESOLVE' | 'REOPEN' | null =>
  actions.includes('START') ? 'START' : actions.includes('RESOLVE') ? 'RESOLVE' : actions.includes('REOPEN') ? 'REOPEN' : null;

/** A note or reopening needs something said; starting and resolving do not. */
export const needsSomething = (action: ComplaintAction): boolean => action === 'NOTE' || action === 'REOPEN';

/**
 * A phone number fit for a tel: link (digits and a leading +), or null when there is none. The
 * contact field is free text: with two numbers ("98470 12345 / 94470 54321") the first one is called.
 */
export const telOf = (phone: string | null | undefined): string | null => {
  for (const part of (phone ?? '').split(/[/,;|]|\bor\b/i)) {
    const t = part.replace(/[^\d+]/g, '').replace(/(?!^)\+/g, '');
    if (t.replace(/\D/g, '').length >= 6) {
      return t;
    }
  }
  return null;
};

/** Search the list as staff type: customer name, phone, place, what is wrong, or the number. */
export const matches = (
  row: { id: number; customerName: string | null; customerPhone: string | null; customerPlace: string | null; title: string },
  query: string,
): boolean => {
  const q = query.trim().toLowerCase();
  if (!q) {
    return true;
  }
  const digits = q.replace(/\D/g, '');
  if (q.replace(/^#/, '') === String(row.id)) {
    return true;
  }
  const hay = [row.customerName, row.customerPlace, row.title].filter(Boolean).join(' ').toLowerCase();
  if (hay.includes(q)) {
    return true;
  }
  return digits.length >= 3 && (row.customerPhone ?? '').replace(/\D/g, '').includes(digits);
};
