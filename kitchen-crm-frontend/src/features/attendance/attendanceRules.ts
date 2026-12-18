/**
 * Plain rules of the attendance screens (no React), so they can be unit tested: what each day
 * status looks like, month arithmetic, totals, and the checks a form makes before it asks the
 * server (the server checks everything again — these only save a round trip and say clearly
 * what is wrong).
 *
 * Dates are "yyyy-MM-dd" strings and times "HH:mm" strings from the server clock. Calendar maths
 * goes through Date.UTC so the browser's timezone can never move a day.
 */
import type {
  AttendanceDay,
  AttendanceRules,
  AttendanceTotals,
  CheckLocation,
  CheckPhoto,
  DayOfWeekName,
  DayStatus,
  LeaveRequest,
  LeaveStatus,
  TodayRow,
} from './types';
import { withoutPhoto } from './camera';

/* ---------- Status look ---------- */

export interface StatusMeta {
  label: string;
  /** Short code for the register grid and the Excel sheet. */
  code: string;
  /** Colour token: var(--st-<st>-fg) / var(--st-<st>-bg); '' = no colour. */
  st: string;
}

export const STATUS_META: Record<DayStatus, StatusMeta> = {
  IN: { label: 'Working now', code: 'IN', st: 'quote' },
  PRESENT: { label: 'Present', code: 'P', st: 'confirmed' },
  LATE: { label: 'Late', code: 'L', st: 'potential' },
  HALF_DAY: { label: 'Half day', code: 'HD', st: 'nego' },
  NO_CHECKOUT: { label: 'No check-out', code: 'NC', st: 'follow' },
  ABSENT: { label: 'Absent', code: 'A', st: 'lost' },
  LEAVE: { label: 'Paid leave', code: 'LV', st: 'lead' },
  HALF_LEAVE: { label: 'Paid half-day leave', code: '½LV', st: 'lead' },
  LEAVE_UNPAID: { label: 'Leave without pay', code: 'LOP', st: 'lost' },
  HALF_LEAVE_UNPAID: { label: 'Half-day leave without pay', code: '½LOP', st: 'lost' },
  HOLIDAY: { label: 'Holiday', code: 'H', st: 'design' },
  WEEKLY_OFF: { label: 'Weekly off', code: 'WO', st: 'draft' },
  NOT_IN_YET: { label: 'Not in yet', code: '…', st: 'draft' },
  FUTURE: { label: '', code: '', st: '' },
  BEFORE_START: { label: 'Not counted yet', code: '—', st: '' },
  AFTER_END: { label: 'After leaving', code: '—', st: '' },
};

/** Shown for anything the screens do not know. */
const NO_STATUS: StatusMeta = { label: '—', code: '—', st: '' };

/** Text and fill colour of a status token; '' = plain text, no fill. */
export const stFg = (st: string): string => (st ? `var(--st-${st}-fg)` : 'var(--color-text-500)');
export const stBg = (st: string): string => (st ? `var(--st-${st}-bg)` : 'transparent');
export const stColours = (st: string): { color: string; background: string } => ({ color: stFg(st), background: stBg(st) });

export const statusMeta = (status: string | null | undefined): StatusMeta =>
  (status && STATUS_META[status as DayStatus]) || NO_STATUS;

/** The legend under the register, in the order people read a month. */
export const LEGEND_ORDER: DayStatus[] = [
  'PRESENT',
  'LATE',
  'HALF_DAY',
  'NO_CHECKOUT',
  'ABSENT',
  'LEAVE',
  'HALF_LEAVE',
  'LEAVE_UNPAID',
  'HALF_LEAVE_UNPAID',
  'HOLIDAY',
  'WEEKLY_OFF',
  'IN',
  'NOT_IN_YET',
];

/** A day the person worked (checked in), whatever else is flagged on it. */
export const WORKED: ReadonlySet<string> = new Set(['IN', 'PRESENT', 'LATE', 'HALF_DAY', 'NO_CHECKOUT']);

/** A full day worked, as the server's "present" total counts it: half days are counted apart. */
export const FULL_DAY: ReadonlySet<string> = new Set(['IN', 'PRESENT', 'LATE', 'NO_CHECKOUT']);

/** A day on approved leave, paid or not, whole or half. */
export const ON_LEAVE: ReadonlySet<string> = new Set(['LEAVE', 'HALF_LEAVE', 'LEAVE_UNPAID', 'HALF_LEAVE_UNPAID']);

/** Leave without pay: approved leave beyond the month's paid leave days. */
export const LOSS_OF_PAY_LEAVE: ReadonlySet<string> = new Set(['LEAVE_UNPAID', 'HALF_LEAVE_UNPAID']);

/** What a leave day cost of the month's paid leave days, for the register's day dialog; '' for other days. */
export const leaveDayText = (status: string | null | undefined): string => {
  switch (status) {
    case 'LEAVE':
      return "Paid leave: one of the month's paid leave days.";
    case 'HALF_LEAVE':
      return "Paid half-day leave: half of one of the month's paid leave days.";
    case 'LEAVE_UNPAID':
      return "Leave without pay: the month's paid leave days were used up before this day.";
    case 'HALF_LEAVE_UNPAID':
      return 'Half-day leave without pay: less than half a paid leave day was left for it.';
    default:
      return '';
  }
};

