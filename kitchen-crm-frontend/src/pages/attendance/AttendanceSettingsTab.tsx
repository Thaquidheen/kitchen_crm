/**
 * "Settings" (administrator only): the day attendance started, office hours, when a check-in counts
 * as late, how short a day is a half day, the weekly off, and the holidays. Every day is worked out
 * from these when it is read, so a change here also changes how past days read.
 */
import { useState } from 'react';
import toast from 'react-hot-toast';
import { Plus, Trash2 } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { ConfirmDialog } from '@/components/shared/ConfirmDialog';
import {
  errorText,
  useAddHolidayMutation,
  useDeleteHolidayMutation,
  useGetAttendanceSettingsQuery,
  useSaveAttendanceRulesMutation,
} from '@/features/attendance/attendanceAPI';
import {
  DAYS_OF_WEEK,
  dayOfWeekLabel,
  DEFAULT_RULES,
  fmtDate,
  rulesProblem,
  startDateProblem,
  toHHmm,
} from '@/features/attendance/attendanceRules';
import type { AttendanceRules, AttendanceSettings, DayOfWeekName, Holiday } from '@/features/attendance/types';
import { FIELD, Panel } from '@/features/attendance/components/MonthSwitcher';

const LABEL = 'flex flex-col gap-1 text-[12px] text-text-700';

export function AttendanceSettingsTab() {
  const { data, isLoading, isError } = useGetAttendanceSettingsQuery();

  if (isError) {
    return <Panel><div className="py-10 text-center text-[13px] text-text-700">The office rules could not be loaded.</div></Panel>;
  }
  if (isLoading || !data) {
    return <Panel><div className="py-10 text-center text-[13px] text-text-500">Loading…</div></Panel>;
  }

  return (
    <div className="grid gap-4 lg:grid-cols-2 items-start">
      {/* Keyed on what is saved, so the form starts again from the server's answer after every save. */}
      <RulesForm
        key={`${data.startDate}|${data.officeStart}|${data.officeEnd}|${data.lateAfterMinutes}|${data.halfDayHours}|${(data.weeklyOff ?? []).join(',')}`}
        saved={data}
      />
      <Holidays holidays={data.holidays ?? []} />
    </div>
  );
}

function RulesForm({ saved }: { saved: AttendanceSettings }) {
  const [save, { isLoading: saving }] = useSaveAttendanceRulesMutation();
  const [officeStart, setOfficeStart] = useState(toHHmm(saved.officeStart) || DEFAULT_RULES.officeStart);
  const [officeEnd, setOfficeEnd] = useState(toHHmm(saved.officeEnd) || DEFAULT_RULES.officeEnd);
  // Numbers are typed as text so a half-typed value does not jump back to 0.
  const [lateText, setLateText] = useState(String(saved.lateAfterMinutes ?? DEFAULT_RULES.lateAfterMinutes));
  const [halfText, setHalfText] = useState(String(saved.halfDayHours ?? DEFAULT_RULES.halfDayHours));
  const [weeklyOff, setWeeklyOff] = useState<DayOfWeekName[]>(saved.weeklyOff ?? []);
  const [startDate, setStartDate] = useState(saved.startDate ?? '');

  // Kept in Monday-to-Sunday order whatever order they were ticked in.
  const toggleDay = (d: DayOfWeekName) =>
    setWeeklyOff((w) => DAYS_OF_WEEK.filter((x) => (x === d ? !w.includes(d) : w.includes(x))));

  const submit = async () => {
    if (lateText.trim() === '' || halfText.trim() === '') {
      toast.error('Fill in every rule');
      return;
    }
    const rules: AttendanceRules = {
      officeStart,
      officeEnd,
      lateAfterMinutes: Number(lateText),
      halfDayHours: Number(halfText),
      weeklyOff,
      // The server keeps an unchanged automatic start following the first check-in.
      startDate,
    };
    const problem = startDateProblem(startDate, saved.today) ?? rulesProblem(rules);
    if (problem) {
      toast.error(problem);
      return;
    }
    try {
      await save(rules).unwrap();
      toast.success('Office rules saved');
    } catch (e) {
      toast.error(errorText(e, 'Could not save the office rules'));
    }
  };

  return (
    <Panel title="Office rules">
      <div className="p-4 space-y-4">
        <div>
          <label className={`${LABEL} max-w-[220px]`}>
            Attendance started on
            <input
              type="date"
              className={FIELD}
              value={startDate}
              max={saved.today}
              onChange={(e) => setStartDate(e.target.value)}
            />
          </label>
          <div className="text-[12px] text-text-500 mt-1.5">
            Days before this date are not counted for anybody (shown as a dash, never absent).
            {saved.startDateSet ? '' : ' Not chosen yet: it is the first day anybody checked in.'}
          </div>
        </div>
        <div className="grid grid-cols-2 gap-3">
          <label className={LABEL}>
            Office opens
            <input type="time" className={FIELD} value={officeStart} onChange={(e) => setOfficeStart(e.target.value)} />
          </label>
          <label className={LABEL}>
            Office closes
            <input type="time" className={FIELD} value={officeEnd} onChange={(e) => setOfficeEnd(e.target.value)} />
          </label>
          <label className={LABEL}>
            Late after (minutes)
            <input
              type="number"
              min={0}
              max={240}
              step={1}
              inputMode="numeric"
              className={FIELD}
              value={lateText}
              onChange={(e) => setLateText(e.target.value)}
            />
          </label>
          <label className={LABEL}>
            Half day under (hours)
            <input
              type="number"
              min={1}
              max={12}
              step={1}
              inputMode="numeric"
              className={FIELD}
              value={halfText}
              onChange={(e) => setHalfText(e.target.value)}
            />
          </label>
        </div>
        <div className="text-[12px] text-text-500">
          A check-in more than {lateText || '0'} minutes after {officeStart || '—'} counts as late; a day with fewer
          than {halfText || '0'} hours between check-in and check-out counts as a half day.
        </div>
        <div>
          <div className="text-[12px] text-text-700 mb-1.5">Weekly off</div>
          <div className="flex flex-wrap gap-2">
            {DAYS_OF_WEEK.map((d) => {
              const on = weeklyOff.includes(d);
              return (
                <label
                  key={d}
                  className="inline-flex items-center gap-1.5 px-2.5 h-[32px] rounded-[9px] border text-[12.5px] text-text-900 cursor-pointer"
                  style={
                    on
                      ? { borderColor: 'var(--color-primary-600)', background: 'color-mix(in oklab, var(--color-primary-600) 16%, transparent)' }
                      : { borderColor: 'var(--color-background-600)' }
                  }
                >
                  <input type="checkbox" checked={on} onChange={() => toggleDay(d)} />
                  {dayOfWeekLabel(d)}
                </label>
              );
            })}
          </div>
        </div>
        <div className="flex justify-end">
          <Button onClick={submit} isLoading={saving}>
            Save rules
          </Button>
        </div>
      </div>
    </Panel>
  );
}

