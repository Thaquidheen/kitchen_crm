/** Service: customer complaints after sales, registered by staff when the customer calls. */
import type { TicketAttachment, TicketFiles } from '@/features/tickets/types';

export type ComplaintStatus = 'OPEN' | 'IN_PROGRESS' | 'RESOLVED';
export type ComplaintAction = 'REGISTERED' | 'NOTE' | 'START' | 'RESOLVE' | 'REOPEN';
export type ComplaintCategory =
  | 'HARDWARE'
  | 'SHUTTER'
  | 'COUNTERTOP'
  | 'APPLIANCE'
  | 'WATER'
  | 'ELECTRICAL'
  | 'FINISH'
  | 'OTHER';
export type ComplaintChannel = 'PHONE' | 'WHATSAPP' | 'VISIT' | 'OTHER';
export type ComplaintProjectType = 'KITCHEN' | 'WARDROBE';

export interface ComplaintRow {
  id: number;
  customerId: number;
  customerName: string | null;
  customerPhone: string | null;
  customerPlace: string | null;
  projectType: ComplaintProjectType | null;
  category: ComplaintCategory;
  title: string;
  reportedVia: ComplaintChannel;
  status: ComplaintStatus;
  registeredByName: string | null;
  createdAt: string;
  lastActivityAt: string;
  lastActivityByName: string | null;
  resolvedAt: string | null;
  notes: number;
}

export interface ComplaintList {
  rows: ComplaintRow[];
  open: number;
  inProgress: number;
  resolved: number;
  canEdit: boolean;
}

export interface ComplaintEntry {
  id: number;
  action: ComplaintAction;
  fromStatus: ComplaintStatus | null;
  toStatus: ComplaintStatus | null;
  body: string | null;
  authorId: number;
  authorName: string | null;
  createdAt: string;
  attachments: TicketAttachment[];
}

export interface ComplaintDetail {
  id: number;
  customerId: number;
  customerName: string | null;
  customerPhone: string | null;
  customerPlace: string | null;
  customerProjectTypes: ComplaintProjectType[];
  projectType: ComplaintProjectType | null;
  category: ComplaintCategory;
  title: string;
  reportedVia: ComplaintChannel;
  status: ComplaintStatus;
  registeredById: number;
  registeredByName: string | null;
  createdAt: string;
  lastActivityAt: string;
  resolvedAt: string | null;
  resolvedByName: string | null;
  canEdit: boolean;
  canDelete: boolean;
  actions: ComplaintAction[];
  entries: ComplaintEntry[];
}

export interface RegisterComplaintBody extends TicketFiles {
  customerId: number;
  projectType?: ComplaintProjectType | null;
  category: ComplaintCategory;
  title: string;
  reportedVia: ComplaintChannel;
  body?: string;
}

export interface ComplaintStepBody extends TicketFiles {
  id: number;
  action?: Exclude<ComplaintAction, 'REGISTERED' | 'NOTE'>;
  body?: string;
}

export interface EditComplaintBody {
  id: number;
  title?: string;
  category?: ComplaintCategory;
  projectType?: ComplaintProjectType | '';
  reportedVia?: ComplaintChannel;
}