export const LEAVE_META: Record<LeaveStatus, { label: string; st: string }> = {
  PENDING: { label: 'Waiting', st: 'potential' },
  APPROVED: { label: 'Approved', st: 'confirmed' },
  REFUSED: { label: 'Refused', st: 'lost' },
  CANCELLED: { label: 'Cancelled', st: 'draft' },
};

/* ---------- Times ---------- */

/**
 * "HH:mm" out of what the server sends ("2026-12-06T09:42:00", "09:42" or "09:42:10"); '' when
 * there is nothing. Cut from the string, never parsed into a Date (that would move it into the
 * browser's timezone).
 */
export const toHHmm = (value: string | null | undefined): string => {
  if (!value) {return '';}
  const time = value.includes('T') ? value.split('T')[1] : value.includes(' ') ? value.split(' ')[1] : value;
  const m = /^(\d{1,2}):(\d{2})/.exec(time ?? '');
  return m ? `${m[1].padStart(2, '0')}:${m[2]}` : '';
};

/** "9:42 AM", "9:50 PM", "12:15 AM" — how a clock time reads on screen (12-hour); '' for none. */
export const fmtClock = (value: string | null | undefined): string => {
  const hhmm = toHHmm(value);
  if (!hhmm) {return '';}
  const h = Number(hhmm.slice(0, 2));
  return `${h % 12 || 12}:${hhmm.slice(3, 5)} ${h < 12 ? 'AM' : 'PM'}`;
};

/** "9:42 AM–6:35 PM", "9:42 AM–" while still in, '' with no check-in. */
export const fmtSpan = (checkIn: string | null | undefined, checkOut: string | null | undefined): string => {
  const a = fmtClock(checkIn);
  if (!a) {return '';}
  return `${a}–${fmtClock(checkOut)}`;
};

/** 8.88 -> "8h 53m"; whole hours drop the minutes; null -> "—". */
export const fmtHours = (hours: number | string | null | undefined): string => {
  // Decimal hours may come as a number or, from a BigDecimal, as text.
  const n = typeof hours === 'string' && hours.trim() !== '' ? Number(hours) : hours;
  if (typeof n !== 'number' || !Number.isFinite(n)) {return '—';}
  const total = Math.max(0, Math.round(n * 60));
  const h = Math.floor(total / 60);
  const m = total % 60;
  return m === 0 ? `${h}h` : `${h}h ${m}m`;
};

export const isHHmm = (value: string): boolean => /^([01]\d|2[0-3]):[0-5]\d$/.test(value);

const minutesOf = (hhmm: string): number => Number(hhmm.slice(0, 2)) * 60 + Number(hhmm.slice(3, 5));

/* ---------- Decimals ---------- */

/** A decimal the server sends as a number or, from a BigDecimal, as text; null when it is neither. */
export const toNumber = (value: number | string | null | undefined): number | null => {
  const n = typeof value === 'string' && value.trim() !== '' ? Number(value) : value;
  return typeof n === 'number' && Number.isFinite(n) ? n : null;
};

/** Days in halves, as people write them: 2 -> "2", 1.5 -> "1.5", 0.5 -> "0.5"; "—" for none. */
export const fmtDays = (value: number | string | null | undefined): string => {
  const n = toNumber(value);
  return n === null ? '—' : String(Math.round(n * 10) / 10);
};

/* ---------- Days and months ---------- */

const pad = (n: number) => String(n).padStart(2, '0');

const parseDate = (date: string): { y: number; m: number; d: number } => {
  const [y, m, d] = date.split('-').map(Number);
  return { y, m, d };
};

const fromUtc = (t: number): string => {
  const dt = new Date(t);
  return `${dt.getUTCFullYear()}-${pad(dt.getUTCMonth() + 1)}-${pad(dt.getUTCDate())}`;
};

const utcOf = (date: string): number => {
  const { y, m, d } = parseDate(date);
  return Date.UTC(y, m - 1, d);
};

export const addDays = (date: string, n: number): string => fromUtc(utcOf(date) + n * 86400000);

/** Days from a to b, both counted (a = b is 1). */
export const daysInclusive = (a: string, b: string): number => Math.round((utcOf(b) - utcOf(a)) / 86400000) + 1;

/** "yyyy-MM" of a date. */
export const monthOf = (date: string): string => date.slice(0, 7);

export const isMonth = (value: string | null | undefined): value is string =>
  !!value && /^\d{4}-(0[1-9]|1[0-2])$/.test(value);

/** "2026-12" + 1 -> "2027-01". */
export const shiftMonth = (month: string, delta: number): string => {
  const [y, m] = month.split('-').map(Number);
  const index = y * 12 + (m - 1) + delta;
  return `${Math.floor(index / 12)}-${pad((index % 12) + 1)}`;
};

const MONTHS = [
  'January', 'February', 'March', 'April', 'May', 'June',
  'July', 'August', 'September', 'October', 'November', 'December',
];
const WEEKDAYS_SHORT = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];

/** "December 2026" */
export const monthLabel = (month: string): string => {
  const [y, m] = month.split('-').map(Number);
  return `${MONTHS[m - 1] ?? ''} ${y}`;
};

/** Every date of the month, in order. */
export const monthDays = (month: string): string[] => {
  const [y, m] = month.split('-').map(Number);
  const count = new Date(Date.UTC(y, m, 0)).getUTCDate();
  return Array.from({ length: count }, (_, i) => `${month}-${pad(i + 1)}`);
};

