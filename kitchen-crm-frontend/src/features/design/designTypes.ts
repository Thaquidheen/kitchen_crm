/**
 * A customer with Kitchen and Wardrobe has two designs, one per project type, each with its own
 * designer, versions and approval (V175). These helpers say which design a job is and what the
 * customer's designs together allow. Plain functions, tested in designTypes.test.ts.
 */
import { normalizeProjectTypes } from '@/features/customers/projectType';
import type { DesignJob, DesignLibraryRow, DesignProjectType } from './types';
import { quotationGate, type QuotationGate } from './designUi';

/** The designs a customer should have, Kitchen first. A customer with no type set counts as Kitchen. */
export function customerDesignTypes(projectTypes: ReadonlyArray<string> | null | undefined): DesignProjectType[] {
  const list = normalizeProjectTypes(projectTypes);
  return list.length > 0 ? list : ['KITCHEN'];
}

/** Which design this job is. An older server leaves the type out: then it is the customer's first. */
export function designTypeOf(job: Pick<DesignJob, 'projectType' | 'customerProjectTypes'>): DesignProjectType {
  return job.projectType ?? customerDesignTypes(job.customerProjectTypes)[0];
}

/** "Kitchen design" / "Wardrobe design". */
export const designTypeLabel = (t: DesignProjectType): string => (t === 'WARDROBE' ? 'Wardrobe design' : 'Kitchen design');

/** "kitchen" / "wardrobe", for sentences. */
export const designTypeWord = (t: DesignProjectType): string => (t === 'WARDROBE' ? 'wardrobe' : 'kitchen');

/** The Designs page switch: every design, or only kitchen or only wardrobe designs. */
export type DesignTypeSwitch = 'ALL' | DesignProjectType;

export const DESIGN_TYPE_SWITCH: ReadonlyArray<{ value: DesignTypeSwitch; label: string }> = [
  { value: 'ALL', label: 'All designs' },
  { value: 'KITCHEN', label: 'Kitchen' },
  { value: 'WARDROBE', label: 'Wardrobe' },
];

export const inTypeSwitch = (type: DesignProjectType | null | undefined, sw: DesignTypeSwitch): boolean =>
  sw === 'ALL' || (type ?? 'KITCHEN') === sw;

/** The switch as kept in the address (?type=kitchen); anything else is "all". */
export const parseTypeSwitch = (raw: string | null | undefined): DesignTypeSwitch => {
  const t = (raw ?? '').trim().toUpperCase();
  return t === 'KITCHEN' || t === 'WARDROBE' ? t : 'ALL';
};

/**
 * The newest design of each of the customer's types, in the customer's order (null where there is
 * none). A cancelled one counts only when there is nothing else, as on the server.
 */
export function designsByType<J extends Pick<DesignJob, 'id' | 'projectType' | 'customerProjectTypes'> & { status?: string }>(
  jobs: ReadonlyArray<J>,
  projectTypes: ReadonlyArray<string> | null | undefined,
): Array<{ type: DesignProjectType; job: J | null }> {
  const newest = (list: J[]) => (list.length === 0 ? null : list.reduce((a, b) => (b.id > a.id ? b : a)));
  return customerDesignTypes(projectTypes).map((type) => {
    const mine = jobs.filter((j) => designTypeOf(j) === type);
    const job = newest(mine.filter((j) => j.status !== 'CANCELLED')) ?? newest(mine);
    return { type, job };
  });
}

/**
 * What moving a customer to Quotation Stage needs, given each of their designs: READY only when
 * every one is approved (the owner's rule, 2026-12-24). Otherwise the first design that holds it
 * up, and why.
 */
export function quotationGateAll(
  entries: ReadonlyArray<{ type: DesignProjectType; job: Pick<DesignJob, 'status' | 'approvedInForce' | 'designerName'> | null }>,
): { gate: QuotationGate; type: DesignProjectType | null; designerName?: string | null } {
  for (const e of entries) {
    const gate = quotationGate(e.job);
    if (gate !== 'READY') {
      return { gate, type: e.type, designerName: e.job?.designerName };
    }
  }
  return { gate: 'READY', type: null };
}

/** A row of the Customer designs table: one design of one customer (a customer with both has two rows). */
export interface LibraryDesignRow extends DesignLibraryRow {
  projectType: DesignProjectType;
  /** How many designs the customer has (2 = kitchen and wardrobe). */
  designCount: number;
}

/** The Customer designs table, one row per design the customer should have, narrowed by the switch. */
export function libraryDesignRows(rows: ReadonlyArray<DesignLibraryRow>, sw: DesignTypeSwitch): LibraryDesignRow[] {
  const out: LibraryDesignRow[] = [];
  for (const r of rows) {
    const types = customerDesignTypes(r.customerProjectTypes);
    const designs = r.designs ?? (r.design ? [r.design] : []);
    for (const t of types) {
      if (!inTypeSwitch(t, sw)) {continue;}
      const design = designs.find((d) => designTypeOf(d) === t) ?? null;
      out.push({ ...r, projectType: t, designCount: types.length, design });
    }
  }
  return out;
}

/** customerId:type — what identifies one of a customer's designs across versions. */
export const designKey = (customerId: number, type: DesignProjectType) => `${customerId}:${type}`;
