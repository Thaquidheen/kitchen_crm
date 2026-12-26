/**
 * DesignLibrary — admin table of every customer at Quotation Stage or later with the design they
 * are being quoted on: which version, made here or uploaded, and the PDF. Customers whose design
 * was never saved show as "Not uploaded" so it can be added; an approved design can be sent back
 * for a redesign from here. Finished designs that belong to no such customer (cancelled, or the
 * customer is in another stage) sit under their own filter, so no design is unreachable.
 * The search finds a customer by name or place; "More Filters" narrows by stage, design and who
 * made it, within the quick filter chosen.
 *
 * The table scrolls inside its card with the header pinned: the page itself stays one screen tall.
 */
import { ProjectTypeTags } from '@/features/customers/components/ProjectTypeTags';
import { normalizeProjectTypes } from '@/features/customers/projectType';
import React, { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { RotateCcw, Upload } from 'lucide-react';
import { STATUS_PILL } from '@/features/customers/components/CustomerList';
import { usePermissions } from '@/features/permissions/usePermissions';
import { useGetDesignLibraryQuery } from '../designAPI';
import { fileKindLabel } from '../designFiles';
import {
  NO_LIBRARY_FILTER,
  designStateOptions,
  isLibraryFiltered,
  libraryPanelCount,
  libraryRowMatches,
  madeByOptions,
  normalizeText,
  stageOptions,
  type DesignStateKey,
  type LibraryFilter,
} from '../designFilters';
import { DESIGN_STATUS, DesignStatusPill, FileKindIcon, ORIGIN_LABEL, fileLinkProps, isApprovedDesign, versionLabel } from '../designUi';
import { FilterSelect, FilterSummary, FiltersToggle, NoMatch, SearchBox, type ActiveFilter } from './DesignFilterControls';
import { RedesignModal } from './RedesignModal';
import { UploadDesignModal, type UploadDesignTarget } from './UploadDesignModal';
import type { DesignJob, DesignProjectType } from '../types';
import { designTypeOf, inTypeSwitch, libraryDesignRows, type DesignTypeSwitch } from '../designTypes';

interface Props {
  onOpen: (jobId: number) => void;
  /** Closed designs whose customer is not in the library (cancelled, or back in an earlier stage). */
  otherFinished: DesignJob[];
  /** Requesting a redesign is the admin's call; Admin staff see the table without it. */
  canRedesign: boolean;
  /** Kitchen / Wardrobe from the page: a customer with both has a row for each design. */
  typeSwitch?: DesignTypeSwitch;
}

type Filter = 'ALL' | 'MISSING' | 'OTHER';

/** One table line: a library customer (design may be missing) or a finished design from elsewhere. */
interface Row {
  key: string;
  customerId: number;
  customerName: string;
  customerProjectTypes?: string[] | null;
  customerPlace?: string | null;
  customerStatus?: string | null;
  /** Which of the customer's designs this row is. */
  projectType: DesignProjectType;
  design: DesignJob | null;
}

const th = 'sticky top-0 z-10 bg-background-700 px-3 py-2 text-left text-[10.5px] font-semibold tracking-[0.07em] uppercase text-text-500 whitespace-nowrap';
const td = 'px-3 py-2 align-middle';
const ghostBtn =
  'inline-flex items-center gap-1.5 h-7 px-2 rounded-[8px] border border-background-600 bg-background-900 text-[12px] font-medium text-text-900 hover:bg-background-700 whitespace-nowrap';

const fmtDate = (iso?: string | null) =>
  iso ? new Date(iso).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' }) : '—';

/** Customer stages in pipeline order, as the stage pills name them. */
const STAGE_ORDER = Object.keys(STATUS_PILL);
const stageLabel = (s: string) => STATUS_PILL[s]?.label ?? s;
const designStateLabel = (k: DesignStateKey) => (k === 'NONE' ? 'Not uploaded' : DESIGN_STATUS[k]?.label ?? k);

const StagePill: React.FC<{ status?: string | null }> = ({ status }) => {
  if (!status) {return <span className="text-[12px] text-text-500">—</span>;}
  const meta = STATUS_PILL[status] ?? { st: 'draft', label: status };
  return (
    <span
      className="inline-flex items-center px-2 py-[2px] rounded-full text-[11px] font-semibold whitespace-nowrap"
      style={{ background: `var(--st-${meta.st}-bg)`, color: `var(--st-${meta.st}-fg)` }}
    >
      {meta.label}
    </span>
  );
};

export const DesignLibrary: React.FC<Props> = ({ onOpen, otherFinished, canRedesign, typeSwitch = 'ALL' }) => {
  const { data: library = [], isLoading } = useGetDesignLibraryQuery(undefined, {
    pollingInterval: 60000,
    refetchOnFocus: true,
    refetchOnMountOrArgChange: true,
  });
  const [filter, setFilter] = useState<Filter>('ALL');
  const [narrow, setNarrow] = useState<LibraryFilter>(NO_LIBRARY_FILTER);
  const [filtersOpen, setFiltersOpen] = useState(false);
  const [uploadFor, setUploadFor] = useState<UploadDesignTarget | null>(null);
  const [redesign, setRedesign] = useState<DesignJob | null>(null);
  // Saving a missing design is uploading a customer's design: the Customers permission decides it.
  const { can } = usePermissions();
  const canUploadDesign = can('customers.upload_design');

  // One row per design: a customer with Kitchen and Wardrobe has two (the switch may keep one).
  const libraryRows: Row[] = useMemo(
    () =>
      libraryDesignRows(library, typeSwitch).map((r) => ({
        key: `c${r.customerId}:${r.projectType}`,
        customerId: r.customerId,
        customerName: r.customerName,
        customerProjectTypes: r.customerProjectTypes,
        customerPlace: r.customerPlace,
        customerStatus: r.customerStatus,
        projectType: r.projectType,
        design: r.design,
      })),
    [library, typeSwitch],
  );
  const otherRows: Row[] = useMemo(
    () =>
      otherFinished
        .filter((j) => inTypeSwitch(designTypeOf(j), typeSwitch))
        .map((j) => ({
        key: `j${j.id}`,
        customerId: j.customerId,
        customerName: j.customerName,
        customerProjectTypes: j.customerProjectTypes,
        customerPlace: j.customerPlace,
        customerStatus: j.customerStatus,
        projectType: designTypeOf(j),
        design: j,
      })),
    [otherFinished, typeSwitch],
  );
  const missing = useMemo(() => libraryRows.filter((r) => !r.design).length, [libraryRows]);

  // The quick filter picks the rows; the search and "More Filters" narrow them down.
  const baseRows = useMemo(
    () => (filter === 'OTHER' ? otherRows : filter === 'MISSING' ? libraryRows.filter((r) => !r.design) : libraryRows),
    [filter, libraryRows, otherRows],
  );
  const allRows = useMemo(() => [...libraryRows, ...otherRows], [libraryRows, otherRows]);
  const filtering = isLibraryFiltered(narrow);
  const rows = useMemo(
    () => (filtering ? baseRows.filter((r) => libraryRowMatches(r, narrow)) : baseRows),
    [filtering, baseRows, narrow],
  );
  const stages = useMemo(() => stageOptions(baseRows, STAGE_ORDER, narrow.stage), [baseRows, narrow.stage]);
  const designStates = useMemo(() => designStateOptions(baseRows, narrow.design), [baseRows, narrow.design]);
  const makers = useMemo(() => madeByOptions(baseRows, narrow.madeBy, allRows), [baseRows, narrow.madeBy, allRows]);

  const set = (patch: Partial<LibraryFilter>) => setNarrow((prev) => ({ ...prev, ...patch }));
  const clearFilters = () => setNarrow(NO_LIBRARY_FILTER);
  const active: ActiveFilter[] = [];
  if (normalizeText(narrow.search)) {
    active.push({ key: 'search', label: `“${narrow.search.trim()}”`, onRemove: () => set({ search: '' }) });
  }
  if (narrow.stage) {
    active.push({ key: 'stage', label: `Stage: ${stageLabel(narrow.stage)}`, onRemove: () => set({ stage: '' }) });
  }
  if (narrow.design) {
    active.push({ key: 'design', label: `Design: ${designStateLabel(narrow.design)}`, onRemove: () => set({ design: '' }) });
  }
  if (narrow.madeBy) {
    const who = makers.find((m) => m.value === narrow.madeBy)?.label ?? narrow.madeBy;
    active.push({ key: 'madeBy', label: `Made by: ${who}`, onRemove: () => set({ madeBy: '' }) });
  }

  const chip = (key: Filter, label: string, count: number) => {
    const active = filter === key;
    return (
      <button
        type="button"
        onClick={() => setFilter(key)}
        aria-pressed={active}
        className={`inline-flex items-center gap-1.5 h-8 px-3 rounded-[9px] border text-[12.5px] whitespace-nowrap transition-colors ${
          active ? 'font-semibold text-text-900' : 'font-medium text-text-700 hover:text-text-900'
        }`}
        style={
          active
            ? {
                borderColor: 'var(--color-primary-600)',
                background: 'color-mix(in oklab, var(--color-primary-600) 14%, transparent)',
              }
            : { borderColor: 'var(--color-background-600)', background: 'var(--color-background-900)' }
        }
      >
        {label}
        <span className="tabular-nums text-text-600">{count}</span>
      </button>
    );
  };

  return (
    <div className="bg-background-800 border border-background-600 rounded-[14px] flex flex-col min-h-0 lg:max-h-[calc(100dvh-196px)]">
      {/* Toolbar */}
      <div className="flex items-center gap-2 flex-wrap px-3.5 py-2.5 border-b border-background-600">
        {chip('ALL', 'Quotation Stage and later', libraryRows.length)}
        {chip('MISSING', 'Design not uploaded', missing)}
        {otherRows.length > 0 && chip('OTHER', 'Other finished', otherRows.length)}
        <span className="flex-1" />
        <SearchBox
          value={narrow.search}
          onChange={(search) => set({ search })}
          placeholder="Search customer or place"
          className="flex-1 min-w-[160px] sm:flex-none sm:w-[230px]"
        />
        <FiltersToggle open={filtersOpen} count={libraryPanelCount(narrow)} onToggle={() => setFiltersOpen((o) => !o)} />
      </div>

      {/* More Filters: they apply as they are chosen, within the quick filter above */}
      {filtersOpen && (
        <div className="flex flex-wrap items-end gap-2.5 px-3.5 py-2.5 border-b border-background-600">
          <FilterSelect
            label="Stage"
            value={narrow.stage}
            onChange={(stage) => set({ stage })}
            allLabel="All stages"
            options={stages.map((s) => ({ value: s, label: stageLabel(s) }))}
          />
          <FilterSelect
            label="Design"
            value={narrow.design}
            onChange={(design) => set({ design: design as DesignStateKey | '' })}
            allLabel="Any design"
            options={designStates.map((k) => ({ value: k, label: designStateLabel(k) }))}
          />
          <FilterSelect
            label="Made by"
            value={narrow.madeBy}
            onChange={(madeBy) => set({ madeBy })}
            allLabel="Anyone"
            options={makers}
          />
        </div>
      )}

      {filtering && (
        <div className="px-3.5 py-2 border-b border-background-600">
          <FilterSummary shown={rows.length} total={baseRows.length} noun="customers" active={active} onClear={clearFilters} />
        </div>
      )}

      {/* Table: scrolls in place, header pinned */}
      <div className="flex-1 min-h-0 overflow-auto">
        {isLoading ? (
          <div className="p-6 animate-pulse">
            <div className="h-5 w-1/3 bg-background-700 rounded mb-3" />
            <div className="h-24 bg-background-700 rounded" />
          </div>
        ) : rows.length === 0 && filtering && baseRows.length > 0 ? (
          <NoMatch message="No customer here matches the search and filters." onClear={clearFilters} />
        ) : rows.length === 0 ? (
          <p className="m-0 py-10 text-center text-[12.5px] text-text-500">
            {filter === 'MISSING' ? 'Every customer here has a design saved.' : 'No customers here yet.'}
          </p>
        ) : (
          <table className="w-full min-w-[820px] border-collapse">
            <thead>
              <tr>
                <th className={`${th} pl-3.5`}>Customer</th>
                <th className={th}>Stage</th>
                <th className={th}>Design</th>
                <th className={th}>Made by</th>
                <th className={th}>Approved</th>
                <th className={`${th} pr-3.5 text-right`}>Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-background-600">
              {rows.map((r) => {
                const d = r.design;
                const approved = !!d && isApprovedDesign(d.status);
                return (
                  <tr key={r.key} className="hover:bg-background-700 transition-colors">
                    <td className={`${td} pl-3.5 max-w-[280px]`}>
                      <Link
                        to={`/customers/${r.customerId}`}
                        className="block text-[13px] font-semibold text-text-900 truncate hover:underline"
                        title={r.customerName}
                      >
                        {r.customerName}
                      </Link>
                      {/* Which of the customer's designs this row is. */}
                      <ProjectTypeTags types={[r.projectType]} className="mt-0.5" />
                      {r.customerPlace && <div className="text-[11.5px] text-text-500 truncate">{r.customerPlace}</div>}
                    </td>
                    <td className={td}>
                      <StagePill status={r.customerStatus} />
                    </td>
                    <td className={td}>
                      {!d ? (
                        <span className="inline-flex px-2 py-[2px] rounded-full text-[11px] font-semibold bg-background-700 border border-background-600 text-text-600 whitespace-nowrap">
                          Not uploaded
                        </span>
                      ) : (
                        <span className="inline-flex items-center gap-1.5">
                          <span className="inline-flex items-center px-1.5 py-[1px] rounded-full border border-background-600 text-[11px] font-semibold text-text-800 tabular-nums">
                            {versionLabel(d.version)}
                          </span>
                          <DesignStatusPill status={d.status} />
                        </span>
                      )}
                    </td>
                    <td className={`${td} text-[12.5px] text-text-700 whitespace-nowrap`}>
                      {!d ? '—' : d.origin === 'UPLOADED' ? ORIGIN_LABEL.UPLOADED : d.designerName ?? '—'}
                    </td>
                    <td className={`${td} text-[12.5px] text-text-700 tabular-nums whitespace-nowrap`}>
                      {d?.approvedAt ? fmtDate(d.approvedAt) : '—'}
                    </td>
                    <td className={`${td} pr-3.5`}>
                      <div className="flex items-center justify-end gap-1.5">
                        {d?.currentDesignFile && (
                          <a
                            {...fileLinkProps(d.currentDesignFile)}
                            title={d.currentDesignFile.originalFileName}
                            className={ghostBtn}
                          >
                            <FileKindIcon name={d.currentDesignFile.originalFileName} size={13} />{' '}
                            {fileKindLabel(d.currentDesignFile.originalFileName)}
                          </a>
                        )}
                        {!d && canUploadDesign && (
                          <button
                            type="button"
                            onClick={() =>
                              setUploadFor({
                                customerId: r.customerId,
                                customerName: r.customerName,
                                customerStatus: r.customerStatus,
                                projectType: r.projectType,
                                designCount: normalizeProjectTypes(r.customerProjectTypes).length,
                                design: null,
                              })
                            }
                            className="inline-flex items-center gap-1.5 h-7 px-2.5 rounded-[8px] border border-primary-600 text-[12px] font-semibold text-primary-600 hover:bg-background-600 whitespace-nowrap"
                          >
                            <Upload size={12} /> Upload design
                          </button>
                        )}
                        {d && approved && canRedesign && (
                          <button type="button" onClick={() => setRedesign(d)} className={ghostBtn}>
                            <RotateCcw size={12} /> Redesign
                          </button>
                        )}
                        {d && (
                          <button
                            type="button"
                            onClick={() => onOpen(d.id)}
                            className="h-7 px-2 rounded-[8px] text-[12px] font-semibold text-primary-600 hover:bg-background-600"
                          >
                            Open
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        )}
      </div>

      <UploadDesignModal target={uploadFor} onClose={() => setUploadFor(null)} />
      <RedesignModal job={redesign} onClose={() => setRedesign(null)} />
    </div>
  );
};

export default DesignLibrary;
