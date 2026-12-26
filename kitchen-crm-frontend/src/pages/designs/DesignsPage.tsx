/**
 * DesignsPage — customer designs assigned to designers.
 *
 * Admin: two views that each fit one screen.
 *  - Work board: columns side by side — designs to review, customers to assign, one column per
 *    designer (admin-set status, workload, drag to set which design is done first), then the
 *    designs approved in the last 14 days with their files. Each column scrolls on its own, so
 *    the page does not.
 *  - Customer designs: the design every customer at Quotation Stage or later is quoted on, as a
 *    table that scrolls in place.
 * Admin staff see the same two views to follow the work and attach plan documents; assigning a
 * designer, reviewing, redesigning, ordering the queue and setting a designer's status stay with
 * the admin.
 * Designer: only their own designs, in the order the admin set.
 * Above the board (and a designer's own lists) a search and filters narrow the cards on show; they
 * only narrow what the page already holds for this person.
 */
import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { CheckCircle2, Clock, GripVertical, MessageCircle, Paperclip, Palette, UserPlus } from 'lucide-react';
import toast from 'react-hot-toast';
import {
  DndContext,
  PointerSensor,
  KeyboardSensor,
  closestCenter,
  useSensor,
  useSensors,
  type DragEndEvent,
} from '@dnd-kit/core';
import { SortableContext, arrayMove, sortableKeyboardCoordinates, useSortable, verticalListSortingStrategy } from '@dnd-kit/sortable';
import { CSS } from '@dnd-kit/utilities';
import { Modal, ModalBody, ModalFooter } from '@/components/ui/Modal';
import { useIsSuperAdmin } from '@/features/auth/useIsSuperAdmin';
import {
  useAssignDesignMutation,
  useGetDesignJobsQuery,
  useGetDesignLibraryQuery,
  useGetDesignMeQuery,
  useGetDesignersQuery,
  useGetUnassignedDesignsQuery,
  useReorderDesignJobsMutation,
  useSetDesignerStatusMutation,
  useUploadPlanDocumentsMutation,
} from '@/features/design/designAPI';
import {
  defaultDueDate,
  DESIGN_STATUS,
  DESIGNER_STATUS,
  DesignerStatusDot,
  DesignStatusPill,
  dueText,
  isDesignerWork,
  PRIORITY_LABEL,
  PriorityPill,
  versionLabel,
} from '@/features/design/designUi';
import {
  COMPLETED_DAYS,
  NO_BOARD_FILTER,
  boardCustomerMatches,
  boardJobMatches,
  boardPanelCount,
  boardStatusOptions,
  isBoardFiltered,
  onlyDesignerFilter,
  normalizeText,
  onlyBoardSearch,
  recentlyCompleted,
  type BoardFilter,
} from '@/features/design/designFilters';
import { CompletedDesignCard } from '@/features/design/components/CompletedDesignCard';
import { DesignJobDrawer } from '@/features/design/components/DesignJobDrawer';
import {
  FilterSelect,
  FilterSummary,
  FiltersToggle,
  NoMatch,
  SearchBox,
  ToggleFilter,
  type ActiveFilter,
} from '@/features/design/components/DesignFilterControls';
import { DesignerPicker, type DesignAssignment } from '@/features/design/components/DesignerPicker';
import { DesignLibrary } from '@/features/design/components/DesignLibrary';
import { DesignTypeSwitch } from '@/features/design/components/DesignTypeSwitch';
import {
  customerDesignTypes,
  designKey,
  designTypeLabel,
  designTypeOf,
  inTypeSwitch,
  libraryDesignRows,
  parseTypeSwitch,
} from '@/features/design/designTypes';
import { PlanDocumentsField } from '@/features/design/components/PlanDocumentsField';
import { NoAccess } from '@/features/permissions/NoAccess';
import { ProjectTypeTags } from '@/features/customers/components/ProjectTypeTags';
import { usePermissions } from '@/features/permissions/usePermissions';
import type { DesignJob, DesignPriority, DesignStatus, DesignerStatus, DesignerSummary, UnassignedDesignCustomer } from '@/features/design/types';

const card = 'bg-background-800 border border-background-600 rounded-[14px]';
const sectionTitle = 'text-[13px] font-semibold text-text-900';
const countBadge = 'text-[11px] font-[650] px-1.5 py-px rounded-full bg-background-700 border border-background-600 text-text-700 tabular-nums';
/**
 * A board column is as tall as its content, up to the space left under the page header and the
 * search bar; past that its list scrolls. --board-top is 196px (app header + page padding + this
 * page's own title row) plus the search bar's measured height, set where the columns are laid out.
 */
const columnShell = `${card} flex flex-col min-w-0 min-h-0 lg:max-h-[calc(100dvh-var(--board-top,196px))]`;
const columnBody = 'flex-1 min-h-0 overflow-y-auto px-3 pb-3 flex flex-col gap-1.5';

type AdminView = 'work' | 'designs';

interface RowProps {
  job: DesignJob;
  position?: number;
  viewer: 'admin' | 'designer';
  onOpen: (id: number) => void;
}

/** One design in a list. `handle` + `outer` are only passed by the sortable wrapper below. */
const JobRowView: React.FC<
  RowProps & {
    handle?: React.ReactNode;
    outerRef?: (el: HTMLElement | null) => void;
    outerStyle?: React.CSSProperties;
  }
