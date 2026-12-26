/** Small pieces shared by the Service screens: the status pill and the list of complaints. */
import { Link } from 'react-router-dom';
import { MessageSquare, Phone } from 'lucide-react';
import { CATEGORY_LABEL, STATUS_LABEL, STATUS_ST, telOf } from '../serviceRules';
import type { ComplaintRow, ComplaintStatus } from '../types';
import { ProjectTypeTags } from '@/features/customers/components/ProjectTypeTags';
import { fmtReminderDateTime } from '@/utils/reminderFormat';
import { getComplaintRoute } from '@/routes/routes.config';

export function ComplaintStatusPill({ status }: { status: ComplaintStatus }) {
  const st = STATUS_ST[status] ?? 'draft';
  return (
    <span
      className="inline-flex items-center gap-1.5 h-[22px] px-2.5 rounded-full text-[11.5px] font-semibold whitespace-nowrap"
      style={{ background: `var(--st-${st}-bg)`, color: `var(--st-${st}-fg)` }}
    >
      <span className="w-1.5 h-1.5 rounded-full" style={{ background: `var(--st-${st}-fg)` }} />
      {STATUS_LABEL[status] ?? status}
    </span>
  );
}

/** One complaint per row: who, what is wrong, where it stands. {@code withCustomer}: show whose it is. */
export function ComplaintRows({ rows, withCustomer = true }: { rows: ComplaintRow[]; withCustomer?: boolean }) {
  return (
    <ul className="m-0 p-0 list-none divide-y divide-background-600">
      {rows.map((r) => {
        const tel = telOf(r.customerPhone);
        return (
          <li key={r.id} className="flex items-start gap-3 px-3 sm:px-4 py-3 hover:bg-background-700/50 transition-colors">
            <Link to={getComplaintRoute(r.id)} className="min-w-0 flex-1 no-underline">
              <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
                <span className="text-[12px] text-text-500 tabular-nums">#{r.id}</span>
                <ComplaintStatusPill status={r.status} />
                {r.projectType && <ProjectTypeTags types={[r.projectType]} />}
                <span className="text-[11.5px] text-text-600">{CATEGORY_LABEL[r.category] ?? r.category}</span>
              </div>
              <div className="mt-1 text-[13.5px] font-medium text-text-900 break-words">{r.title}</div>
              <div className="mt-0.5 text-[12px] text-text-600 flex flex-wrap gap-x-2 gap-y-0.5">
                {withCustomer && (
                  <span className="font-medium text-text-800">
                    {r.customerName ?? 'Customer'}
                    {r.customerPlace ? ` · ${r.customerPlace}` : ''}
                  </span>
                )}
                <span>
                  {r.status === 'RESOLVED' && r.resolvedAt
                    ? `Resolved ${fmtReminderDateTime(r.resolvedAt)}`
                    : `Registered ${fmtReminderDateTime(r.createdAt)}${r.registeredByName ? ` by ${r.registeredByName}` : ''}`}
                </span>
                {r.notes > 0 && (
                  <span className="inline-flex items-center gap-1">
                    <MessageSquare size={11} /> {r.notes}
                  </span>
                )}
              </div>
            </Link>
            {withCustomer && tel && (
              <a
                href={`tel:${tel}`}
                className="shrink-0 inline-flex items-center justify-center w-9 h-9 rounded-[10px] border border-background-600 text-text-700 hover:bg-background-700"
                title={`Call ${r.customerName ?? 'the customer'}`}
                aria-label={`Call ${r.customerName ?? 'the customer'}`}
              >
                <Phone size={15} />
              </a>
            )}
          </li>
        );
      })}
    </ul>
  );
}