function Holidays({ holidays }: { holidays: Holiday[] }) {
  const [addHoliday, { isLoading: adding }] = useAddHolidayMutation();
  const [deleteHoliday, { isLoading: deleting }] = useDeleteHolidayMutation();
  const [date, setDate] = useState('');
  const [name, setName] = useState('');
  const [removeTarget, setRemoveTarget] = useState<Holiday | null>(null);
  const sorted = [...holidays].sort((a, b) => b.date.localeCompare(a.date));

  const add = async () => {
    if (!date) {
      toast.error('Pick the date of the holiday');
      return;
    }
    if (!name.trim()) {
      toast.error('Give the holiday a name');
      return;
    }
    try {
      await addHoliday({ date, name: name.trim() }).unwrap();
      toast.success('Holiday added');
      setDate('');
      setName('');
    } catch (e) {
      toast.error(errorText(e, 'Could not add the holiday'));
    }
  };

  const remove = async () => {
    if (!removeTarget) {return;}
    try {
      await deleteHoliday(removeTarget.id).unwrap();
      toast.success('Holiday removed');
      setRemoveTarget(null);
    } catch (e) {
      toast.error(errorText(e, 'Could not remove the holiday'));
    }
  };

  return (
    <Panel title="Holidays">
      <div className="p-4 space-y-3">
        <div className="flex gap-2 flex-wrap items-end">
          <label className={LABEL}>
            Date
            <input type="date" className={FIELD} value={date} onChange={(e) => setDate(e.target.value)} />
          </label>
          <label className={`${LABEL} flex-1 min-w-[160px]`}>
            Name
            <input className={FIELD} value={name} maxLength={120} onChange={(e) => setName(e.target.value)} placeholder="e.g. Onam" />
          </label>
          <Button onClick={add} isLoading={adding} leftIcon={<Plus size={14} />} size="sm" className="h-[36px]">
            Add
          </Button>
        </div>
        {sorted.length === 0 ? (
          <div className="text-[13px] text-text-500 py-2">No holidays yet.</div>
        ) : (
          <div className="divide-y divide-background-600 border-t border-background-600">
            {sorted.map((h) => (
              <div key={h.id} className="flex items-center gap-3 py-2">
                <div className="w-[130px] text-[12.5px] text-text-700 tabular-nums">{fmtDate(h.date)}</div>
                <div className="flex-1 text-[13px] font-medium text-text-900">{h.name}</div>
                <button
                  onClick={() => setRemoveTarget(h)}
                  title="Remove holiday"
                  className="w-8 h-8 rounded-lg flex items-center justify-center text-text-500 hover:text-error hover:bg-background-700"
                >
                  <Trash2 size={15} />
                </button>
              </div>
            ))}
          </div>
        )}
      </div>

      <ConfirmDialog
        isOpen={!!removeTarget}
        onClose={() => setRemoveTarget(null)}
        onConfirm={remove}
        isLoading={deleting}
        title="Remove this holiday?"
        message={removeTarget ? `${removeTarget.name} on ${fmtDate(removeTarget.date)} will be a normal working day again.` : ''}
        confirmText="Remove"
      />
    </Panel>
  );
}