> = ({ job, position, viewer, onOpen, handle, outerRef, outerStyle }) => {
  const unread = viewer === 'admin' ? job.unreadForAdmin : job.unreadForDesigner;
  const isNew = viewer === 'admin' ? job.newForAdmin : job.newForDesigner;
  const due = dueText(job);
  return (
    <div
      ref={outerRef}
      style={outerStyle}
      className="flex items-stretch gap-1 rounded-[11px] border border-background-600 bg-background-900 hover:border-primary-600 transition-colors"
    >
      {handle}
      <button type="button" onClick={() => onOpen(job.id)} className="flex-1 min-w-0 text-left px-2.5 py-2">
        <div className="flex items-center gap-2">
          {position !== undefined && (
            <span className="text-[11px] font-bold text-text-500 tabular-nums w-5 shrink-0">#{position}</span>
          )}
          <span className="text-[13px] font-semibold text-text-900 truncate">{job.customerName}</span>
          {/* Which of the customer's designs this card is: kitchen or wardrobe. */}
          <ProjectTypeTags types={[designTypeOf(job)]} size="xs" />
          {isNew && (
            <span
              className="shrink-0 text-[10px] font-bold uppercase tracking-wide px-1.5 py-[1px] rounded-full"
              style={{ background: 'var(--st-potential-bg)', color: 'var(--st-potential-fg)' }}
            >
              New
            </span>
          )}
        </div>
        <div className="flex items-center gap-1.5 flex-wrap mt-1">
          <DesignStatusPill status={job.status} />
          {(job.version ?? 1) > 1 && (
            <span className="inline-flex items-center px-1.5 py-[1px] rounded-full border border-background-600 text-[10.5px] font-semibold text-text-800 tabular-nums">
              {versionLabel(job.version)}
            </span>
          )}
          <PriorityPill priority={job.priority} />
          {due && (
            <span className="text-[11.5px]" style={{ color: job.overdue ? 'var(--st-lost-fg)' : 'var(--color-text-600)' }}>
              {due}
            </span>
          )}
          {viewer === 'admin' && job.designerName && position === undefined && (
            <span className="text-[11.5px] text-text-600">· {job.designerName}</span>
          )}
          <span className="flex-1" />
          {job.fileCount > 0 && (
            <span className="inline-flex items-center gap-0.5 text-[11px] text-text-500">
              <Paperclip size={11} /> {job.fileCount}
            </span>
          )}
          {job.noteCount > 0 && (
            <span
              className="inline-flex items-center gap-0.5 text-[11px] font-semibold"
              style={{ color: unread > 0 ? 'var(--st-potential-fg)' : 'var(--color-text-500)' }}
            >
              <MessageCircle size={11} /> {unread > 0 ? `${unread} new` : job.noteCount}
            </span>
          )}
        </div>
      </button>
    </div>
  );
};

const JobRow: React.FC<RowProps> = (props) => <JobRowView {...props} />;

/** Draggable row inside a designer's queue (admin) — must render inside DndContext/SortableContext. */
const SortableJobRow: React.FC<RowProps> = (props) => {
  const sortable = useSortable({ id: props.job.id });
  return (
    <JobRowView
      {...props}
      outerRef={sortable.setNodeRef}
      outerStyle={{
        transform: CSS.Transform.toString(sortable.transform),
        transition: sortable.transition,
        opacity: sortable.isDragging ? 0.6 : 1,
      }}
      handle={
        <button
          type="button"
          {...sortable.attributes}
          {...sortable.listeners}
          className="px-1.5 flex items-center text-text-500 hover:text-text-900 cursor-grab touch-none"
          aria-label="Drag to change the order"
          title="Drag to change which design is done first"
        >
          <GripVertical size={15} />
        </button>
      }
    />
  );
};

/**
 * A designer's column: status (admin sets it), workload, and the queue to drag into order.
 * `readOnly` (Admin staff) shows the same queue without the status menu or the drag handles.
 * While the board is searched or filtered (`matches`), the column shows the designs that match
 * at their place in the queue, says "x of y", and cannot be reordered: a drag among some of the
 * designs would move the hidden ones too. A column with nothing that matches is left out.
 */