/** 0 = Monday … 6 = Sunday. */
export const weekdayIndex = (date: string): number => (new Date(utcOf(date)).getUTCDay() + 6) % 7;

export const weekdayShort = (date: string): string => WEEKDAYS_SHORT[weekdayIndex(date)];

export const dayOfMonth = (date: string): number => parseDate(date).d;

/** "Sat 6 Dec 2026" */
export const fmtDate = (date: string | null | undefined): string => {
  if (!date) {return '';}
  const { y, m, d } = parseDate(date.slice(0, 10));
  return `${weekdayShort(date.slice(0, 10))} ${d} ${(MONTHS[m - 1] ?? '').slice(0, 3)} ${y}`;
};

/** "6 Dec" or "6–8 Dec" or "30 Dec – 2 Jan" for a leave. */
export const fmtRange = (start: string, end: string): string => {
  const a = parseDate(start);
  const b = parseDate(end);
  const mon = (m: number) => (MONTHS[m - 1] ?? '').slice(0, 3);
  if (start === end) {return `${a.d} ${mon(a.m)} ${a.y}`;}
  if (a.y === b.y && a.m === b.m) {return `${a.d}–${b.d} ${mon(b.m)} ${b.y}`;}
  if (a.y === b.y) {return `${a.d} ${mon(a.m)} – ${b.d} ${mon(b.m)} ${b.y}`;}
  return `${a.d} ${mon(a.m)} ${a.y} – ${b.d} ${mon(b.m)} ${b.y}`;
};

/**
 * The month laid out as Monday-first weeks for a calendar: null fills the days before the 1st
 * and after the last day, so every week has seven cells.
 */
export const calendarWeeks = (month: string): (string | null)[][] => {
  const days = monthDays(month);
  const cells: (string | null)[] = [...Array(weekdayIndex(days[0])).fill(null), ...days];
  while (cells.length % 7 !== 0) {cells.push(null);}
  const weeks: (string | null)[][] = [];
  for (let i = 0; i < cells.length; i += 7) {weeks.push(cells.slice(i, i + 7));}
  return weeks;
};

export const DAYS_OF_WEEK: DayOfWeekName[] = [
  'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY',
];

/** "MONDAY" -> "Monday" */
export const dayOfWeekLabel = (d: string): string => d.charAt(0) + d.slice(1).toLowerCase();

/* ---------- Totals ---------- */

export const emptyTotals = (): AttendanceTotals => ({
  present: 0,
  late: 0,
  halfDay: 0,
  absent: 0,
  leave: 0,
  halfLeave: 0,
  unpaidLeave: 0,
  unpaidHalfLeave: 0,
  holiday: 0,
  weeklyOff: 0,
  noCheckout: 0,
  hours: 0,
  outsideOffice: 0,
  noLocation: 0,
  lossOfPayDays: 0,
});

/**
 * Totals for a run of days, counted exactly as the server counts them (AttendanceService.count):
 * "present" is every full day worked (late days, days without check-out and today's IN included;
 * half days are counted in halfDay only), and "late" every day worked with a late check-in, half
 * days included. Loss of pay days are the absent days plus leave without pay, a half day counting
 * half. The month's paid leave days are the server's to say (it knows the office's number and
 * each person's own), so they stay unknown here. The screens show the server's totals when it
 * sends them; this is the fallback.
 */
export const countTotals = (
  days: (Pick<AttendanceDay, 'status' | 'hours' | 'late'> & Partial<Pick<AttendanceDay, 'checkInLocation'>>)[],
): AttendanceTotals => {
  const t = emptyTotals();
  for (const day of days) {
    const s = day.status ?? '';
    if (FULL_DAY.has(s)) {t.present++;}
    if (WORKED.has(s) && (s === 'LATE' || day.late === true)) {t.late++;}
    if (s === 'HALF_DAY') {t.halfDay++;}
    if (s === 'NO_CHECKOUT') {t.noCheckout++;}
    if (s === 'ABSENT') {t.absent++;}
    if (s === 'LEAVE') {t.leave++;}
    if (s === 'HALF_LEAVE') {t.halfLeave++;}
    if (s === 'LEAVE_UNPAID') {t.unpaidLeave++;}
    if (s === 'HALF_LEAVE_UNPAID') {t.unpaidHalfLeave++;}
    if (s === 'HOLIDAY') {t.holiday++;}
    if (s === 'WEEKLY_OFF') {t.weeklyOff++;}
    // Check-ins, counted as the server counts them (AttendanceService.countPlace).
    if (day.checkInLocation?.place === 'OUTSIDE') {t.outsideOffice = (t.outsideOffice ?? 0) + 1;}
    if (day.checkInLocation?.place === 'NONE') {t.noLocation = (t.noLocation ?? 0) + 1;}
    const h = Number(day.hours);
    if (day.hours !== null && day.hours !== undefined && Number.isFinite(h)) {t.hours += h;}
  }
  t.hours = Math.round(t.hours * 100) / 100;
  t.lossOfPayDays = t.absent + t.unpaidLeave + t.unpaidHalfLeave / 2;
  return t;
};

