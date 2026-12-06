import React from 'react';
import { LEAVE_META, LEGEND_ORDER, statusMeta, STATUS_META, stBg as bg, stFg as fg, stColours } from '../attendanceRules';
import type { LeaveStatus } from '../types';

/** A day status as a coloured pill ("Late", "On leave"…); a dash for days with nothing to show. */
export const StatusPill: React.FC<{ status: string | null | undefined; small?: boolean }> = ({ status, small }) => {
  const m = statusMeta(status);
  if (!m.label) {return null;}
  if (!m.st) {return <span className="text-text-500">{m.label}</span>;}
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full font-semibold whitespace-nowrap ${
        small ? 'px-2 py-[2px] text-[11px]' : 'px-2.5 py-[3.5px] text-xs'
      }`}
      style={{ background: bg(m.st), color: fg(m.st) }}
    >
      <span className="w-1.5 h-1.5 rounded-full" style={{ background: fg(m.st) }} />
      {m.label}
    </span>
  );
};

export const LeaveStatusPill: React.FC<{ status: LeaveStatus }> = ({ status }) => {
  const m = LEAVE_META[status] ?? { label: status, st: '' };
  return (
    <span
      className="inline-flex items-center px-2.5 py-[3px] rounded-full text-xs font-semibold whitespace-nowrap"
      style={{ background: bg(m.st), color: fg(m.st) }}
    >
      {m.label}
    </span>
  );
};

/** What each colour and short code means. */
export const StatusLegend: React.FC = () => (
  <div className="flex flex-wrap gap-x-3 gap-y-1.5 text-[11.5px] text-text-700">
    {LEGEND_ORDER.map((s) => {
      const m = STATUS_META[s];
      return (
        <span key={s} className="inline-flex items-center gap-1.5">
          <span
            className="min-w-[26px] h-[18px] px-1 rounded-[5px] text-[10.5px] font-bold inline-flex items-center justify-center"
            style={stColours(m.st)}
          >
            {m.code}
          </span>
          {m.label}
        </span>
      );
    })}
  </div>
);