const DesignerColumn: React.FC<{
  designerId: number;
  name: string;
  status?: DesignerStatus | null;
  activeCount: number;
  overdue: number;
  jobs: DesignJob[];
  onOpen: (id: number) => void;
  readOnly?: boolean;
  matches?: (job: DesignJob) => boolean;
  /** What the hint says while filtered: how to get the drag handles back. */
  reorderHint?: string;
}> = ({ designerId, name, status, activeCount, overdue, jobs, onOpen, readOnly = false, matches, reorderHint }) => {
  const [order, setOrder] = useState<DesignJob[]>(jobs);
  const [reorder] = useReorderDesignJobsMutation();
  const [setStatus] = useSetDesignerStatusMutation();
  useEffect(() => setOrder(jobs), [jobs]);
  const sensors = useSensors(
    useSensor(PointerSensor, { activationConstraint: { distance: 6 } }),
    useSensor(KeyboardSensor, { coordinateGetter: sortableKeyboardCoordinates })
  );

  const onDragEnd = async (e: DragEndEvent) => {
    if (!e.over || e.active.id === e.over.id) {return;}
    const from = order.findIndex((j) => j.id === e.active.id);
    const to = order.findIndex((j) => j.id === e.over!.id);
    if (from < 0 || to < 0) {return;}
    const next = arrayMove(order, from, to);
    setOrder(next);
    try {
      await reorder({ designerId, jobIds: next.map((j) => j.id) }).unwrap();
    } catch (err: any) {
      setOrder(jobs);
      toast.error(err?.message || 'Failed to save the order');
    }
  };

  const changeStatus = async (value: string) => {
    try {
      await setStatus({ userId: designerId, status: value as DesignerStatus | '' }).unwrap();
    } catch (err: any) {
      toast.error(err?.message || 'Failed to update status');
    }
  };

  const filtering = matches !== undefined;
  // Each design keeps its place in the queue (#7 stays #7) when others are filtered out.
  const shown = order.map((job, i) => ({ job, position: i + 1 })).filter(({ job }) => !matches || matches(job));
  if (filtering && shown.length === 0) {
    return null;
  }

  return (
    <section id={`designer-${designerId}`} className={columnShell} aria-label={`${name}'s designs`}>
      <div className="px-3 pt-3 pb-2">
        <div className="flex items-center gap-2">
          <DesignerStatusDot status={status} size={10} />
          <span className="text-[13.5px] font-semibold text-text-900 truncate">{name}</span>
          <span className={countBadge}>{filtering ? `${shown.length} of ${order.length}` : activeCount}</span>
          <span className="flex-1" />
          {readOnly ? (
            <span className="text-[12px] text-text-600">{status ? DESIGNER_STATUS[status].label : 'Status not set'}</span>
          ) : (
            <select
              value={status ?? ''}
              onChange={(e) => changeStatus(e.target.value)}
              className="h-[28px] px-1.5 rounded-[8px] border border-background-600 bg-background-900 text-text-900 text-[12px] outline-none focus:border-primary-600"
              aria-label={`Status of ${name}`}
              title="Set this designer's status"
            >
              <option value="">Status…</option>
              {(Object.keys(DESIGNER_STATUS) as DesignerStatus[]).map((s) => (
                <option key={s} value={s}>
                  {DESIGNER_STATUS[s].label}
                </option>
              ))}
            </select>
          )}
        </div>
        <div className="mt-1 text-[11.5px] text-text-600">
          {overdue > 0 && <span style={{ color: 'var(--st-lost-fg)' }}>{overdue} overdue · </span>}
          {!readOnly && order.length > 1
            ? filtering
              ? reorderHint ?? 'Clear the filters to reorder'
              : 'Drag to set which comes first'
            : 'Designs in the order to do them'}
        </div>
      </div>
      <div className={columnBody}>
        {order.length === 0 ? (
          <p className="m-0 py-4 text-center text-[12px] text-text-500">No designs in the queue.</p>
        ) : readOnly || filtering ? (
          shown.map(({ job, position }) => <JobRow key={job.id} job={job} position={position} viewer="admin" onOpen={onOpen} />)
        ) : (
          <DndContext sensors={sensors} collisionDetection={closestCenter} onDragEnd={onDragEnd}>
            <SortableContext items={order.map((j) => j.id)} strategy={verticalListSortingStrategy}>
              {order.map((j, i) => (
                <SortableJobRow key={j.id} job={j} position={i + 1} viewer="admin" onOpen={onOpen} />
              ))}
            </SortableContext>
          </DndContext>
        )}
      </div>
    </section>
  );
};

/** An element's height, kept current as it wraps or opens (0 while it is not on screen). */
const useHeight = (el: HTMLElement | null): number => {
  const [height, setHeight] = useState(0);
  useEffect(() => {
    if (!el) {
      setHeight(0);
      return undefined;
    }
    const measure = () => setHeight(el.offsetHeight);
    measure();
    if (typeof ResizeObserver === 'undefined') {
      return undefined;
    }
    const observer = new ResizeObserver(measure);
    observer.observe(el);
    return () => observer.disconnect();
  }, [el]);
  return height;
};

const PRIORITY_OPTIONS = (Object.keys(PRIORITY_LABEL) as DesignPriority[]).map((p) => ({ value: p, label: PRIORITY_LABEL[p] }));

/**
 * The search and filters above the board, and above a designer's own lists. `designers` (the
 * people who see every designer's column) adds the designer filter.
 */