/** The totals columns of the register, with their headings. */
export const TOTAL_COLUMNS: { key: keyof AttendanceTotals; label: string; title: string }[] = [
  { key: 'present', label: 'P', title: 'Full days present (late and no check-out included; half days are in HD)' },
  { key: 'late', label: 'L', title: 'Late' },
  { key: 'halfDay', label: 'HD', title: 'Half days' },
  { key: 'noCheckout', label: 'NC', title: 'No check-out' },
  { key: 'absent', label: 'A', title: 'Absent (loss of pay)' },
  { key: 'leave', label: 'LV', title: 'Paid leave' },
  { key: 'halfLeave', label: '½LV', title: 'Paid half-day leave' },
  { key: 'unpaidLeave', label: 'LOP', title: 'Leave without pay (the month\'s paid leave days were used up)' },
  { key: 'unpaidHalfLeave', label: '½LOP', title: 'Half-day leave without pay' },
  { key: 'holiday', label: 'H', title: 'Holidays' },
  { key: 'weeklyOff', label: 'WO', title: 'Weekly offs' },
  { key: 'hours', label: 'Hours', title: 'Hours worked' },
  { key: 'outsideOffice', label: 'Away', title: 'Check-ins outside the office' },
  { key: 'noLocation', label: 'No loc', title: 'Check-ins without a location' },
  { key: 'paidLeaveLeft', label: 'PL left', title: 'Paid leave days left (of the month\'s paid leave days)' },
  { key: 'lossOfPayDays', label: 'LOP days', title: 'Loss of pay days (absent days and leave without pay; a half day counts half)' },
];

/** The totals that are days in halves rather than counts. */
const DECIMAL_TOTALS: ReadonlySet<string> = new Set(['paidLeaveDays', 'paidLeaveTaken', 'paidLeaveLeft', 'lossOfPayDays']);

/** One total as it reads in a cell: hours as "8h 30m", days in halves as "1.5", counts as they are. */
export const fmtTotal = (key: keyof AttendanceTotals, totals: AttendanceTotals | null | undefined): string => {
  const value = totals?.[key];
  if (key === 'hours') {return fmtHours(value);}
  if (DECIMAL_TOTALS.has(key)) {return fmtDays(value);}
  return String(toNumber(value) ?? 0);
};

/**
 * "1 of 2 paid leave days used · 1 left", or '' while the server has not sent the month's
 * paid leave (the fallback totals do not know it).
 */
export const paidLeaveBalanceText = (t: Pick<AttendanceTotals, 'paidLeaveDays' | 'paidLeaveTaken' | 'paidLeaveLeft'> | null | undefined): string => {
  const days = toNumber(t?.paidLeaveDays);
  if (days === null) {return '';}
  const taken = toNumber(t?.paidLeaveTaken) ?? 0;
  const left = toNumber(t?.paidLeaveLeft) ?? Math.max(0, days - taken);
  return `${fmtDays(taken)} of ${fmtDays(days)} paid leave day${days === 1 ? '' : 's'} used · ${fmtDays(left)} left`;
};

/* ---------- Finding a status ---------- */

/**
 * What a list of days or people can be narrowed to: '' for everything, a day status, or a group:
 * CHECKED_IN (came in, whatever else), LATE (the late flag on any day worked: someone late and
 * still working reads IN), ON_LEAVE (any leave, paid or not), OUTSIDE, NO_LOCATION and REMOTE
 * (where the check-in was done from), NO_PHOTO (checked in or out without a photo), CORRECTED (times set by hand).
 */
export type StatusFilter =
  | ''
  | DayStatus
  | 'CHECKED_IN'
  | 'ON_LEAVE'
  | 'OUTSIDE'
  | 'NO_LOCATION'
  | 'NO_PHOTO'
  | 'REMOTE'
  | 'CORRECTED';

export interface StatusFilterMeta {
  key: StatusFilter;
  label: string;
  st: string;
}

/** Every filter the screens offer, in the order the chips go. */
export const STATUS_FILTERS: StatusFilterMeta[] = [
  { key: 'CHECKED_IN', label: 'Checked in', st: 'confirmed' },
  { key: 'IN', label: 'Working now', st: 'quote' },
  { key: 'PRESENT', label: 'Present', st: 'confirmed' },
  { key: 'LATE', label: 'Late', st: 'potential' },
  { key: 'HALF_DAY', label: 'Half day', st: 'nego' },
  { key: 'NO_CHECKOUT', label: 'No check-out', st: 'follow' },
  { key: 'NOT_IN_YET', label: 'Not in yet', st: 'draft' },
  { key: 'ABSENT', label: 'Absent', st: 'lost' },
  { key: 'ON_LEAVE', label: 'On leave', st: 'lead' },
  { key: 'LEAVE', label: 'Paid leave', st: 'lead' },
  { key: 'HALF_LEAVE', label: 'Paid half-day leave', st: 'lead' },
  { key: 'LEAVE_UNPAID', label: 'Leave without pay', st: 'lost' },
  { key: 'HALF_LEAVE_UNPAID', label: 'Half-day leave without pay', st: 'lost' },
  { key: 'HOLIDAY', label: 'Holiday', st: 'design' },
  { key: 'WEEKLY_OFF', label: 'Weekly off', st: 'draft' },
  { key: 'OUTSIDE', label: 'Outside office', st: 'potential' },
  { key: 'NO_LOCATION', label: 'No location', st: 'lost' },
  { key: 'NO_PHOTO', label: 'No photo', st: 'lost' },
  { key: 'REMOTE', label: 'Remote', st: 'lead' },
  { key: 'CORRECTED', label: 'Corrected', st: 'draft' },
];

