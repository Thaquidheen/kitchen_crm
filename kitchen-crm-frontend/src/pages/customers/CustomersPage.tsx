/**
 * CustomersPage
 * HOCH ERP redesign: title + count pill, clickable pipeline stage chips with a
 * proportional distribution bar (replaces the old KPI cards), and the customer
 * table card with integrated toolbar / bulk actions.
 */

import { useEffect, useRef, useState } from 'react';
import { useLocation } from 'react-router-dom';
import { useDispatch } from 'react-redux';
import {
  useDeleteCustomerMutation,
  useGetCustomerStatisticsQuery,
  customersAPI,
  useGetCustomersPageQuery,
} from '@/features/customers/customersAPI';
import { useCustomerStatusChange, type StatusChangeExtras } from '@/features/customers/useCustomerStatusChange';
import { CustomerList, STATUS_PILL } from '@/features/customers/components/CustomerList';
import { CustomerFormModal } from '@/features/customers/components/CustomerFormModal';
import { StatusChangeModal } from '@/features/customers/components/StatusChangeModal';
import { ConfirmDialog } from '@/components/shared/ConfirmDialog';
import { usePermissions } from '@/features/permissions/usePermissions';
import { NoAccess } from '@/features/permissions/NoAccess';
import { Plus, Download, Upload } from 'lucide-react';
import toast from 'react-hot-toast';
import type { CustomerListParams, CustomerStatus, ProjectTypeFilter } from '@/features/customers/types';
import { PROJECT_TYPE_OPTIONS } from '@/features/customers/projectType';

// Pipeline stages: enum value -> status-token key (--st-*-bg/fg) + label + stats key
export const STAGE_META: Array<{
  status: CustomerStatus;
  st: string;
  label: string;
  statsKey: string;
}> = [
  { status: 'LEAD', st: 'lead', label: 'Leads', statsKey: 'lead' },
  { status: 'POTENTIAL', st: 'potential', label: 'Potential', statsKey: 'potential' },
  { status: 'DESIGN_STAGE', st: 'design', label: 'Design Stage', statsKey: 'design_stage' },
  { status: 'QUOTE_GIVEN', st: 'quote', label: 'Quotation Stage', statsKey: 'quote_given' },
  { status: 'FOLLOW_UP', st: 'follow', label: 'Follow Up', statsKey: 'follow_up' },
  { status: 'NEGOTIATIONS', st: 'nego', label: 'Negotiations', statsKey: 'negotiations' },
  { status: 'CONFIRMED', st: 'confirmed', label: 'Confirmed', statsKey: 'confirmed' },
  { status: 'LOST', st: 'lost', label: 'Lost', statsKey: 'lost' },
];

