import React from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import { monthLabel, shiftMonth } from '../attendanceRules';

/** ‹ December 2026 › — the month a tab shows. Months after the current one have nothing to show. */
export const MonthSwitcher: React.FC<{
  month: string;
  /** "yyyy-MM" of today: the last month offered, and where "This month" goes. */
  current: string;
  onChange: (month: string) => void;
}> = ({ month, current, onChange }) => {
  const btn =
    'w-8 h-8 rounded-[9px] border border-background-600 bg-background-800 flex items-center justify-center text-text-700 hover:text-text-900 hover:bg-background-700 disabled:opacity-40 disabled:cursor-not-allowed';
  return (
    <div className="flex items-center gap-1.5">
      <button className={btn} onClick={() => onChange(shiftMonth(month, -1))} title="Previous month">
        <ChevronLeft size={16} />
      </button>
      <div className="min-w-[132px] text-center text-[14px] font-semibold text-text-900 tabular-nums">
        {monthLabel(month)}
      </div>
      <button
        className={btn}
        onClick={() => onChange(shiftMonth(month, 1))}
        disabled={month >= current}
        title="Next month"
      >
        <ChevronRight size={16} />
      </button>
      {month !== current && (
        <button
          onClick={() => onChange(current)}
          className="ml-1 text-[12px] font-medium text-primary-600 hover:underline"
        >
          This month
        </button>
      )}
    </div>
  );
};

/** The house panel: a bordered card with an optional heading row. */
export const Panel: React.FC<{ title?: React.ReactNode; right?: React.ReactNode; children: React.ReactNode; className?: string }> = ({
  title,
  right,
  children,
  className,
}) => (
  <div className={`bg-background-800 border border-background-600 rounded-[14px] ${className ?? ''}`}>
    {(title || right) && (
      <div className="flex items-center gap-3 flex-wrap px-4 py-3 border-b border-background-600">
        {title && <div className="text-[13.5px] font-semibold text-text-900">{title}</div>}
        <div className="flex-1" />
        {right}
      </div>
    )}
    {children}
  </div>
);

/** Class of the small plain inputs used on the attendance screens. */
export const FIELD =
  'h-[36px] px-3 rounded-[10px] border border-background-600 bg-background-900 text-text-900 text-[13px] outline-none focus:border-primary-600 transition-colors';