/** The filters the Today board offers: who is in, who is not, and from where. */
export const TODAY_FILTERS: StatusFilter[] = [
  'CHECKED_IN', 'IN', 'PRESENT', 'LATE', 'HALF_DAY', 'NO_CHECKOUT', 'NOT_IN_YET', 'ABSENT',
  'ON_LEAVE', 'LEAVE_UNPAID', 'HOLIDAY', 'WEEKLY_OFF', 'OUTSIDE', 'NO_LOCATION', 'NO_PHOTO', 'REMOTE',
];

/** The filters the register offers: every status a day can have, and the marks on a day. */
export const REGISTER_FILTERS: StatusFilter[] = [
  'PRESENT', 'LATE', 'HALF_DAY', 'NO_CHECKOUT', 'ABSENT', 'LEAVE', 'HALF_LEAVE', 'LEAVE_UNPAID',
  'HALF_LEAVE_UNPAID', 'HOLIDAY', 'WEEKLY_OFF', 'IN', 'NOT_IN_YET', 'OUTSIDE', 'NO_LOCATION', 'NO_PHOTO', 'REMOTE',
  'CORRECTED',
];

/** What a filter looks at on a day of the register or a row of the Today board. */
export interface FilterableDay {
  status?: string | null;
  late?: boolean | null;
  checkInAt?: string | null;
  checkInLocation?: CheckLocation | null;
  checkInPhoto?: CheckPhoto | null;
  checkOutPhoto?: CheckPhoto | null;
  corrected?: boolean | null;
  /** Works remotely (a Today row); a check-in from a remote worker reads REMOTE anyway. */
  remote?: boolean | null;
}

/** Whether a day (or a person's today) is kept by a filter. */
export const dayMatches = (filter: StatusFilter, d: FilterableDay): boolean => {
  const s = d.status ?? '';
  switch (filter) {
    case '':
      return true;
    case 'CHECKED_IN':
      return !!d.checkInAt || WORKED.has(s);
    case 'LATE':
      return WORKED.has(s) && (s === 'LATE' || d.late === true);
    case 'ON_LEAVE':
      return ON_LEAVE.has(s);
    // Where the check-in was done from, as the totals count it (the check-out is not counted).
    case 'OUTSIDE':
      return d.checkInLocation?.place === 'OUTSIDE';
    case 'NO_LOCATION':
      return d.checkInLocation?.place === 'NONE';
    case 'NO_PHOTO':
      return withoutPhoto(d.checkInPhoto) || withoutPhoto(d.checkOutPhoto);
    case 'REMOTE':
      return d.remote === true || d.checkInLocation?.place === 'REMOTE';
    case 'CORRECTED':
      return d.corrected === true;
    default:
      return s === filter;
  }
};

export interface StatusChip {
  key: StatusFilter;
  label: string;
  st?: string;
  count: number;
}

/**
 * The chips of a filter row: "All" with everything, then only the filters that would keep
 * something, each with how many of the days (or people) it keeps.
 */
export const statusChips = (days: FilterableDay[], filters: StatusFilter[]): StatusChip[] => {
  const chips: StatusChip[] = [{ key: '', label: 'All', count: days.length }];
  for (const f of STATUS_FILTERS) {
    if (!filters.includes(f.key)) {continue;}
    const count = days.filter((d) => dayMatches(f.key, d)).length;
    if (count > 0) {chips.push({ key: f.key, label: f.label, st: f.st, count });}
  }
  return chips;
};

/** The chip for a filter that is on but keeps nothing any more (so it can still be turned off). */
export const filterLabel = (filter: StatusFilter): string =>
  STATUS_FILTERS.find((f) => f.key === filter)?.label ?? statusMeta(filter).label ?? filter;

/* ---------- Today board ---------- */

export interface TodayCounts {
  staff: number;
  /** Checked in today (late arrivals and those who already left included). */
  in: number;
  late: number;
  notIn: number;
  absent: number;
  onLeave: number;
  off: number;
  /** Checked in outside the office today. */
  outside: number;
  /** Checked in without a location today. */
  noLocation: number;
}

export const countToday = (rows: TodayRow[]): TodayCounts => {
  const c: TodayCounts = {
    staff: rows.length, in: 0, late: 0, notIn: 0, absent: 0, onLeave: 0, off: 0, outside: 0, noLocation: 0,
  };
  for (const r of rows) {
    const s = r.status ?? '';
    if (r.checkInAt || WORKED.has(s)) {c.in++;}
    // Someone late who is still working reads IN; the flag says they were late.
    if (s === 'LATE' || r.late === true) {c.late++;}
    if (s === 'NOT_IN_YET') {c.notIn++;}
    if (s === 'ABSENT') {c.absent++;}
    if (ON_LEAVE.has(s)) {c.onLeave++;}
    if (s === 'HOLIDAY' || s === 'WEEKLY_OFF') {c.off++;}
    if (r.checkInLocation?.place === 'OUTSIDE') {c.outside++;}
    if (r.checkInLocation?.place === 'NONE') {c.noLocation++;}
  }
  return c;
};