const BoardSearchBar: React.FC<{
  filter: BoardFilter;
  onChange: (next: BoardFilter) => void;
  statuses: DesignStatus[];
  designers?: DesignerSummary[];
  shown: number;
  total: number;
  barRef: (el: HTMLDivElement | null) => void;
}> = ({ filter, onChange, statuses, designers, shown, total, barRef }) => {
  const [open, setOpen] = useState(false);
  const set = (patch: Partial<BoardFilter>) => onChange({ ...filter, ...patch });
  const active: ActiveFilter[] = [];
  if (normalizeText(filter.search)) {
    active.push({ key: 'search', label: `“${filter.search.trim()}”`, onRemove: () => set({ search: '' }) });
  }
  if (filter.overdueOnly) {
    active.push({ key: 'overdue', label: 'Overdue only', onRemove: () => set({ overdueOnly: false }) });
  }
  if (filter.status) {
    active.push({ key: 'status', label: `Status: ${DESIGN_STATUS[filter.status]?.label ?? filter.status}`, onRemove: () => set({ status: '' }) });
  }
  if (filter.priority) {
    active.push({ key: 'priority', label: `Priority: ${PRIORITY_LABEL[filter.priority]}`, onRemove: () => set({ priority: '' }) });
  }
  if (filter.designerId !== null) {
    const name = designers?.find((d) => d.id === filter.designerId)?.name ?? 'Designer';
    active.push({ key: 'designer', label: `Designer: ${name}`, onRemove: () => set({ designerId: null }) });
  }
  return (
    <div ref={barRef} className={`${card} mb-3`}>
      <div className="flex items-center gap-2 flex-wrap px-3.5 py-2.5">
        <SearchBox
          value={filter.search}
          onChange={(search) => set({ search })}
          placeholder="Search customer or place"
          className="w-full sm:w-[260px]"
        />
        <ToggleFilter
          pressed={filter.overdueOnly}
          onToggle={() => set({ overdueOnly: !filter.overdueOnly })}
          icon={<Clock size={13} style={filter.overdueOnly ? { color: 'var(--st-lost-fg)' } : undefined} />}
          label="Overdue only"
          title="Show only designs past their due date"
        />
        <FiltersToggle open={open} count={boardPanelCount(filter)} onToggle={() => setOpen((o) => !o)} />
      </div>
      {open && (
        <div className="flex flex-wrap items-end gap-2.5 px-3.5 py-2.5 border-t border-background-600">
          <FilterSelect
            label="Status"
            value={filter.status}
            onChange={(status) => set({ status: status as DesignStatus | '' })}
            allLabel="All statuses"
            options={statuses.map((s) => ({ value: s, label: DESIGN_STATUS[s]?.label ?? s }))}
          />
          <FilterSelect
            label="Priority"
            value={filter.priority}
            onChange={(priority) => set({ priority: priority as DesignPriority | '' })}
            allLabel="All priorities"
            options={PRIORITY_OPTIONS}
          />
          {designers && (
            <FilterSelect
              label="Designer"
              value={filter.designerId === null ? '' : String(filter.designerId)}
              onChange={(id) => set({ designerId: id ? Number(id) : null })}
              allLabel="All designers"
              options={designers.map((d) => ({ value: String(d.id), label: d.name }))}
            />
          )}
        </div>
      )}
      {isBoardFiltered(filter) && (
        <div className="px-3.5 py-2 border-t border-background-600">
          <FilterSummary shown={shown} total={total} active={active} onClear={() => onChange(NO_BOARD_FILTER)} />
        </div>
      )}
    </div>
  );
};

const AssignModal: React.FC<{ customer: UnassignedDesignCustomer | null; onClose: () => void }> = ({ customer, onClose }) => {
  const [value, setValue] = useState<DesignAssignment>({ designerId: null, dueDate: defaultDueDate(), priority: 'MEDIUM' });
  const [brief, setBrief] = useState('');
  const [planFiles, setPlanFiles] = useState<File[]>([]);
  const [assign, { isLoading: assigning }] = useAssignDesignMutation();
  const [uploadPlanDocuments, { isLoading: uploading }] = useUploadPlanDocumentsMutation();
  const isLoading = assigning || uploading;
  useEffect(() => {
    if (customer) {
      setValue({ designerId: null, dueDate: defaultDueDate(), priority: 'MEDIUM' });
      setBrief('');
      setPlanFiles([]);
    }
  }, [customer]);
  const submit = async () => {
    if (!customer || !value.designerId) {return;}
    let job: DesignJob;
    try {
      job = await assign({
        customerId: customer.customerId,
        projectType: customer.projectType ?? undefined,
        designerId: value.designerId,
        dueDate: value.dueDate || undefined,
        priority: value.priority,
        brief: brief.trim() || undefined,
      }).unwrap();
    } catch (e: any) {
      toast.error(e?.message || e?.data?.message || 'Failed to assign designer');
      return;
    }
    if (planFiles.length > 0) {
      try {
        await uploadPlanDocuments({ id: job.id, files: planFiles }).unwrap();
      } catch (e: any) {
        // The assignment itself is saved; only the attachments are missing.
        toast.error(`Designer assigned, but the plan documents were not added: ${e?.message || e?.data?.message || 'upload failed'}`);
        onClose();
        return;
      }
    }
    toast.success('Designer assigned');
    onClose();
  };
  return (
    <Modal
      isOpen={customer !== null}
      onClose={onClose}
      title={
        customer
          ? `Assign designer · ${customer.customerName}${
              (customer.designCount ?? 1) > 1 && customer.projectType ? ` · ${designTypeLabel(customer.projectType)}` : ''
            }`
          : ''
      }
      size="md"
    >
      <ModalBody>
        <div className="space-y-3">
          <DesignerPicker value={value} onChange={setValue} />
          <div>
            <label className="block text-[12px] font-medium text-text-700 mb-1">Brief</label>
            <textarea
              value={brief}
              onChange={(e) => setBrief(e.target.value)}
              rows={3}
              placeholder="What should be designed? Layout, materials, client wishes…"
              className="w-full px-3 py-2 rounded-[10px] border border-background-600 bg-background-900 text-text-900 text-[13px] outline-none focus:border-primary-600 resize-y placeholder:text-text-500"
            />
          </div>
          <PlanDocumentsField files={planFiles} onChange={setPlanFiles} disabled={isLoading} />
        </div>
      </ModalBody>
      <ModalFooter>
        <button type="button" onClick={onClose} className="px-4 py-2 rounded-[10px] text-[13px] font-medium text-text-700 hover:bg-background-700">
          Cancel
        </button>
        <button
          type="button"
          onClick={submit}
          disabled={!value.designerId || isLoading}
          className="btn-raised-accent px-4 py-2 rounded-[10px] text-[13px] font-semibold disabled:opacity-60"
        >
          {isLoading ? 'Assigning…' : 'Assign'}
        </button>
      </ModalFooter>
    </Modal>
  );
};