export function CustomersPage() {
  const dispatch = useDispatch();
  // The top bar's search opens this page with the text in the page change (never in the address):
  // it starts the list searched. Each search is a new history entry, so searching again (even for
  // the same text) and the back button both work.
  const location = useLocation();
  const searchFromBar = (location.state as { search?: string } | null)?.search ?? '';
  const [filters, setFilters] = useState<CustomerListParams>(() => ({
    page: 0,
    size: 10,
    sortBy: 'createdAt',
    sortDir: 'desc',
    ...(searchFromBar ? { search: searchFromBar } : {}),
  }));
  const lastBarSearch = useRef(searchFromBar);
  useEffect(() => {
    if (searchFromBar) {
      lastBarSearch.current = searchFromBar;
      setFilters((prev) => ({ ...prev, search: searchFromBar, page: 0 }));
    } else if (lastBarSearch.current) {
      // Back to the page before that search: the list drops the search it brought.
      const dropped = lastBarSearch.current;
      lastBarSearch.current = '';
      setFilters((prev) => (prev.search === dropped ? { ...prev, search: undefined, page: 0 } : prev));
    }
    // A new history entry is a new search (location.key), even for the same text.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [location.key]);
  const [selectedCustomers, setSelectedCustomers] = useState<number[]>([]);
  const [bulkDeleteConfirm, setBulkDeleteConfirm] = useState(false);
  const [bulkStatusChange, setBulkStatusChange] = useState<CustomerStatus | null>(null);
  const [isSavingStatus, setIsSavingStatus] = useState(false);
  const [isCustomerModalOpen, setIsCustomerModalOpen] = useState(false);

  const [deleteCustomer] = useDeleteCustomerMutation();
  const changeStatus = useCustomerStatusChange();
  const { can, ready: permissionsReady } = usePermissions();
  // The stage counts follow the project-type choice, so "Follow Up 31" is the wardrobe count when
  // Wardrobe is chosen.
  const { data: stats } = useGetCustomerStatisticsQuery(filters.projectType);
  // The rows the list shows (same request, shared): a single ticked row's stage tells the status window what changes.
  const { data: pageData } = useGetCustomersPageQuery(filters);

  const total = stats?.total ?? 0;

  const handleResetFilters = () => {
    setFilters({ page: 0, size: 10, sortBy: 'createdAt', sortDir: 'desc' });
  };

  const handleBulkDelete = async () => {
    if (selectedCustomers.length === 0) return;
    try {
      await Promise.all(selectedCustomers.map((id) => deleteCustomer(id).unwrap()));
      toast.success(`${selectedCustomers.length} customer(s) deleted successfully`);
      setSelectedCustomers([]);
      setBulkDeleteConfirm(false);
    } catch (error) {
      toast.error('Failed to delete some customers');
      console.error(error);
    }
  };

  // The same note is written to every selected customer's timeline.
  const handleBulkStatusChange = async (note: string, extras: StatusChangeExtras) => {
    const status = bulkStatusChange;
    const ids = selectedCustomers;
    if (!status || ids.length === 0) return;
    setIsSavingStatus(true);
    // One at a time: a designer's queue fills in order, and a customer the server refuses (no
    // design for Quotation Stage, say) must not stop or hide the others.
    const refused: number[] = [];
    let requested = 0;
    let firstError = '';
    for (const id of ids) {
      try {
        const result = await changeStatus({ customerId: id, status, note, extras });
        if (result.requested) {
          requested += 1;
        }
        if (result.warning) {
          toast.error(result.warning, { duration: 8000 });
        }
      } catch (error: any) {
        refused.push(id);
        firstError = firstError || error?.message || error?.data?.message || 'Failed to update status';
      }
    }
    setIsSavingStatus(false);
    const moved = ids.length - refused.length - requested;
    const label = STATUS_PILL[status]?.label ?? status;
    if (requested > 0) {
      toast.success(`${requested} customer(s) need the admin's approval to move to ${label}: request sent`);
    }
    if (refused.length === 0) {
      if (moved > 0) {
        toast.success(`${moved} customer(s) status updated to ${label}`);
      }
      setSelectedCustomers([]);
      setBulkStatusChange(null);
    } else if (moved === 0 && requested === 0) {
      // Nothing changed: leave the window open so the reason can be fixed and retried.
      toast.error(firstError);
    } else {
      toast.error(`${moved} moved to ${label}. ${refused.length} not moved: ${firstError}`, { duration: 9000 });
      // The ones that did not move stay selected, so they are easy to open one by one.
      setSelectedCustomers(refused);
      setBulkStatusChange(null);
    }
  };

  const activeStage = filters.status ?? 'all';
  const setStage = (status?: CustomerStatus) => {
    setFilters((prev) => ({ ...prev, status, page: 0 }));
    setSelectedCustomers([]);
  };
  // Kitchen / Wardrobe / everyone. "Both" and "Not set" are in More Filters; while one of those is
  // on, none of these three is lit.
  const setProjectType = (projectType?: ProjectTypeFilter) => {
    setFilters((prev) => ({ ...prev, projectType, page: 0 }));
    setSelectedCustomers([]);
  };
  const projectTypeChips: Array<{ value: ProjectTypeFilter | undefined; label: string }> = [
    { value: undefined, label: 'All' },
    ...PROJECT_TYPE_OPTIONS.map((o) => ({ value: o.value as ProjectTypeFilter, label: o.label })),
  ];

  const segments = STAGE_META.map((m) => ({ ...m, count: (stats?.[m.statsKey] as number) ?? 0 })).filter(
    (m) => m.count > 0
  );

  if (permissionsReady && !can('customers.view')) {
    return <NoAccess what="customers" />;
  }

  return (
    <div className="w-full">
      {/* Page header */}
      <div className="flex items-end gap-4 flex-wrap mb-[18px]">
        <div>
          <div className="flex items-center gap-2.5">
            <h1 className="m-0 text-[22px] font-[650] tracking-[-0.01em] text-text-900">Customers</h1>
            <span className="text-xs font-[650] px-[9px] py-0.5 rounded-full bg-background-700 border border-background-600 text-text-700 tabular-nums">
              {total}
            </span>
          </div>
          <p className="mt-[5px] mb-0 text-[13px] text-text-700">
            Track every customer from first lead to confirmed order.
          </p>
        </div>
        <div className="flex-1" />
        <div className="flex items-center gap-2.5">
          {/* Export | Import: joined segmented pair */}
          {can('customers.export') && (
            <div className="inline-flex rounded-[10px] border border-background-500 bg-background-800 overflow-hidden shadow-sm">
              <button
                onClick={() => toast.success('Export feature coming soon!')}
                className="inline-flex items-center gap-1.5 px-3.5 py-[8px] text-[13px] font-medium text-text-900 hover:bg-background-700 transition-colors"
              >
                <Download className="h-3.5 w-3.5 text-text-700" />
                <span className="hidden sm:inline">Export</span>
              </button>
              <div className="w-px self-stretch bg-background-500" />
              <button
                onClick={() => toast.success('Import feature coming soon!')}
                className="inline-flex items-center gap-1.5 px-3.5 py-[8px] text-[13px] font-medium text-text-900 hover:bg-background-700 transition-colors"
              >
                <Upload className="h-3.5 w-3.5 text-text-700" />
                <span className="hidden sm:inline">Import</span>
              </button>
            </div>
          )}

          {/* Add Customer: raised accent button with frosted icon square */}
          {can('customers.add') && (
            <button
              onClick={() => setIsCustomerModalOpen(true)}
              className="btn-raised-accent inline-flex items-center gap-2 px-3.5 py-[7px] rounded-[10px] text-[13px] font-semibold"
            >
              <span className="w-5 h-5 rounded-md bg-white/20 backdrop-blur-[2px] flex items-center justify-center shrink-0">
                <Plus className="h-3.5 w-3.5" strokeWidth={2.5} />
              </span>
              Add Customer
            </button>
          )}
        </div>
      </div>

      {/* Project type: Kitchen / Wardrobe */}
      <div className="flex items-center gap-2 flex-wrap mb-2.5" role="group" aria-label="Project type">
        <span className="text-[11px] font-semibold tracking-[0.07em] uppercase text-text-500 mr-0.5">Project type</span>
        {projectTypeChips.map((c) => {
          const active = (filters.projectType ?? undefined) === c.value;
          return (
            <button
              key={c.label}
              type="button"
              aria-pressed={active}
              onClick={() => setProjectType(c.value)}
              className={`px-3 py-1.5 rounded-[9px] text-[12.5px] border transition-colors ${
                active
                  ? 'border-primary-600 text-primary-600 font-semibold'
                  : 'border-background-600 bg-background-800 text-text-700 hover:border-background-500 hover:text-text-900 font-medium'
              }`}
              style={active ? { background: 'color-mix(in oklab, var(--color-primary-600) 16%, transparent)' } : undefined}
            >
              {c.label}
            </button>
          );
        })}
      </div>

      {/* Pipeline stage chips */}
      <div className="flex gap-2 flex-wrap mb-2.5">
        <button
          onClick={() => setStage(undefined)}
          className="flex items-center gap-2 px-[13px] py-2 rounded-[11px] border transition-colors"
          style={
            activeStage === 'all'
              ? {
                  borderColor: 'var(--color-primary-600)',
                  background: 'color-mix(in oklab, var(--color-primary-600) 16%, transparent)',
                }
              : { borderColor: 'var(--color-background-600)', background: 'var(--color-background-800)' }
          }
        >
          <span
            className={`text-[12.5px] whitespace-nowrap ${
              activeStage === 'all' ? 'font-semibold text-text-900' : 'font-medium text-text-700'
            }`}
          >
            All Customers
          </span>
          <span
            className={`text-[13px] font-[650] tabular-nums ${
              activeStage === 'all' ? 'text-primary-600' : 'text-text-900'
            }`}
          >
            {total}
          </span>
        </button>
        {STAGE_META.map((m) => {
          const count = (stats?.[m.statsKey] as number) ?? 0;
          const active = activeStage === m.status;
          return (
            <button
              key={m.status}
              onClick={() => setStage(m.status)}
              className="flex items-center gap-2 px-[13px] py-2 rounded-[11px] border transition-colors"
              style={
                active
                  ? {
                      borderColor: 'var(--color-primary-600)',
                      background: 'color-mix(in oklab, var(--color-primary-600) 16%, transparent)',
                    }
                  : { borderColor: 'var(--color-background-600)', background: 'var(--color-background-800)' }
              }
            >
              <span
                className="w-[7px] h-[7px] rounded-full shrink-0"
                style={{ background: `var(--st-${m.st}-fg)` }}
              />
              <span
                className={`text-[12.5px] whitespace-nowrap ${
                  active ? 'font-semibold text-text-900' : count === 0 ? 'font-medium text-text-500' : 'font-medium text-text-700'
                }`}
              >
                {m.label}
              </span>
              <span
                className={`text-[13px] font-[650] tabular-nums ${
                  active ? 'text-primary-600' : count === 0 ? 'text-text-500' : 'text-text-900'
                }`}
              >
                {count}
              </span>
            </button>
          );
        })}
      </div>

      {/* Stage distribution bar */}
      {total > 0 && segments.length > 0 && (
        <div className="flex gap-0.5 h-1.5 rounded-full overflow-hidden mx-0.5 mb-5">
          {segments.map((m) => (
            <div
              key={m.status}
              title={`${m.label} · ${m.count}`}
              style={{ width: `${(m.count / total) * 100}%`, background: `var(--st-${m.st}-fg)` }}
            />
          ))}
        </div>
      )}

      {/* Table card */}
      <CustomerList
        filters={filters}
        onFiltersChange={setFilters}
        onResetFilters={handleResetFilters}
        selectedCustomers={selectedCustomers}
        onSelectionChange={setSelectedCustomers}
        onBulkDelete={can('customers.delete') ? () => setBulkDeleteConfirm(true) : undefined}
        onBulkStatusChange={can('customers.change_stage') ? (s) => setBulkStatusChange(s) : undefined}
      />

      {/* Bulk Delete Confirmation */}
      <ConfirmDialog
        isOpen={bulkDeleteConfirm}
        onClose={() => setBulkDeleteConfirm(false)}
        onConfirm={handleBulkDelete}
        title="Delete Multiple Customers"
        message={`Are you sure you want to delete ${selectedCustomers.length} customer(s)? This action cannot be undone.`}
        confirmText="Delete All"
        type="danger"
      />

      {/* Bulk status change — one mandatory note, written to every selected timeline */}
      <StatusChangeModal
        isOpen={bulkStatusChange !== null}
        onClose={() => setBulkStatusChange(null)}
        onConfirm={handleBulkStatusChange}
        targetStatus={bulkStatusChange}
        count={selectedCustomers.length}
        isSubmitting={isSavingStatus}
        // With one row ticked this is an ordinary single change: the design PDF can be uploaded here.
        customerId={selectedCustomers.length === 1 ? selectedCustomers[0] : undefined}
        currentStatus={
          selectedCustomers.length === 1
            ? pageData?.content?.find((c) => c.id === selectedCustomers[0])?.status
            : undefined
        }
        // One row ticked: a customer with Kitchen and Wardrobe gets a designer picker per design.
        customerProjectTypes={
          selectedCustomers.length === 1
            ? pageData?.content?.find((c) => c.id === selectedCustomers[0])?.projectTypes
            : undefined
        }
      />

      {/* Customer Form Modal */}
      <CustomerFormModal
        isOpen={isCustomerModalOpen}
        onClose={() => setIsCustomerModalOpen(false)}
        onSuccess={() => {
          dispatch(customersAPI.util.invalidateTags([{ type: 'Customers', id: 'PAGE' }]));
          setFilters((prev) => ({ ...prev, page: 0 }));
        }}
      />
    </div>
  );
}

export default CustomersPage;