const TODAY_ORDER: string[] = [
  'IN', 'LATE', 'PRESENT', 'HALF_DAY', 'NO_CHECKOUT',
  'NOT_IN_YET', 'ABSENT', 'HALF_LEAVE', 'LEAVE', 'HALF_LEAVE_UNPAID', 'LEAVE_UNPAID', 'HOLIDAY', 'WEEKLY_OFF',
];

/** Who is in first, then who is not in yet, absent, on leave, off; by name within each. */
export const sortTodayRows = (rows: TodayRow[]): TodayRow[] => {
  const rank = (s: string | null) => {
    const i = TODAY_ORDER.indexOf(s ?? '');
    return i === -1 ? TODAY_ORDER.length : i;
  };
  return [...rows].sort((a, b) => rank(a.status) - rank(b.status) || a.name.localeCompare(b.name));
};

/* ---------- Header button ---------- */

export type CheckButtonState =
  | { kind: 'in'; text: string }
  | { kind: 'out'; text: string; since: string }
  | { kind: 'done'; text: string }
  | { kind: 'none'; text: string };

/** What the top-bar button says: "Check in", "Checked in 9:42 · Check out", "Done · 9:42–18:35". */
export const checkButtonState = (t: {
  checkInAt: string | null;
  checkOutAt: string | null;
  canCheckIn: boolean;
  canCheckOut: boolean;
}): CheckButtonState => {
  if (t.checkInAt && t.checkOutAt) {
    // Done for the day — but a check-out can still be moved later (last check-out wins).
    return { kind: 'done', text: `Done · ${fmtSpan(t.checkInAt, t.checkOutAt)}` };
  }
  if (t.checkInAt) {
    return { kind: 'out', text: `Checked in ${fmtClock(t.checkInAt)} · Check out`, since: fmtClock(t.checkInAt) };
  }
  if (t.canCheckIn) {return { kind: 'in', text: 'Check in' };}
  return { kind: 'none', text: '' };
};

/* ---------- Leave ---------- */

/** Days a request covers: half a day for a half day, else every date from start to end. */
export const leaveDays = (start: string, end: string, halfDay: boolean): number =>
  halfDay ? 0.5 : Math.max(0, daysInclusive(start, end));

export const MAX_LEAVE_DAYS = 60;
export const MAX_LEAVE_DAYS_BACK = 30;
/** An approver recording someone's leave (an absence that should have been leave) can reach back a year. */
export const MAX_LEAVE_DAYS_BACK_RECORDED = 365;

/**
 * The checks the server makes on a new request, so the form can say what is wrong before
 * sending. Null when it looks fine. For leave recorded on someone's behalf, pass how far back it
 * may reach and whose it is (the clash message names them).
 */
export const leaveProblem = (
  form: { startDate: string; endDate: string; halfDay: boolean },
  today: string,
  mine: Pick<LeaveRequest, 'startDate' | 'endDate' | 'status'>[] = [],
  maxBack: number = MAX_LEAVE_DAYS_BACK,
  whose?: string,
): string | null => {
  const { startDate, endDate, halfDay } = form;
  if (!startDate) {return 'Pick the first day of the leave';}
  if (!endDate) {return 'Pick the last day of the leave';}
  if (endDate < startDate) {return 'The last day cannot be before the first day';}
  if (halfDay && startDate !== endDate) {return 'A half day is for one day only';}
  if (daysInclusive(startDate, endDate) > MAX_LEAVE_DAYS) {
    return `One request can cover at most ${MAX_LEAVE_DAYS} days`;
  }
  if (daysInclusive(startDate, today) - 1 > maxBack) {
    return `The leave cannot start more than ${maxBack} days ago`;
  }
  const clash = mine.find(
    (r) => (r.status === 'PENDING' || r.status === 'APPROVED') && r.startDate <= endDate && r.endDate >= startDate,
  );
  if (clash) {
    const range = fmtRange(clash.startDate, clash.endDate);
    return whose ? `${whose} already has leave on ${range}` : `You already asked for leave on ${range}`;
  }
  return null;
};

/**
 * How much of a request the month's paid leave pays for, as the server worked it out: "paid",
 * "without pay", "2 paid, 1 without pay", "no working days" (all of it on days off); '' while
 * the server has not said (refused and cancelled requests, older answers).
 */
export const paidLeaveText = (r: Pick<LeaveRequest, 'paidDays' | 'unpaidDays'>): string => {
  const paid = toNumber(r.paidDays);
  const unpaid = toNumber(r.unpaidDays);
  if (paid === null && unpaid === null) {return '';}
  if (!paid && !unpaid) {return 'no working days';}
  if (!unpaid) {return 'paid';}
  if (!paid) {return 'without pay';}
  return `${fmtDays(paid)} paid, ${fmtDays(unpaid)} without pay`;
};

/**
 * Own requests that can still be taken back: waiting ones, and approved ones that have not
 * started. The server's own answer wins when it sends one.
 */
export const canCancelLeave = (r: Pick<LeaveRequest, 'status' | 'startDate' | 'canCancel'>, today: string): boolean =>
  typeof r.canCancel === 'boolean'
    ? r.canCancel
    : r.status === 'PENDING' || (r.status === 'APPROVED' && r.startDate > today);

