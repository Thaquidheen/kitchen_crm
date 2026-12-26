/** The customer page's Service tab: this customer's complaints, and registering a new one for them. */
import { useNavigate } from 'react-router-dom';
import { Plus } from 'lucide-react';
import { useGetComplaintsQuery } from '../serviceAPI';
import { ComplaintRows } from './ComplaintBits';
import { getNewComplaintRoute } from '@/routes/routes.config';

export function CustomerServiceTab({ customerId }: { customerId: number }) {
  const navigate = useNavigate();
  const { data, isLoading, isError, refetch } = useGetComplaintsQuery({ customerId }, { refetchOnMountOrArgChange: true });
  const rows = data?.rows ?? [];
  return (
    <div className="bg-background-800 border border-background-600 rounded-[14px] overflow-hidden">
      <div className="flex flex-wrap items-center gap-2 px-4 py-3 border-b border-background-600">
        <div className="min-w-0 flex-1">
          <div className="text-[14px] font-semibold text-text-900">Service complaints</div>
          {data && (
            <div className="text-[12px] text-text-600">
              {data.open} open · {data.inProgress} in progress · {data.resolved} resolved
            </div>
          )}
        </div>
        {data?.canEdit && (
          <button
            type="button"
            onClick={() => navigate(getNewComplaintRoute(customerId))}
            className="btn-raised-accent inline-flex items-center gap-1.5 h-[34px] px-3.5 rounded-[10px] text-[12.5px] font-semibold"
          >
            <Plus size={15} />
            Register complaint
          </button>
        )}
      </div>
      {isLoading ? (
        <div className="py-8 text-center text-[13px] text-text-500">Loading…</div>
      ) : isError ? (
        <div className="py-8 text-center text-[13px] text-text-700">
          The complaints could not be loaded.{' '}
          <button type="button" onClick={() => void refetch()} className="text-primary-600 font-medium hover:underline">
            Try again
          </button>
        </div>
      ) : rows.length === 0 ? (
        <div className="py-8 px-4 text-center text-[13px] text-text-500">No complaints from this customer.</div>
      ) : (
        <ComplaintRows rows={rows} withCustomer={false} />
      )}
    </div>
  );
}
