/**
 * Service: customer complaints after sales. A customer calls, a staff member registers it here,
 * and it goes Open → In progress → Resolved. Open first; search by customer, phone, place or what
 * is wrong.
 */
import { useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Plus, Search } from 'lucide-react';
import { useGetComplaintsQuery } from '@/features/service/serviceAPI';
import { matches } from '@/features/service/serviceRules';
import { ComplaintRows } from '@/features/service/components/ComplaintBits';
import type { ComplaintStatus } from '@/features/service/types';
import { FilterChips } from '@/components/shared/FilterChips';
import { FIELD, Panel } from '@/features/attendance/components/MonthSwitcher';
import { getNewComplaintRoute } from '@/routes/routes.config';
import { usePermissions } from '@/features/permissions/usePermissions';
import { NoAccess } from '@/features/permissions/NoAccess';

type Show = ComplaintStatus | 'ALL';

export default function ServicePage() {
  const navigate = useNavigate();
  const { can, ready } = usePermissions();
  const allowed = can('service.view');
  const { data, isLoading, isError, refetch } = useGetComplaintsQuery(undefined, {
    skip: !ready || !allowed,
    refetchOnMountOrArgChange: true,
    pollingInterval: 60000,
  });
  const [show, setShow] = useState<Show>('OPEN');
  const [search, setSearch] = useState('');

  const rows = useMemo(() => data?.rows ?? [], [data]);
  const shown = useMemo(
    () => rows.filter((r) => (show === 'ALL' || r.status === show) && matches(r, search)),
    [rows, show, search],
  );

  if (ready && !allowed) {
    return <NoAccess what="Service" />;
  }

  return (
    <div className="w-full">
      <div className="mb-[18px] flex flex-wrap items-start gap-3">
        <div className="min-w-0 flex-1">
          <h1 className="m-0 text-[22px] font-[650] tracking-[-0.01em] text-text-900">Service</h1>
          <p className="mt-[5px] mb-0 text-[13px] text-text-700">
            Customer complaints after the work is done. Register one when a customer calls, then follow it until it is resolved.
          </p>
        </div>
        {data?.canEdit && (
          <button
            type="button"
            onClick={() => navigate(getNewComplaintRoute())}
            className="btn-raised-accent inline-flex items-center gap-1.5 h-[38px] px-4 rounded-[11px] text-[13px] font-semibold shrink-0"
          >
            <Plus size={16} />
            Register complaint
          </button>
        )}
      </div>

      <div className="flex flex-col gap-3 mb-4">
        <FilterChips
          items={[
            { key: 'OPEN', label: 'Open', st: 'lost', count: data?.open ?? 0 },
            { key: 'IN_PROGRESS', label: 'In progress', st: 'nego', count: data?.inProgress ?? 0 },
            { key: 'RESOLVED', label: 'Resolved', st: 'confirmed', count: data?.resolved ?? 0 },
            { key: 'ALL', label: 'All', count: rows.length },
          ]}
          value={show}
          onChange={(k) => setShow(k as Show)}
        />
        <div className="relative w-full sm:max-w-[400px]">
          <Search size={15} className="absolute left-3 top-1/2 -translate-y-1/2 text-text-500 pointer-events-none" />
          <input
            type="search"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search customer, phone, place or problem"
            aria-label="Search complaints"
            className={`${FIELD} w-full pl-9`}
          />
        </div>
      </div>

      <Panel>
        {isLoading || !ready ? (
          <div className="py-10 text-center text-[13px] text-text-500">Loading…</div>
        ) : isError ? (
          <div className="py-10 text-center text-[13px] text-text-700">
            The complaints could not be loaded.{' '}
            <button type="button" onClick={() => void refetch()} className="text-primary-600 font-medium hover:underline">
              Try again
            </button>
          </div>
        ) : shown.length === 0 ? (
          <div className="py-10 px-4 text-center text-[13px] text-text-500">
            {rows.length === 0
              ? 'No complaints yet. When a customer calls with a problem, tap “Register complaint”.'
              : search
                ? 'No complaints match.'
                : show === 'OPEN'
                  ? 'Nothing open. Every complaint is being worked on or resolved.'
                  : 'None here.'}
          </div>
        ) : (
          <ComplaintRows rows={shown} />
        )}
      </Panel>
    </div>
  );
}