/** Waiting requests first (oldest first, they waited longest), then the rest newest first. */
export const sortLeaveRequests = <T extends Pick<LeaveRequest, 'id' | 'status' | 'startDate'>>(list: T[]): T[] =>
  [...list].sort((a, b) => {
    const ap = a.status === 'PENDING' ? 0 : 1;
    const bp = b.status === 'PENDING' ? 0 : 1;
    if (ap !== bp) {return ap - bp;}
    if (ap === 0) {return a.startDate.localeCompare(b.startDate) || a.id - b.id;}
    return b.startDate.localeCompare(a.startDate) || b.id - a.id;
  });

/* ---------- Correcting a day ---------- */

export const MAX_REASON = 255;

/**
 * What the correction dialog refuses before sending; null when it looks fine. Whether the day is
 * still to come is the server's answer (its FUTURE status), not the browser's calendar.
 */
export const correctionProblem = (
  form: { checkInAt: string; checkOutAt: string; reason: string },
  future: boolean,
): string | null => {
  if (future) {return 'A day that has not come yet cannot be corrected';}
  if (form.checkInAt && !isHHmm(form.checkInAt)) {return 'Check-in must be a time like 9:30 AM';}
  if (form.checkOutAt && !isHHmm(form.checkOutAt)) {return 'Check-out must be a time like 6:30 PM';}
  if (form.checkOutAt && !form.checkInAt) {return 'Set the check-in time too';}
  if (form.checkInAt && form.checkOutAt && minutesOf(form.checkOutAt) <= minutesOf(form.checkInAt)) {
    return 'Check-out must be after check-in';
  }
  if (!form.reason.trim()) {return 'Say why the times are being changed';}
  if (form.reason.trim().length > MAX_REASON) {return `Keep the reason under ${MAX_REASON} characters`;}
  return null;
};

/* ---------- Office rules ---------- */

export const DEFAULT_RULES: AttendanceRules = {
  officeStart: '09:30',
  officeEnd: '18:30',
  lateAfterMinutes: 15,
  halfDayHours: 4,
  weeklyOff: ['SUNDAY'],
  paidLeaveDays: 2,
};

export const MAX_PAID_LEAVE_DAYS = 31;

/**
 * What is wrong with a number of paid leave days a month; null when it is fine. Nothing (null,
 * undefined, '') is fine too: it means the office's number where that is the fallback, so the
 * forms check for an empty box themselves where one is required.
 */
export const paidLeaveProblem = (value: number | string | null | undefined): string | null => {
  if (value === null || value === undefined || (typeof value === 'string' && value.trim() === '')) {return null;}
  const n = toNumber(value);
  if (n === null || n < 0 || n > MAX_PAID_LEAVE_DAYS) {
    return `Paid leave days a month are between 0 and ${MAX_PAID_LEAVE_DAYS}`;
  }
  if (Math.round(n * 2) !== n * 2) {return 'Paid leave is counted in whole or half days (like 2 or 1.5)';}
  return null;
};

/** What is wrong with the attendance start date; null when it is fine. Today is the server's. */
export const startDateProblem = (startDate: string, today: string): string | null => {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(startDate)) {return 'Pick the day attendance started';}
  if (startDate > today) {return 'Attendance cannot start on a day that has not come yet';}
  return null;
};

export const rulesProblem = (r: AttendanceRules): string | null => {
  if (!isHHmm(r.officeStart)) {return 'Office start must be a time like 9:30 AM';}
  if (!isHHmm(r.officeEnd)) {return 'Office end must be a time like 6:30 PM';}
  if (minutesOf(r.officeEnd) <= minutesOf(r.officeStart)) {return 'The office must close after it opens';}
  if (!Number.isInteger(r.lateAfterMinutes) || r.lateAfterMinutes < 0 || r.lateAfterMinutes > 240) {
    return 'Late after must be between 0 and 240 minutes';
  }
  if (!Number.isInteger(r.halfDayHours) || r.halfDayHours < 1 || r.halfDayHours > 12) {
    return 'Half-day hours must be a whole number from 1 to 12';
  }
  if (r.weeklyOff.length >= 7) {return 'At least one day of the week must be a working day';}
  return paidLeaveProblem(r.paidLeaveDays);
};

/* ---------- Tabs of the page ---------- */

export type AttendanceTab = 'mine' | 'today' | 'work' | 'register' | 'leave' | 'settings';

export interface AttendanceTabAccess {
  isSuperAdmin: boolean;
  /** attendance.mark */
  mark: boolean;
  /** attendance.leave */
  leave: boolean;
  /** attendance.register */
  register: boolean;
  /** attendance.approve_leave */
  approveLeave: boolean;
}

/** The tabs this person may open, in the order the page shows them. */
export const allowedAttendanceTabs = (a: AttendanceTabAccess): AttendanceTab[] => {
  const tabs: AttendanceTab[] = [];
  // The administrator does not check in and is not in the register, so has no days of their own.
  if (!a.isSuperAdmin && (a.mark || a.leave)) {tabs.push('mine');}
  if (a.isSuperAdmin || a.register) {tabs.push('today', 'work', 'register');}
  if (a.isSuperAdmin || a.approveLeave) {tabs.push('leave');}
  if (a.isSuperAdmin) {tabs.push('settings');}
  return tabs;
};

