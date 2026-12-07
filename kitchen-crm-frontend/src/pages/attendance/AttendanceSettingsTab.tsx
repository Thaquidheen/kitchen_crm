/**
 * "Settings" (administrator only): the day attendance started, office hours, when a check-in counts
 * as late, how short a day is a half day, the weekly off, the holidays, and where the office is
 * (check-ins further away show as outside the office). Every day is worked out from these when it
 * is read, so a change here also changes how past days read.
 */
import React, { useState } from 'react';
import toast from 'react-hot-toast';
import { Crosshair, MapPin, Plus, Trash2 } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { ConfirmDialog } from '@/components/shared/ConfirmDialog';
import {
  errorText,
  useAddHolidayMutation,
  useDeleteHolidayMutation,
  useGetAttendanceSettingsQuery,
  useSaveAttendanceRulesMutation,
  useSaveOfficeLocationMutation,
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
import {
  DEFAULT_RADIUS_M,
  fixIssue,
  fmtDistance,
  getPhoneLocation,
  gpsHelp,
  mapsUrl,
  MAX_RADIUS_M,
  MIN_RADIUS_M,
  officeLocationProblem,
  parseLatLngPair,
  phoneKind,
} from '@/features/attendance/location';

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
      <OfficeLocation
        key={`${data.officeLatitude ?? ''}|${data.officeLongitude ?? ''}|${data.officeRadiusMeters ?? ''}`}
        saved={data}
      />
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

/** A fix rougher than this is not good enough to mark the office with. */
const ROUGH_FIX_M = 100;

function OfficeLocation({ saved }: { saved: AttendanceSettings }) {
  const [save, { isLoading: saving }] = useSaveOfficeLocationMutation();
  const isSet = typeof saved.officeLatitude === 'number' && typeof saved.officeLongitude === 'number';
  const [latText, setLatText] = useState(isSet ? String(saved.officeLatitude) : '');
  const [lngText, setLngText] = useState(isSet ? String(saved.officeLongitude) : '');
  const [radiusText, setRadiusText] = useState(String(saved.officeRadiusMeters ?? DEFAULT_RADIUS_M));
  const [locating, setLocating] = useState(false);
  const [removeOpen, setRemoveOpen] = useState(false);
  const [removing, setRemoving] = useState(false);

  /**
   * A pair pasted into either box (as Google Maps copies it) fills both. Only on paste: splitting
   * while someone types "9.93, 7" would move the rest of their typing into the wrong box.
   */
  const pastePair = (e: React.ClipboardEvent<HTMLInputElement>) => {
    const pair = parseLatLngPair(e.clipboardData.getData('text'));
    if (!pair) {return;}
    e.preventDefault();
    setLatText(String(pair.latitude));
    setLngText(String(pair.longitude));
  };

  const useHere = async () => {
    setLocating(true);
    const fix = await getPhoneLocation();
    setLocating(false);
    const issue = fixIssue(fix);
    if (issue !== null || !('latitude' in fix)) {
      const help = gpsHelp(issue ?? 'UNAVAILABLE', phoneKind(navigator.userAgent));
      toast.error(`${help.title}. ${help.steps[0] ?? help.intro}`, { duration: 8000 });
      return;
    }
    setLatText(fix.latitude.toFixed(6));
    setLngText(fix.longitude.toFixed(6));
    if (typeof fix.accuracy === 'number' && fix.accuracy > ROUGH_FIX_M) {
      toast(`This position may be ${fmtDistance(fix.accuracy)} off. Better from a phone with GPS on, inside the office, or paste the point from Google Maps.`, {
        duration: 8000,
      });
    } else {
      toast.success('Filled in with where you are now. Save to keep it.');
    }
  };

  const submit = async () => {
    const problem = officeLocationProblem(latText, lngText, radiusText);
    if (problem) {
      toast.error(problem);
      return;
    }
    try {
      await save({
        latitude: Number(latText.trim()),
        longitude: Number(lngText.trim()),
        radiusMeters: Number(radiusText.trim()),
      }).unwrap();
      toast.success('Office location saved');
    } catch (e) {
      toast.error(errorText(e, 'Could not save the office location'));
    }
  };

  const remove = async () => {
    setRemoving(true);
    try {
      await save({ latitude: null, longitude: null }).unwrap();
      toast.success('Office location removed');
      setRemoveOpen(false);
    } catch (e) {
      toast.error(errorText(e, 'Could not remove the office location'));
    } finally {
      setRemoving(false);
    }
  };

  return (
    <Panel title="Office location">
      <div className="p-4 space-y-4">
        <div className="text-[12.5px] text-text-700">
          Staff phones send their location when they check in and out. A check-in within the radius shows as{' '}
          <b>Office</b>; further away as <b>Outside office</b> with the distance. Nobody is stopped from checking in:
          without GPS the day is marked <b>No location</b>.
        </div>
        {isSet ? (
          <div className="flex items-center gap-2 text-[12.5px] text-text-700 flex-wrap">
            <MapPin size={14} className="text-text-500" />
            Set to
            <a
              className="text-primary-600 hover:underline tabular-nums"
              href={mapsUrl(saved.officeLatitude as number, saved.officeLongitude as number)}
              target="_blank"
              rel="noopener noreferrer"
            >
              {(saved.officeLatitude as number).toFixed(6)}, {(saved.officeLongitude as number).toFixed(6)}
            </a>
            within {fmtDistance(saved.officeRadiusMeters ?? DEFAULT_RADIUS_M)}
          </div>
        ) : (
          <div className="text-[12.5px] text-text-500">
            Not set yet: check-ins keep their location but are not marked office or outside.
          </div>
        )}
        <Button
          variant="secondary"
          size="sm"
          onClick={useHere}
          isLoading={locating}
          leftIcon={<Crosshair size={14} />}
        >
          Use my current location
        </Button>
        <div className="grid grid-cols-2 gap-3">
          <label className={LABEL}>
            Latitude
            <input
              className={FIELD}
              inputMode="decimal"
              value={latText}
              onChange={(e) => setLatText(e.target.value)}
              onPaste={pastePair}
              placeholder="e.g. 9.931200"
            />
          </label>
          <label className={LABEL}>
            Longitude
            <input
              className={FIELD}
              inputMode="decimal"
              value={lngText}
              onChange={(e) => setLngText(e.target.value)}
              onPaste={pastePair}
              placeholder="e.g. 76.267300"
            />
          </label>
          <label className={LABEL}>
            Radius (metres)
            <input
              type="number"
              min={MIN_RADIUS_M}
              max={MAX_RADIUS_M}
              step={10}
              inputMode="numeric"
              className={FIELD}
              value={radiusText}
              onChange={(e) => setRadiusText(e.target.value)}
            />
          </label>
        </div>
        <div className="text-[12px] text-text-500">
          Tip: in Google Maps, press and hold on the office, copy the numbers shown and paste them here: both boxes fill.
          GPS inside a building can be 20–50 m off, so keep the radius at {DEFAULT_RADIUS_M} m or more.
        </div>
        <div className="flex justify-end gap-2">
          {isSet && (
            <Button variant="ghost" onClick={() => setRemoveOpen(true)} disabled={saving}>
              Remove
            </Button>
          )}
          <Button onClick={submit} isLoading={saving && !removing}>
            Save office location
          </Button>
        </div>
      </div>

      <ConfirmDialog
        isOpen={removeOpen}
        onClose={() => setRemoveOpen(false)}
        onConfirm={remove}
        isLoading={removing}
        title="Remove the office location?"
        message="Check-ins keep their location, but are no longer marked office or outside until a location is set again."
        confirmText="Remove"
      />
    </Panel>
  );
}
