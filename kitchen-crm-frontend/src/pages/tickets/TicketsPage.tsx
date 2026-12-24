/**
 * Tickets: bugs in the CRM and wishes for new features. Staff see their own (or everyone's with
 * "See all tickets"); the administrator sees and works on all of them. A dot marks a ticket with
 * something new since it was last opened.
 */
import { useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { MessageSquare, Plus, Search } from 'lucide-react';
import { useGetTicketsQuery } from '@/features/tickets/ticketsAPI';
import { filterRows, isOpen, type ListFilter } from '@/features/tickets/ticketRules';
import { KindPill, StatusPill } from '@/features/tickets/components/TicketBits';
import type { TicketKind, TicketRow } from '@/features/tickets/types';
import { FilterChips } from '@/components/shared/FilterChips';
import { FIELD, Panel } from '@/features/attendance/components/MonthSwitcher';
import { fmtReminderDateTime } from '@/utils/reminderFormat';
import { getTicketRoute, ROUTES } from '@/routes/routes.config';

const KIND_CHOICES: { key: TicketKind | ''; label: string }[] = [
  { key: '', label: 'Bugs and features' },
  { key: 'BUG', label: 'Bugs' },
  { key: 'FEATURE', label: 'New features' },
];

function TicketCard({ row, showRaiser }: { row: TicketRow; showRaiser: boolean }) {
  return (
    <Link
      to={getTicketRoute(row.id)}
      className="block px-4 py-3 border-b border-background-600 last:border-b-0 hover:bg-background-700 transition-colors"
    >
      <div className="flex items-start gap-2">
        {row.unread && (
          <span className="mt-[7px] w-[8px] h-[8px] rounded-full bg-primary-600 shrink-0" title="Something new">
            <span className="sr-only">Something new.</span>
          </span>
        )}
        <div className="min-w-0 flex-1">
          <div className={`text-[13.5px] text-text-900 [overflow-wrap:anywhere] ${row.unread ? 'font-semibold' : 'font-medium'}`}>
            <span className="text-text-500 tabular-nums">#{row.id}</span> {row.title}
          </div>
          <div className="mt-1.5 flex flex-wrap items-center gap-1.5">
            <StatusPill status={row.status} closedHow={row.closedHow} />
            <KindPill kind={row.kind} />
            {row.priority === 'HIGH' && isOpen(row.status) && (
              <span
                className="inline-flex items-center h-[22px] px-2 rounded-full text-[11.5px] font-semibold"
                style={{ background: 'var(--st-lost-bg)', color: 'var(--st-lost-fg)' }}
              >
                High priority
              </span>
            )}
          </div>
          <div className="mt-1.5 text-[12px] text-text-500 flex flex-wrap items-center gap-x-2 gap-y-0.5">
            {showRaiser && <span>By {row.raisedByName ?? 'someone'}</span>}
            <span>
              {row.lastActivityByName ? `${row.lastActivityByName}, ` : ''}
              {fmtReminderDateTime(row.lastActivityAt)}
            </span>
            {row.notes > 0 && (
              <span className="inline-flex items-center gap-1">
                <MessageSquare size={12} />
                {row.notes}
              </span>
            )}
          </div>
        </div>
      </div>
    </Link>
  );
}

export default function TicketsPage() {
  const navigate = useNavigate();
  const { data, isLoading, isError, refetch } = useGetTicketsQuery(undefined, { refetchOnMountOrArgChange: true });
  const [show, setShow] = useState<ListFilter>('OPEN');
  const [kind, setKind] = useState<TicketKind | ''>('');
  const [search, setSearch] = useState('');

  const rows = useMemo(() => data?.rows ?? [], [data]);
  const shown = useMemo(() => filterRows(rows, show, kind, search), [rows, show, kind, search]);
  const count = (f: ListFilter) => filterRows(rows, f, kind, '').length;

  const subtitle = data?.admin
    ? 'Bugs and ideas from your staff. Work on them, then send them back to be verified.'
    : data?.all
      ? 'Report a bug in the CRM or ask for a new feature. You can read everyone’s tickets and act on your own.'
      : 'Report a bug in the CRM or ask for a new feature, and confirm when it is fixed.';

  return (
    <div className="w-full">
      <div className="mb-[18px] flex flex-wrap items-start gap-3">
        <div className="min-w-0 flex-1">
          <h1 className="m-0 text-[22px] font-[650] tracking-[-0.01em] text-text-900">Tickets</h1>
          <p className="mt-[5px] mb-0 text-[13px] text-text-700">{subtitle}</p>
        </div>
        <button
          type="button"
          onClick={() => navigate(ROUTES.TICKET_NEW)}
          className="btn-raised-accent inline-flex items-center gap-1.5 h-[38px] px-4 rounded-[11px] text-[13px] font-semibold shrink-0"
        >
          <Plus size={16} />
          New ticket
        </button>
      </div>

      <div className="flex flex-col gap-3 mb-4">
        <FilterChips
          items={[
            { key: 'OPEN', label: 'Open', st: 'lead', count: count('OPEN') },
            { key: 'TO_VERIFY', label: 'To verify', st: 'nego', count: count('TO_VERIFY') },
            { key: 'CLOSED', label: 'Closed', st: 'confirmed', count: count('CLOSED') },
            { key: 'ALL', label: 'All', count: count('ALL') },
          ]}
          value={show}
          onChange={(k) => setShow(k as ListFilter)}
        />
        <div className="flex flex-wrap items-center gap-2">
          <div className="relative flex-1 min-w-[200px] max-w-[360px]">
            <Search size={15} className="absolute left-3 top-1/2 -translate-y-1/2 text-text-500 pointer-events-none" />
            <input
              type="search"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder={data?.all ? 'Search title, number or person' : 'Search title or number'}
              aria-label="Search tickets"
              className={`${FIELD} w-full pl-9`}
            />
          </div>
          <select
            value={kind}
            onChange={(e) => setKind(e.target.value as TicketKind | '')}
            aria-label="Kind of ticket"
            className={`${FIELD} pr-8`}
          >
            {KIND_CHOICES.map((c) => (
              <option key={c.key || 'all'} value={c.key}>
                {c.label}
              </option>
            ))}
          </select>
        </div>
      </div>

      <Panel>
        {isLoading ? (
          <div className="py-10 text-center text-[13px] text-text-500">Loading…</div>
        ) : isError ? (
          <div className="py-10 text-center text-[13px] text-text-700">
            The tickets could not be loaded.{' '}
            <button type="button" onClick={() => void refetch()} className="text-primary-600 font-medium hover:underline">
              Try again
            </button>
          </div>
        ) : shown.length === 0 ? (
          <div className="py-10 px-4 text-center text-[13px] text-text-500">
            {rows.length === 0
              ? 'No tickets yet. Found a bug or have an idea? Tap “New ticket”.'
              : 'No tickets match.'}
          </div>
        ) : (
          <div>
            {shown.map((r) => (
              <TicketCard key={r.id} row={r} showRaiser={!!data?.all} />
            ))}
          </div>
        )}
      </Panel>
    </div>
  );
}