/** The tab in the address when it is allowed, else the first allowed one; null when none is. */
export const pickAttendanceTab = (requested: string | null, allowed: AttendanceTab[]): AttendanceTab | null =>
  (allowed as string[]).includes(requested ?? '') ? (requested as AttendanceTab) : allowed[0] ?? null;

/* ---------- A staff member's own hours ---------- */

/**
 * What is wrong with someone's own hours; null when they are fine. Both empty is fine (the office
 * hours); a day cannot pass midnight, and the start plus the late minutes has to stay within it.
 */
export const staffHoursProblem = (start: string, end: string, lateAfterMinutes: number): string | null => {
  if (!start && !end) {return null;}
  if (!start || !end) {return 'Set both the start and the end, or neither for the office hours';}
  if (!isHHmm(start) || !isHHmm(end)) {return 'Give the hours as times, like 9:30 AM and 6:30 PM';}
  if (minutesOf(end) <= minutesOf(start)) {return 'The day has to start before it ends, on the same day';}
  if (minutesOf(start) + Math.max(0, lateAfterMinutes || 0) >= 24 * 60) {
    return `The start plus the ${lateAfterMinutes} late minutes has to stay within the day`;
  }
  return null;
};

/** "Own hours 12:00 PM–9:00 PM", "Remote", both joined with " · ", or '' for the office hours. */
export const ownHoursText = (
  workStart: string | null | undefined,
  workEnd: string | null | undefined,
  remote: boolean | null | undefined,
): string => {
  const own = workStart && workEnd ? `Own hours ${fmtClock(workStart)}–${fmtClock(workEnd)}` : '';
  const away = remote ? 'Remote' : '';
  return [own, away].filter(Boolean).join(' · ');
};

/** "Off Fri, Sat", "No weekly off" for someone's own days off; '' when they keep the office's. */
export const ownDaysOffText = (days: DayOfWeekName[] | null | undefined): string => {
  if (days === null || days === undefined) {return '';}
  if (days.length === 0) {return 'No weekly off';}
  return `Off ${days.map((d) => dayOfWeekLabel(d).slice(0, 3)).join(', ')}`;
};

/** "3 paid leave days a month", "1 paid leave day a month"; '' when they keep the office's number. */
export const ownPaidLeaveText = (days: number | string | null | undefined): string => {
  const n = toNumber(days);
  if (n === null) {return '';}
  return `${fmtDays(n)} paid leave day${n === 1 ? '' : 's'} a month`;
};

/** Rules of their own someone has, as a row or a register name carries them. */
export interface OwnRules {
  workStart?: string | null;
  workEnd?: string | null;
  remote?: boolean | null;
  ownWeeklyOff?: DayOfWeekName[] | null;
  ownPaidLeaveDays?: number | string | null;
}

/**
 * Everything someone has of their own, joined with " · ": "Own hours 12:00 PM–9:00 PM · Remote ·
 * Off Fri, Sat · 3 paid leave days a month"; '' for someone on the office rules.
 */
export const ownRulesText = (s: OwnRules): string =>
  [ownHoursText(s.workStart, s.workEnd, s.remote), ownDaysOffText(s.ownWeeklyOff), ownPaidLeaveText(s.ownPaidLeaveDays)]
    .filter(Boolean)
    .join(' · ');

/* ---------- 12-hour time picking ---------- */

export interface Clock12 {
  /** 1 to 12 */
  hour: number;
  /** 0 to 59 */
  minute: number;
  pm: boolean;
}

/** "21:50" -> 9:50 PM as parts; null for '' or anything that is not HH:mm. */
export const toClock12 = (hhmm: string): Clock12 | null => {
  if (!isHHmm(hhmm)) {return null;}
  const h = Number(hhmm.slice(0, 2));
  return { hour: h % 12 || 12, minute: Number(hhmm.slice(3, 5)), pm: h >= 12 };
};

/** 9:50 PM as parts -> "21:50" (what the forms send); 12 AM is 00, 12 PM is 12. */
export const fromClock12 = ({ hour, minute, pm }: Clock12): string => {
  const h = (hour % 12) + (pm ? 12 : 0);
  return `${String(h).padStart(2, '0')}:${String(minute).padStart(2, '0')}`;
};

/* ---------- The daily work summary ---------- */

/** Characters as a person counts them (an emoji is one), the way the server counts the limit. */
export const summaryLength = (text: string): number => Array.from(text).length;

/** The text as the server keeps it: plain line breaks, no spaces at either end. */
export const cleanSummary = (text: string): string => text.replace(/\r\n?/g, '\n').trim();

/** "Today", "Yesterday" or "Tue 16 Dec 2026" for a summary's day, by the server's today. */
export const summaryDayLabel = (date: string, today: string): string =>
  date === today ? 'Today' : date === addDays(today, -1) ? 'Yesterday' : fmtDate(date);

/**
 * When a note was last saved: "5:42 PM" when that was on the note's own day, else with the day,
 * "Fri 19 Dec 2026, 9:10 AM" (yesterday's note written the next morning). '' when never.
 */
export const summarySavedText = (date: string, updatedAt: string | null | undefined): string => {
  if (!updatedAt) {return '';}
  const day = updatedAt.slice(0, 10);
  const clock = fmtClock(updatedAt);
  return day === date ? clock : `${fmtDate(day)}, ${clock}`;
};
