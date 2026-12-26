/**
 * DesignRequirementSheet — the customer's requirement sheet inside a design, read only: the
 * designer works from what staff marked at the client's site, but changing it stays on the
 * customer page. Folded by default so the design's own files and actions stay in reach.
 */
import React, { useState } from 'react';
import { ChevronDown, ChevronRight } from 'lucide-react';
import { usePermissions } from '@/features/permissions/usePermissions';
import { RequirementSheet, SheetTabs } from '@/features/customers/components/RequirementSheet';
import { isSheetEmpty } from '@/features/customers/requirementSheetRules';
import { useGetDesignJobRequirementSheetQuery } from '../designAPI';

const sectionLabel = 'text-[10.5px] font-semibold tracking-[0.08em] uppercase text-text-500';

export const DesignRequirementSheet: React.FC<{ jobId: number }> = ({ jobId }) => {
  const { can, ready } = usePermissions();
  const [open, setOpen] = useState(false);
  // Which of the design's kind of sheets is shown (a customer can have several); null = the first.
  const [sheetKey, setSheetKey] = useState<string | null>(null);
  // Asked only once the permissions are known: the server would refuse it without "See designs".
  const { data: sheet, isLoading: fetching, isError } = useGetDesignJobRequirementSheetQuery({ id: jobId, sheet: sheetKey }, {
    skip: !ready || !can('designs.view'),
    refetchOnMountOrArgChange: true,
    refetchOnFocus: true,
  });

  const isLoading = fetching || !ready;
  // A failed background refresh keeps showing the sheet that was loaded.
  const unavailable = isError && !sheet;
  // Nothing on any of the design's sheets (the tabs tell how many are marked on the others): one
  // empty sheet must not hide the rest.
  const empty = !sheet || (isSheetEmpty(sheet) && !(sheet.sheets ?? []).some((s) => s.needed > 0));
  const summary = isLoading
    ? 'Loading…'
    : unavailable
      ? 'Not available'
      : empty
        ? 'No requirement sheet yet'
        : `${sheet.counts.needed} needed · ${sheet.counts.notNeeded} not needed`;

  return (
    <div>
      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        aria-expanded={open}
        disabled={isLoading || unavailable || empty}
        className="w-full flex items-center gap-2 text-left disabled:cursor-default"
      >
        <span className={sectionLabel}>Requirement sheet</span>
        <span className="text-[12px] text-text-600">· {summary}</span>
        <span className="flex-1" />
        {!isLoading && !unavailable && !empty && (
          <span className="inline-flex items-center gap-1 text-[12.5px] font-medium text-primary-600">
            {open ? 'Hide' : 'Show'}
            {open ? <ChevronDown size={14} /> : <ChevronRight size={14} />}
          </span>
        )}
      </button>
      {/* Refused or missing is said quietly above: the design itself is still worked on. */}
      {open && sheet && !empty && (
        <div className="mt-2">
          <SheetTabs sheets={sheet.sheets ?? []} active={sheet.sheetKey} onPick={setSheetKey} />
          <RequirementSheet sheet={sheet} readOnly />
        </div>
      )}
    </div>
  );
};

export default DesignRequirementSheet;