const DesignsPage: React.FC = () => {
  const isAdmin = useIsSuperAdmin();
  const { data: me, isLoading: meLoading } = useGetDesignMeQuery();
  // Admin staff follow designs next to the admin: they get the board and attach plan documents.
  // Assigning a designer is the admin's alone.
  const manages = isAdmin || !!me?.canCoordinate;
  const viewer: 'admin' | 'coordinator' | 'designer' = isAdmin ? 'admin' : manages ? 'coordinator' : 'designer';
  const [searchParams, setSearchParams] = useSearchParams();
  const [showClosed, setShowClosed] = useState(false);
  const [assignFor, setAssignFor] = useState<UnassignedDesignCustomer | null>(null);
  const { can, ready: permissionsReady } = usePermissions();
  // The lists are refused without "See designs" (Sales and staff without a type never have it), so
  // they are only asked for once we know it is allowed.
  const mayView = permissionsReady && can('designs.view');

  const poll = { pollingInterval: 20000, refetchOnFocus: true, refetchOnMountOrArgChange: true } as const;
  // The second view needs the finished designs too, so they are always loaded for whoever manages.
  const { data: allJobs = [], isLoading: jobsLoading } = useGetDesignJobsQuery(
    { includeClosed: manages || showClosed },
    { ...poll, skip: !mayView },
  );
  const isLoading = jobsLoading || !mayView;
  const { data: designers = [] } = useGetDesignersQuery(undefined, { ...poll, skip: !manages });
  const { data: allUnassigned = [] } = useGetUnassignedDesignsQuery(undefined, { ...poll, skip: !manages || !mayView });
  const { data: library = [] } = useGetDesignLibraryQuery(undefined, { pollingInterval: 60000, skip: !manages || !mayView });
  // Kitchen / Wardrobe (?type=). On the work board it narrows the cards like the search filters do
  // (queues keep their real order, and dragging waits until every design is shown); the Customer
  // designs table shows one row per design of that kind.
  const typeSwitch = parseTypeSwitch(searchParams.get('type'));
  const typed = typeSwitch !== 'ALL';
  const jobs = allJobs;
  const unassigned = allUnassigned;
  const unassignedType = (c: UnassignedDesignCustomer) => c.projectType ?? customerDesignTypes(c.customerProjectTypes)[0];
  const libraryRows = useMemo(() => libraryDesignRows(library, typeSwitch), [library, typeSwitch]);

  const openJobId = Number(searchParams.get('job') ?? 0) || null;
  const setParam = (key: string, value: string | null) => {
    const next = new URLSearchParams(searchParams);
    if (value === null) {
      next.delete(key);
    } else {
      next.set(key, value);
    }
    setSearchParams(next, { replace: true });
  };
  const openJob = (id: number) => setParam('job', String(id));
  const closeJob = () => setParam('job', null);

  // ?designer=ID (from the sidebar panel) always lands on the work board, at that designer's column.
  const focusDesigner = searchParams.get('designer');
  const view: AdminView = !focusDesigner && searchParams.get('view') === 'designs' ? 'designs' : 'work';
  useEffect(() => {
    if (!focusDesigner) {return;}
    requestAnimationFrame(() =>
      document.getElementById(`designer-${focusDesigner}`)?.scrollIntoView({ behavior: 'smooth', block: 'nearest', inline: 'center' })
    );
  }, [focusDesigner, designers.length]);

  const review = useMemo(() => jobs.filter((j) => j.status === 'PENDING_SUPERADMIN_APPROVAL'), [jobs]);
  const work = useMemo(() => jobs.filter((j) => isDesignerWork(j.status)), [jobs]);
  const closed = useMemo(() => jobs.filter((j) => !isDesignerWork(j.status) && j.status !== 'PENDING_SUPERADMIN_APPROVAL'), [jobs]);
  const byDesigner = useMemo(() => {
    const m = new Map<number, DesignJob[]>();
    for (const j of work) {
      if (!j.designerId) {continue;}
      const list = m.get(j.designerId) ?? [];
      list.push(j);
      m.set(j.designerId, list);
    }
    return m;
  }, [work]);
  // Finished designs the customer table does not already show (cancelled, or the customer is in another stage).
  // A customer with both has two designs: each is matched by customer and type.
  const otherFinished = useMemo(() => {
    const listed = new Set(libraryRows.map((r) => designKey(r.customerId, r.projectType)));
    return closed.filter((j) => !listed.has(designKey(j.customerId, designTypeOf(j))));
  }, [closed, libraryRows]);
  const missing = useMemo(() => libraryRows.filter((r) => !r.design).length, [libraryRows]);
  // The board's Completed column: designs approved lately, newest first (the closed designs are
  // loaded for whoever manages, as above).
  // Re-checked every hour too: a board left open drops a design once its 14 days are over.
  const [hourTick, setHourTick] = useState(0);
  useEffect(() => {
    const timer = window.setInterval(() => setHourTick((n) => n + 1), 60 * 60 * 1000);
    return () => window.clearInterval(timer);
  }, []);
  const completed = useMemo(
    () => (manages ? recentlyCompleted(closed, new Date()) : []),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [manages, closed, hourTick],
  );

  // Search and filters: they narrow the cards this person already sees, never add to them.
  const [filter, setFilter] = useState<BoardFilter>(NO_BOARD_FILTER);
  const filtering = isBoardFiltered(filter) || typed;
  // Following a designer link (sidebar) shows the whole board at that designer's column.
  useEffect(() => {
    if (focusDesigner) {setFilter(NO_BOARD_FILTER);}
  }, [focusDesigner]);
  const keepJob = useCallback(
    (j: DesignJob) => inTypeSwitch(designTypeOf(j), typeSwitch) && boardJobMatches(j, filter),
    [filter, typeSwitch],
  );
  const matches = filtering ? keepJob : undefined;
  const reorderHint = typed
    ? 'Show all designs to reorder'
    : onlyBoardSearch(filter)
      ? 'Clear the search to reorder'
      : 'Clear the filters to reorder';
  /** A column's count: "x of y" while filtered. */
  const countText = (shown: number, total: number) => (filtering ? `${shown} of ${total}` : total);
  const pick = <T,>(list: T[], keep: (item: T) => boolean): T[] => (filtering ? list.filter(keep) : list);
  const reviewShown = pick(review, keepJob);
  const unassignedShown = pick(unassigned, (c) => inTypeSwitch(unassignedType(c), typeSwitch) && boardCustomerMatches(c, filter));
  const completedShown = pick(completed, keepJob);
  const closedShown = pick(closed, keepJob);
  // A designer's own queue keeps each design's place (#3 stays #3) when others are filtered out.
  const workShown = work.map((job, i) => ({ job, position: i + 1 })).filter(({ job }) => !filtering || keepJob(job));
  const queues = designers.map((d) => byDesigner.get(d.id) ?? []);
  // How many cards the board (or a designer's lists) holds, and how many pass the filters.
  const boardTotal = manages
    ? review.length + unassigned.length + completed.length + queues.reduce((n, q) => n + q.length, 0)
    : work.length + review.length + (showClosed ? closed.length : 0);
  const boardShown = !filtering
    ? boardTotal
    : manages
      ? reviewShown.length + unassignedShown.length + completedShown.length + queues.reduce((n, q) => n + q.filter(keepJob).length, 0)
      : workShown.length + reviewShown.length + (showClosed ? closedShown.length : 0);
  const statusChoices = useMemo(
    () => boardStatusOptions(manages ? [...review, ...work, ...completed] : [...work, ...review, ...(showClosed ? closed : [])], filter.status),
    [manages, review, work, completed, closed, showClosed, filter.status],
  );
  const [barEl, setBarEl] = useState<HTMLDivElement | null>(null);
  const barHeight = useHeight(barEl);
  // The columns end at the bottom of the screen under the search bar (its margin is 12px).
  const boardTop = { '--board-top': `${196 + (barHeight > 0 ? barHeight + 12 : 0)}px` } as React.CSSProperties;
  const searchBar = (
    <BoardSearchBar
      filter={filter}
      onChange={setFilter}
      statuses={statusChoices}
      designers={manages ? designers : undefined}
      shown={boardShown}
      total={boardTotal}
      barRef={setBarEl}
    />
  );
  const noMatch = (
    <div className={card}>
      <NoMatch
        message={
          typed
            ? `No ${typeSwitch === 'WARDROBE' ? 'wardrobe' : 'kitchen'} design here matches.`
            : 'No design or customer here matches the search and filters.'
        }
        onClear={() => {
          setFilter(NO_BOARD_FILTER);
          setParam('type', null);
        }}
      />
    </div>
  );
  // What waits for this person: an admin also reviews, Admin staff only assign.
  const needsAdmin = (isAdmin ? review.length : 0) + unassigned.length;

  // Until /design-jobs/me answers we cannot tell a designer from someone who is not one: a Sales
  // user would otherwise flash "ask the administrator" before "Designs are for designers".
  if (!isAdmin && meLoading) {
    return <div className={`${card} p-6 animate-pulse h-40`} />;
  }
  if (!manages && me && !me.designer) {
    return (
      <div className={`${card} px-6 py-14 text-center`}>
        <Palette size={28} className="mx-auto text-text-500" />
        <div className="text-[14.5px] font-semibold text-text-900 mt-3">Designs are for designers</div>
        <div className="text-[12.5px] text-text-700 mt-1">Ask an admin to set your staff type to Designer.</div>
      </div>
    );
  }
  if (permissionsReady && !can('designs.view')) {
    return <NoAccess what="designs" />;
  }

  const tab = (key: AdminView, label: string, badge: React.ReactNode) => {
    const active = view === key;
    return (
      <button
        type="button"
        role="tab"
        aria-selected={active}
        onClick={() => {
          const next = new URLSearchParams(searchParams);
          next.delete('designer');
          if (key === 'work') {
            next.delete('view');
          } else {
            next.set('view', key);
          }
          setSearchParams(next, { replace: true });
        }}
        className={`inline-flex items-center gap-2 h-8 px-3 rounded-[8px] text-[12.5px] whitespace-nowrap transition-colors ${
          active ? 'font-semibold text-text-900' : 'font-medium text-text-600 hover:text-text-900'
        }`}
        style={active ? { background: 'color-mix(in oklab, var(--color-primary-600) 16%, transparent)' } : undefined}
      >
        {label}
        {badge}
      </button>
    );
  };

  return (
    <div className="w-full">
      <div className="flex items-end gap-4 flex-wrap mb-[18px]">
        <div className="min-w-0">
          <h1 className="m-0 text-[22px] font-[650] tracking-[-0.01em] text-text-900">{manages ? 'Designs' : 'My designs'}</h1>
          <p className="m-0 mt-1 text-[13px] text-text-600">
            {isAdmin
              ? 'Who is designing what, in which order — and what is waiting for your review.'
              : manages
                ? 'Who is designing what — and which customers are waiting for a designer.'
                : 'Your designs in the order the admin set. Start, upload the design, then mark it complete.'}
          </p>
        </div>
        <span className="flex-1" />
        {manages ? (
          <div role="tablist" aria-label="Designs views" className="inline-flex p-[3px] gap-[3px] rounded-[11px] border border-background-600 bg-background-800">
            {tab(
              'work',
              'Work board',
              needsAdmin > 0 ? (
                <span
                  className="text-[11px] font-[650] px-1.5 py-px rounded-full tabular-nums"
                  style={{ background: 'var(--st-potential-bg)', color: 'var(--st-potential-fg)' }}
                  title={`${needsAdmin} waiting for you`}
                >
                  {needsAdmin}
                </span>
              ) : (
                <span className={countBadge}>{work.length}</span>
              ),
            )}
            {tab(
              'designs',
              'Customer designs',
              <span className={countBadge} title={missing > 0 ? `${missing} without a design saved` : undefined}>
                {missing > 0 ? `${missing} missing` : libraryRows.length}
              </span>,
            )}
          </div>
        ) : (
          <label className="inline-flex items-center gap-2 text-[12.5px] text-text-700 cursor-pointer select-none">
            <input type="checkbox" checked={showClosed} onChange={(e) => setShowClosed(e.target.checked)} />
            Show finished
          </label>
        )}
      </div>

      <div className="mb-3">
        <DesignTypeSwitch
          value={typeSwitch}
          onChange={(v) => setParam('type', v === 'ALL' ? null : v.toLowerCase())}
        />
      </div>

      {isLoading ? (
        <div className={`${card} p-6 animate-pulse h-40`} />
      ) : manages ? (
        view === 'designs' ? (
          <DesignLibrary onOpen={openJob} otherFinished={otherFinished} canRedesign={isAdmin} typeSwitch={typeSwitch} />
        ) : designers.length === 0 && unassigned.length === 0 && review.length === 0 && completed.length === 0 ? (
          <div className={`${card} px-6 py-12 text-center`}>
            <Palette size={26} className="mx-auto text-text-500" />
            <div className="text-[14px] font-semibold text-text-900 mt-3">No designers yet</div>
            <div className="text-[12.5px] text-text-700 mt-1">In Staff, set a staff member&apos;s type to Designer.</div>
          </div>
        ) : (
          <>
            {searchBar}
            {filtering && boardShown === 0 ? (
              noMatch
            ) : (
              // The board: what needs the admin first, then one column per designer, then what was
              // completed lately. On a wide screen the columns sit in one row and each scrolls on
              // its own. While filtered, a column with nothing that matches is left out, so what
              // matches is in view.
              <div
                className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-none lg:grid-flow-col lg:auto-cols-[minmax(248px,440px)] gap-3 items-start lg:overflow-x-auto pb-1"
                style={boardTop}
              >
                {reviewShown.length > 0 && (
                  <section
                    className={columnShell}
                    style={isAdmin ? { borderColor: 'var(--st-potential-fg)' } : undefined}
                    aria-label={isAdmin ? 'Designs to review' : 'Designs in review'}
                  >
                    <div className="px-3 pt-3 pb-2">
                      <div className="flex items-center gap-2">
                        <CheckCircle2 size={15} style={{ color: 'var(--st-potential-fg)' }} />
                        <span className={sectionTitle}>{isAdmin ? 'To review' : 'In review'}</span>
                        <span className={countBadge}>{countText(reviewShown.length, review.length)}</span>
                      </div>
                      <div className="mt-1 text-[11.5px] text-text-600">
                        {isAdmin
                          ? 'Completed by the designer. Approve or ask for changes.'
                          : 'Completed by the designer. Waiting for the admin.'}
                      </div>
                    </div>
                    <div className={columnBody}>
                      {reviewShown.map((j) => (
                        <JobRow key={j.id} job={j} viewer="admin" onOpen={openJob} />
                      ))}
                    </div>
                  </section>
                )}

                {unassignedShown.length > 0 && (
                  <section className={columnShell} aria-label="Customers to assign">
                    <div className="px-3 pt-3 pb-2">
                      <div className="flex items-center gap-2">
                        <UserPlus size={15} className="text-primary-600" />
                        <span className={sectionTitle}>To assign</span>
                        <span className={countBadge}>{countText(unassignedShown.length, unassigned.length)}</span>
                      </div>
                      <div className="mt-1 text-[11.5px] text-text-600">
                        {isAdmin ? 'In Design Stage without a designer.' : 'In Design Stage, waiting for the admin to assign a designer.'}
                      </div>
                    </div>
                    <div className={columnBody}>
                      {unassignedShown.map((c) => (
                        <div
                          key={`${c.customerId}:${c.projectType ?? ''}`}
                          className="flex items-center gap-2 pl-2.5 pr-1.5 py-1.5 rounded-[11px] border border-background-600 bg-background-900"
                        >
                          <div className="min-w-0 flex-1">
                            <div className="flex items-center gap-1.5 min-w-0">
                              <span className="text-[13px] font-semibold text-text-900 truncate">{c.customerName}</span>
                              {/* Which design waits: a customer with both can wait twice. */}
                              <ProjectTypeTags
                                types={c.projectType ? [c.projectType] : c.customerProjectTypes}
                                size="xs"
                              />
                            </div>
                            {c.customerPlace && <div className="text-[11.5px] text-text-500 truncate">{c.customerPlace}</div>}
                          </div>
                          {isAdmin && (
                            <button
                              type="button"
                              onClick={() => setAssignFor(c)}
                              className="btn-raised-accent shrink-0 h-7 px-2.5 rounded-[8px] text-[12px] font-semibold"
                            >
                              Assign
                            </button>
                          )}
                        </div>
                      ))}
                    </div>
                  </section>
                )}

                {designers.map((d, i) => (
                  <DesignerColumn
                    key={d.id}
                    designerId={d.id}
                    name={d.name}
                    status={d.designerStatus}
                    activeCount={d.activeCount}
                    overdue={d.overdue}
                    jobs={queues[i]}
                    onOpen={openJob}
                    readOnly={!isAdmin}
                    matches={!typed && onlyDesignerFilter(filter) && filter.designerId === d.id ? undefined : matches}
                    reorderHint={reorderHint}
                  />
                ))}

                {designers.length === 0 && !filtering && (
                  <section className={`${columnShell} px-4 py-8 text-center`}>
                    <Palette size={24} className="mx-auto text-text-500" />
                    <div className="text-[13.5px] font-semibold text-text-900 mt-2.5">No designers yet</div>
                    <div className="text-[12px] text-text-700 mt-1">In Staff, set a staff member&apos;s type to Designer.</div>
                  </section>
                )}

                {completedShown.length > 0 && (
                  <section className={columnShell} aria-label="Completed designs">
                    <div className="px-3 pt-3 pb-2">
                      <div className="flex items-center gap-2">
                        <CheckCircle2 size={15} style={{ color: 'var(--st-confirmed-fg)' }} />
                        <span className={sectionTitle}>Completed</span>
                        <span className={countBadge}>{countText(completedShown.length, completed.length)}</span>
                      </div>
                      <div className="mt-1 text-[11.5px] text-text-600">Approved in the last {COMPLETED_DAYS} days, newest first.</div>
                    </div>
                    <div className={columnBody}>
                      {completedShown.map((j) => (
                        <CompletedDesignCard key={j.id} job={j} onOpen={openJob} />
                      ))}
                    </div>
                  </section>
                )}
              </div>
            )}
          </>
        )
      ) : (
        <>
          {searchBar}
          {filtering && boardShown === 0 ? (
            noMatch
          ) : (
            <div className="grid grid-cols-1 lg:grid-cols-2 gap-3 items-start" style={boardTop}>
              <section className={columnShell} aria-label="Designs to do">
                <div className="px-3 pt-3 pb-2 flex items-center gap-2">
                  <Palette size={15} className="text-primary-600" />
                  <span className={sectionTitle}>To do — in order</span>
                  <span className={countBadge}>{countText(workShown.length, work.length)}</span>
                </div>
                <div className={columnBody}>
                  {work.length === 0 ? (
                    <p className="m-0 py-4 text-center text-[12.5px] text-text-500">Nothing assigned to you right now.</p>
                  ) : workShown.length === 0 ? (
                    <p className="m-0 py-4 text-center text-[12.5px] text-text-500">Nothing here matches the search and filters.</p>
                  ) : (
                    workShown.map(({ job, position }) => (
                      <JobRow key={job.id} job={job} position={position} viewer="designer" onOpen={openJob} />
                    ))
                  )}
                </div>
              </section>

              {(reviewShown.length > 0 || (showClosed && closedShown.length > 0)) && (
                <div className="flex flex-col gap-3 min-w-0">
                  {reviewShown.length > 0 && (
                    <section className={columnShell} style={{ borderColor: 'var(--st-potential-fg)' }} aria-label="Sent for review">
                      <div className="px-3 pt-3 pb-2 flex items-center gap-2">
                        <CheckCircle2 size={15} style={{ color: 'var(--st-potential-fg)' }} />
                        <span className={sectionTitle}>Sent for review</span>
                        <span className={countBadge}>{countText(reviewShown.length, review.length)}</span>
                      </div>
                      <div className={columnBody}>
                        {reviewShown.map((j) => (
                          <JobRow key={j.id} job={j} viewer="designer" onOpen={openJob} />
                        ))}
                      </div>
                    </section>
                  )}
                  {showClosed && closedShown.length > 0 && (
                    <section className={columnShell} aria-label="Finished designs">
                      <div className="px-3 pt-3 pb-2 flex items-center gap-2">
                        <span className={sectionTitle}>Finished</span>
                        <span className={countBadge}>{countText(closedShown.length, closed.length)}</span>
                      </div>
                      <div className={columnBody}>
                        {closedShown.map((j) => (
                          <JobRow key={j.id} job={j} viewer="designer" onOpen={openJob} />
                        ))}
                      </div>
                    </section>
                  )}
                </div>
              )}
            </div>
          )}
        </>
      )}

      {/* Not opened while the permissions load or without "See designs": the server would refuse it. */}
      <DesignJobDrawer jobId={mayView ? openJobId : null} viewer={viewer} onClose={closeJob} />
      <AssignModal customer={assignFor} onClose={() => setAssignFor(null)} />
    </div>
  );
};

export default DesignsPage;
