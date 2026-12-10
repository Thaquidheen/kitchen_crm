import React from 'react';
import { fromClock12, toClock12 } from '../attendanceRules';

const SELECT =
  'h-[36px] px-2 rounded-[10px] border border-background-600 bg-background-900 text-text-900 text-[13px] outline-none focus:border-primary-600 transition-colors tabular-nums disabled:opacity-50';

const HOURS = Array.from({ length: 12 }, (_, i) => i + 1);
const MINUTES = Array.from({ length: 60 }, (_, i) => i);

/**
 * A time picked in 12-hour form (hour, minutes, AM/PM), whatever the phone or computer is set to:
 * the browser's own time box shows 24-hour on some. The value is still "HH:mm" (what the forms
 * send), '' for none; with allowEmpty the hour list starts with "—" to clear it.
 */
export const TimeInput12: React.FC<{
  value: string;
  onChange: (value: string) => void;
  /** Read out for each list, e.g. "Check-in". */
  label: string;
  allowEmpty?: boolean;
  disabled?: boolean;
}> = ({ value, onChange, label, allowEmpty, disabled }) => {
  const parts = toClock12(value);
  // Picking an hour first gives that hour sharp, before noon; the other two lists follow it.
  const set = (next: Partial<NonNullable<typeof parts>>) =>
    onChange(fromClock12({ hour: parts?.hour ?? 9, minute: parts?.minute ?? 0, pm: parts?.pm ?? false, ...next }));
  return (
    <div className="flex items-center gap-1" role="group" aria-label={label}>
      <select
        aria-label={`${label}: hour`}
        className={SELECT}
        value={parts ? String(parts.hour) : ''}
        disabled={disabled}
        onChange={(e) => (e.target.value === '' ? onChange('') : set({ hour: Number(e.target.value) }))}
      >
        {(allowEmpty || !parts) && <option value="">—</option>}
        {HOURS.map((h) => (
          <option key={h} value={String(h)}>
            {h}
          </option>
        ))}
      </select>
      <span className="text-text-500">:</span>
      <select
        aria-label={`${label}: minutes`}
        className={SELECT}
        value={parts ? String(parts.minute) : ''}
        disabled={disabled || !parts}
        onChange={(e) => set({ minute: Number(e.target.value) })}
      >
        {!parts && <option value="">—</option>}
        {MINUTES.map((m) => (
          <option key={m} value={String(m)}>
            {String(m).padStart(2, '0')}
          </option>
        ))}
      </select>
      <select
        aria-label={`${label}: AM or PM`}
        className={SELECT}
        value={parts ? (parts.pm ? 'PM' : 'AM') : ''}
        disabled={disabled || !parts}
        onChange={(e) => set({ pm: e.target.value === 'PM' })}
      >
        {!parts && <option value="">—</option>}
        <option value="AM">AM</option>
        <option value="PM">PM</option>
      </select>
    </div>
  );
};
