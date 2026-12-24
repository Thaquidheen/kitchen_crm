/** Tickets: bugs in the CRM and wishes for new features. Shapes match the server's TicketDtos. */

export type TicketKind = 'BUG' | 'FEATURE';
export type TicketPriority = 'LOW' | 'NORMAL' | 'HIGH';
export type TicketStatus = 'NEW' | 'IN_PROGRESS' | 'TO_VERIFY' | 'REOPENED' | 'CLOSED';
/** RAISED is the description; the others are what a person did. */
export type TicketAction = 'RAISED' | 'NOTE' | 'START' | 'SEND_TO_VERIFY' | 'VERIFY' | 'REOPEN' | 'CLOSE';
/** VERIFIED: who raised it confirmed the fix; CLOSED: the administrator closed it. */
export type ClosedHow = 'VERIFIED' | 'CLOSED';

export interface TicketRow {
  id: number;
  kind: TicketKind;
  title: string;
  priority: TicketPriority;
  status: TicketStatus;
  closedHow?: ClosedHow | null;
  raisedById: number;
  raisedByName?: string | null;
  createdAt: string;
  lastActivityAt: string;
  lastActivityByName?: string | null;
  /** Entries after the description. */
  notes: number;
  /** Something happened after this person last opened it. */
  unread: boolean;
}

export interface TicketList {
  /** The administrator: works on every ticket. */
  admin: boolean;
  /** Sees everyone's tickets (the administrator, or "See all tickets"). */
  all: boolean;
  rows: TicketRow[];
}

export interface TicketAttachment {
  id: number;
  kind: 'IMAGE' | 'AUDIO';
  contentType: string;
  sizeBytes: number;
  seconds?: number | null;
}

export interface TicketEntry {
  id: number;
  action: TicketAction;
  fromStatus?: TicketStatus | null;
  toStatus?: TicketStatus | null;
  body?: string | null;
  authorId: number;
  authorName?: string | null;
  createdAt: string;
  attachments: TicketAttachment[];
}

export interface TicketDetail {
  id: number;
  kind: TicketKind;
  title: string;
  page?: string | null;
  priority: TicketPriority;
  status: TicketStatus;
  closedHow?: ClosedHow | null;
  closedAt?: string | null;
  raisedById: number;
  raisedByName?: string | null;
  createdAt: string;
  lastActivityAt: string;
  /** This person raised it. */
  mine: boolean;
  admin: boolean;
  /** What this person may do now; the server decides. */
  actions: TicketAction[];
  entries: TicketEntry[];
}

export interface TicketFeedItem {
  id: number;
  kind: TicketKind;
  title: string;
  status: TicketStatus;
  lastAction?: TicketAction | null;
  byName?: string | null;
  at: string;
  mine: boolean;
}

export interface TicketFeed {
  count: number;
  items: TicketFeedItem[];
}

/** Screenshots and a voice message going with a ticket or a step. */
export interface TicketFiles {
  images: Blob[];
  audio?: Blob | null;
  audioSeconds?: number | null;
}

export interface RaiseTicketBody extends TicketFiles {
  kind: TicketKind;
  title: string;
  page?: string;
  priority: TicketPriority;
  body?: string;
}

export interface TicketStepBody extends TicketFiles {
  id: number;
  /** Omitted for a plain note. */
  action?: Exclude<TicketAction, 'RAISED' | 'NOTE'>;
  body?: string;
}
