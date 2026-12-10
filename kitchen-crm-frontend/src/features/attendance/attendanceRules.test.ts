import { describe, expect, it } from 'vitest';
import {
  addDays,
  allowedAttendanceTabs,
  calendarWeeks,
  canCancelLeave,
  checkButtonState,
  correctionProblem,
  countToday,
  countTotals,
  daysInclusive,
  fmtClock,
  fmtDate,
  fmtHours,
  fmtRange,
  fmtSpan,
  fromClock12,
  isMonth,
  ownHoursText,
  staffHoursProblem,
  toClock12,
  leaveDays,
  leaveProblem,
  monthDays,
  monthLabel,
  pickAttendanceTab,
  rulesProblem,
  shiftMonth,
  sortLeaveRequests,
  sortTodayRows,
  startDateProblem,
  statusMeta,
  TOTAL_COLUMNS,
  toHHmm,
  weekdayIndex,
  DEFAULT_RULES,
  type AttendanceTabAccess,
} from './attendanceRules';
import type { LeaveRequest, TodayRow } from './types';

describe('statusMeta', () => {
  it('gives the register codes', () => {
    expect(statusMeta('PRESENT').code).toBe('P');
    expect(statusMeta('LATE').code).toBe('L');
    expect(statusMeta('HALF_DAY').code).toBe('HD');
    expect(statusMeta('ABSENT').code).toBe('A');
    expect(statusMeta('LEAVE').code).toBe('LV');
    expect(statusMeta('HALF_LEAVE').code).toBe('½LV');
    expect(statusMeta('HOLIDAY').code).toBe('H');
    expect(statusMeta('WEEKLY_OFF').code).toBe('WO');
    expect(statusMeta('NO_CHECKOUT').code).toBe('NC');
  });

  it('shows nothing for a day still to come', () => {
    expect(statusMeta('FUTURE')).toEqual({ label: '', code: '', st: '' });
  });

  it('shows a dash for no status, for anything unknown, and for days that do not count', () => {
    expect(statusMeta(null).code).toBe('—');
    expect(statusMeta(undefined).label).toBe('—');
    expect(statusMeta('SOMETHING_NEW').code).toBe('—');
    // before the start (account or attendance), and after someone made inactive left: as the server's codes
    expect(statusMeta('BEFORE_START').code).toBe('—');
    expect(statusMeta('AFTER_END').code).toBe('—');
  });

  it('colours absent red and present green', () => {
    expect(statusMeta('ABSENT').st).toBe('lost');
    expect(statusMeta('PRESENT').st).toBe('confirmed');
  });
});

describe('times', () => {
  it('cuts the clock time out of what the server sends, without moving it', () => {
    expect(toHHmm('2026-12-06T09:42:17')).toBe('09:42');
    expect(toHHmm('2026-12-06 18:05:00')).toBe('18:05');
    expect(toHHmm('09:42')).toBe('09:42');
    expect(toHHmm('9:05:00')).toBe('09:05');
    expect(toHHmm(null)).toBe('');
    expect(toHHmm('')).toBe('');
  });

  it('shows times in 12-hour form', () => {
    expect(fmtClock('2026-12-06T09:42:00')).toBe('9:42 AM');
    expect(fmtClock('18:35')).toBe('6:35 PM');
    expect(fmtClock('21:50')).toBe('9:50 PM');
    expect(fmtClock('00:15')).toBe('12:15 AM');
    expect(fmtClock('12:00')).toBe('12:00 PM');
    expect(fmtClock('11:59')).toBe('11:59 AM');
    expect(fmtClock(null)).toBe('');
    expect(fmtClock('odd')).toBe('');
  });

  it('shows a span, open while still in', () => {
    expect(fmtSpan('09:42', '18:35')).toBe('9:42 AM–6:35 PM');
    expect(fmtSpan('09:42', null)).toBe('9:42 AM–');
    expect(fmtSpan(null, '18:35')).toBe('');
  });

  it('reads hours as hours and minutes', () => {
    expect(fmtHours(8.88)).toBe('8h 53m');
    expect(fmtHours(8)).toBe('8h');
    expect(fmtHours(0.25)).toBe('0h 15m');
    expect(fmtHours(0)).toBe('0h');
    expect(fmtHours(null)).toBe('—');
    expect(fmtHours(undefined)).toBe('—');
    // A BigDecimal may arrive as text.
    expect(fmtHours('7.5')).toBe('7h 30m');
    expect(fmtHours('')).toBe('—');
  });
});

describe('months', () => {
  it('moves across the year end both ways', () => {
    expect(shiftMonth('2026-12', 1)).toBe('2027-01');
    expect(shiftMonth('2027-01', -1)).toBe('2026-12');
    expect(shiftMonth('2026-03', -14)).toBe('2025-01');
    expect(shiftMonth('2026-06', 0)).toBe('2026-06');
  });

  it('names the month', () => {
    expect(monthLabel('2026-12')).toBe('December 2026');
  });

  it('lists every day, leap years included', () => {
    expect(monthDays('2026-02')).toHaveLength(28);
    expect(monthDays('2028-02')).toHaveLength(29);
    expect(monthDays('2026-12')[0]).toBe('2026-12-01');
    expect(monthDays('2026-12')[30]).toBe('2026-12-31');
  });

  it('checks a month parameter', () => {
    expect(isMonth('2026-12')).toBe(true);
    expect(isMonth('2026-13')).toBe(false);
    expect(isMonth('2026-1')).toBe(false);
    expect(isMonth(null)).toBe(false);
  });

  it('knows the weekday (Monday first)', () => {
    expect(weekdayIndex('2026-12-07')).toBe(0); // Monday
    expect(weekdayIndex('2026-12-06')).toBe(6); // Sunday
    expect(fmtDate('2026-12-06')).toBe('Sun 6 Dec 2026');
  });

  it('lays the month out in full Monday-first weeks', () => {
    const weeks = calendarWeeks('2026-12'); // 1 Dec 2026 is a Tuesday
    expect(weeks[0]).toEqual([null, '2026-12-01', '2026-12-02', '2026-12-03', '2026-12-04', '2026-12-05', '2026-12-06']);
    expect(weeks.every((w) => w.length === 7)).toBe(true);
    expect(weeks.flat().filter(Boolean)).toHaveLength(31);
  });

  it('adds days across months and counts both ends', () => {
    expect(addDays('2026-12-31', 1)).toBe('2027-01-01');
    expect(addDays('2026-03-01', -1)).toBe('2026-02-28');
    expect(daysInclusive('2026-12-06', '2026-12-06')).toBe(1);
    expect(daysInclusive('2026-12-30', '2027-01-02')).toBe(4);
  });

  it('writes a leave range shortly', () => {
    expect(fmtRange('2026-12-06', '2026-12-06')).toBe('6 Dec 2026');
    expect(fmtRange('2026-12-06', '2026-12-08')).toBe('6–8 Dec 2026');
    expect(fmtRange('2026-11-30', '2026-12-02')).toBe('30 Nov – 2 Dec 2026');
    expect(fmtRange('2026-12-30', '2027-01-02')).toBe('30 Dec 2026 – 2 Jan 2027');
  });
});

describe('countTotals', () => {
  it('counts full days as present, half days apart, and each flag on top, as the server does', () => {
    const t = countTotals([
      { status: 'PRESENT', hours: 9 },
      { status: 'LATE', hours: 8.5, late: true },
      { status: 'HALF_DAY', hours: 3 },
      { status: 'NO_CHECKOUT', hours: null },
      { status: 'ABSENT', hours: null },
      { status: 'LEAVE', hours: null },
      { status: 'HALF_LEAVE', hours: null },
      { status: 'HOLIDAY', hours: null },
      { status: 'WEEKLY_OFF', hours: null },
      { status: 'FUTURE', hours: null },
      { status: 'BEFORE_START', hours: null },
      { status: 'AFTER_END', hours: null },
      { status: null, hours: null },
    ]);
    expect(t).toEqual({
      present: 3,
      late: 1,
      halfDay: 1,
      noCheckout: 1,
      absent: 1,
      leave: 1,
      halfLeave: 1,
      holiday: 1,
      weeklyOff: 1,
      hours: 20.5,
      outsideOffice: 0,
      noLocation: 0,
    });
  });

  it('counts check-ins outside the office and without a location, as the server does', () => {
    const t = countTotals([
      { status: 'PRESENT', hours: 9, checkInLocation: { place: 'OUTSIDE', distanceMeters: 2400 } },
      { status: 'LATE', hours: 8, checkInLocation: { place: 'OUTSIDE' } },
      { status: 'IN', hours: null, checkInLocation: { place: 'NONE', issue: 'DENIED' } },
      { status: 'PRESENT', hours: 9, checkInLocation: { place: 'OFFICE' } },
      { status: 'PRESENT', hours: 9, checkInLocation: { place: 'NO_OFFICE' } },
      { status: 'PRESENT', hours: 9, checkInLocation: { place: 'REMOTE', issue: 'NOT_SENT' } },
      { status: 'PRESENT', hours: 9, checkInLocation: null },
      { status: 'PRESENT', hours: 9 },
    ]);
    expect(t.outsideOffice).toBe(2);
    expect(t.noLocation).toBe(1);
  });

  it('counts today while working (IN) as present', () => {
    expect(countTotals([{ status: 'IN', hours: null }]).present).toBe(1);
  });

  it('counts late from the flag on any worked day, half days and no check-out included', () => {
    const t = countTotals([
      { status: 'HALF_DAY', hours: 2, late: true },
      { status: 'NO_CHECKOUT', hours: null, late: true },
      { status: 'IN', hours: null, late: true },
      { status: 'LATE', hours: 8 },
      { status: 'PRESENT', hours: 9, late: false },
      // a flag on a day not worked is not a late day
      { status: 'ABSENT', hours: null, late: true },
    ]);
    expect(t.late).toBe(4);
    expect(t.present).toBe(4);
    expect(t.halfDay).toBe(1);
  });

  it('says what P counts', () => {
    expect(TOTAL_COLUMNS[0]).toMatchObject({
      key: 'present',
      title: 'Full days present (late and no check-out included; half days are in HD)',
    });
  });

  it('is all zero for an empty month', () => {
    expect(countTotals([]).present).toBe(0);
    expect(countTotals([]).hours).toBe(0);
  });
});

describe('Today board', () => {
  const row = (name: string, status: string, checkInAt: string | null = null): TodayRow => ({
    userId: name.length,
    name,
    status,
    checkInAt,
    checkOutAt: null,
    hours: null,
  });

  it('counts who is in, late included, and who is away', () => {
    const c = countToday([
      row('A', 'IN', '09:20'),
      row('B', 'LATE', '10:05'),
      row('C', 'PRESENT', '09:00'),
      row('D', 'NOT_IN_YET'),
      row('E', 'ABSENT'),
      row('F', 'LEAVE'),
      row('G', 'HALF_LEAVE'),
    ]);
    expect(c).toEqual({ staff: 7, in: 3, late: 1, notIn: 1, absent: 1, onLeave: 2, off: 0, outside: 0, noLocation: 0 });
  });

  it('counts who checked in outside the office or without a location', () => {
    const c = countToday([
      { ...row('A', 'IN', '09:20'), checkInLocation: { place: 'OUTSIDE', distanceMeters: 5000 } },
      { ...row('B', 'PRESENT', '09:00'), checkInLocation: { place: 'NONE', issue: 'UNAVAILABLE' } },
      { ...row('C', 'IN', '09:10'), checkInLocation: { place: 'OFFICE' } },
      row('D', 'IN', '09:15'),
      { ...row('E', 'IN', '12:05'), checkInLocation: { place: 'REMOTE' } },
    ]);
    expect(c.outside).toBe(1);
    expect(c.noLocation).toBe(1);
    expect(c.in).toBe(5);
  });

  it('counts someone late who is still working (IN with the late flag) as late', () => {
    const c = countToday([{ ...row('A', 'IN', '10:10'), late: true }, row('B', 'IN', '09:10')]);
    expect(c.in).toBe(2);
    expect(c.late).toBe(1);
  });

  it('puts who is in first, then not in yet, absent, on leave', () => {
    const sorted = sortTodayRows([
      row('Zed', 'LEAVE'),
      row('Amy', 'ABSENT'),
      row('Bob', 'NOT_IN_YET'),
      row('Cat', 'LATE', '10:00'),
      row('Dan', 'IN', '09:00'),
      row('Eve', 'IN', '09:10'),
    ]);
    expect(sorted.map((r) => r.name)).toEqual(['Dan', 'Eve', 'Cat', 'Bob', 'Amy', 'Zed']);
  });
});

describe('checkButtonState', () => {
  it('offers a check-in first', () => {
    expect(checkButtonState({ checkInAt: null, checkOutAt: null, canCheckIn: true, canCheckOut: false })).toEqual({
      kind: 'in',
      text: 'Check in',
    });
  });

  it('shows the check-in time and offers a check-out', () => {
    expect(
      checkButtonState({ checkInAt: '2026-12-06T09:42:00', checkOutAt: null, canCheckIn: false, canCheckOut: true }),
    ).toEqual({ kind: 'out', text: 'Checked in 9:42 AM · Check out', since: '9:42 AM' });
  });

  it('shows the day once checked out', () => {
    expect(
      checkButtonState({ checkInAt: '09:42', checkOutAt: '18:35', canCheckIn: false, canCheckOut: true }).text,
    ).toBe('Done · 9:42 AM–6:35 PM');
  });

  it('shows nothing when neither is possible', () => {
    expect(checkButtonState({ checkInAt: null, checkOutAt: null, canCheckIn: false, canCheckOut: false }).kind).toBe('none');
  });
});

describe('leave', () => {
  const today = '2026-12-06';
  const form = (startDate: string, endDate: string, halfDay = false) => ({ startDate, endDate, halfDay });

  it('counts the days', () => {
    expect(leaveDays('2026-12-07', '2026-12-09', false)).toBe(3);
    expect(leaveDays('2026-12-07', '2026-12-07', true)).toBe(0.5);
  });

  it('accepts a plain request', () => {
    expect(leaveProblem(form('2026-12-10', '2026-12-12'), today)).toBeNull();
    expect(leaveProblem(form('2026-12-10', '2026-12-10', true), today)).toBeNull();
  });

  it('refuses an end before the start', () => {
    expect(leaveProblem(form('2026-12-12', '2026-12-10'), today)).toMatch(/before the first day/);
  });

  it('allows a half day only on a single day', () => {
    expect(leaveProblem(form('2026-12-10', '2026-12-11', true), today)).toMatch(/one day only/);
  });

  it('caps a request at 60 days', () => {
    expect(leaveProblem(form('2026-12-10', addDays('2026-12-10', 59)), today)).toBeNull();
    expect(leaveProblem(form('2026-12-10', addDays('2026-12-10', 60)), today)).toMatch(/at most 60/);
  });

  it('does not reach more than 30 days back', () => {
    expect(leaveProblem(form(addDays(today, -30), addDays(today, -30)), today)).toBeNull();
    expect(leaveProblem(form(addDays(today, -31), addDays(today, -31)), today)).toMatch(/30 days ago/);
  });

  it('refuses an overlap with their own waiting or approved leave, not a refused or cancelled one', () => {
    const mine: Pick<LeaveRequest, 'startDate' | 'endDate' | 'status'>[] = [
      { startDate: '2026-12-10', endDate: '2026-12-12', status: 'APPROVED' },
      { startDate: '2026-12-20', endDate: '2026-12-20', status: 'REFUSED' },
      { startDate: '2026-12-22', endDate: '2026-12-23', status: 'CANCELLED' },
    ];
    expect(leaveProblem(form('2026-12-12', '2026-12-14'), today, mine)).toMatch(/already asked/);
    expect(leaveProblem(form('2026-12-20', '2026-12-23'), today, mine)).toBeNull();
    expect(leaveProblem(form('2026-12-13', '2026-12-14'), today, mine)).toBeNull();
  });

  it('lets waiting and future approved leave be cancelled', () => {
    expect(canCancelLeave({ status: 'PENDING', startDate: '2026-12-01' }, today)).toBe(true);
    expect(canCancelLeave({ status: 'APPROVED', startDate: '2026-12-07' }, today)).toBe(true);
    expect(canCancelLeave({ status: 'APPROVED', startDate: today }, today)).toBe(false);
    expect(canCancelLeave({ status: 'REFUSED', startDate: '2026-12-20' }, today)).toBe(false);
    expect(canCancelLeave({ status: 'CANCELLED', startDate: '2026-12-20' }, today)).toBe(false);
  });

  it("follows the server's own answer when it sends one", () => {
    expect(canCancelLeave({ status: 'APPROVED', startDate: '2026-12-20', canCancel: false }, today)).toBe(false);
    expect(canCancelLeave({ status: 'APPROVED', startDate: today, canCancel: true }, today)).toBe(true);
  });

  it('lists waiting requests first, oldest first, then the rest newest first', () => {
    const list = sortLeaveRequests([
      { id: 1, status: 'APPROVED', startDate: '2026-11-01' },
      { id: 2, status: 'PENDING', startDate: '2026-12-20' },
      { id: 3, status: 'REFUSED', startDate: '2026-12-01' },
      { id: 4, status: 'PENDING', startDate: '2026-12-10' },
    ]);
    expect(list.map((r) => r.id)).toEqual([4, 2, 3, 1]);
  });
});

describe('correctionProblem', () => {
  const ok = { checkInAt: '09:30', checkOutAt: '18:30', reason: 'Forgot to check out' };

  it('accepts times with a reason', () => {
    expect(correctionProblem(ok, false)).toBeNull();
    expect(correctionProblem({ ...ok, checkOutAt: '' }, false)).toBeNull();
  });

  it('accepts clearing both times (removes the record)', () => {
    expect(correctionProblem({ checkInAt: '', checkOutAt: '', reason: 'Was on leave' }, false)).toBeNull();
  });

  it('refuses a day still to come', () => {
    expect(correctionProblem(ok, true)).toMatch(/not come yet/);
  });

  it('wants the check-out after the check-in', () => {
    expect(correctionProblem({ ...ok, checkOutAt: '09:30' }, false)).toMatch(/after check-in/);
    expect(correctionProblem({ ...ok, checkOutAt: '08:00' }, false)).toMatch(/after check-in/);
  });

  it('wants a check-in with a check-out', () => {
    expect(correctionProblem({ ...ok, checkInAt: '' }, false)).toMatch(/check-in time too/);
  });

  it('wants a reason, not too long', () => {
    expect(correctionProblem({ ...ok, reason: '  ' }, false)).toMatch(/why/);
    expect(correctionProblem({ ...ok, reason: 'x'.repeat(256) }, false)).toMatch(/255/);
  });
});

describe('startDateProblem', () => {
  it('accepts today and earlier days', () => {
    expect(startDateProblem('2026-12-06', '2026-12-06')).toBeNull();
    expect(startDateProblem('2026-11-15', '2026-12-06')).toBeNull();
  });

  it('refuses a day still to come and an empty date', () => {
    expect(startDateProblem('2026-12-07', '2026-12-06')).toMatch(/not come yet/);
    expect(startDateProblem('', '2026-12-06')).toMatch(/Pick/);
  });
});

describe('rulesProblem', () => {
  it('accepts the defaults', () => {
    expect(rulesProblem(DEFAULT_RULES)).toBeNull();
  });

  it('wants the office to close after it opens', () => {
    expect(rulesProblem({ ...DEFAULT_RULES, officeEnd: '09:00' })).toMatch(/close after/);
  });

  it('checks the numbers', () => {
    expect(rulesProblem({ ...DEFAULT_RULES, lateAfterMinutes: -1 })).toMatch(/Late after/);
    expect(rulesProblem({ ...DEFAULT_RULES, lateAfterMinutes: 2.5 })).toMatch(/Late after/);
    expect(rulesProblem({ ...DEFAULT_RULES, halfDayHours: 0 })).toMatch(/Half-day/);
    expect(rulesProblem({ ...DEFAULT_RULES, halfDayHours: Number.NaN })).toMatch(/Half-day/);
    // The server keeps whole hours, 1 to 12.
    expect(rulesProblem({ ...DEFAULT_RULES, halfDayHours: 4.5 })).toMatch(/Half-day/);
    expect(rulesProblem({ ...DEFAULT_RULES, halfDayHours: 13 })).toMatch(/Half-day/);
    expect(rulesProblem({ ...DEFAULT_RULES, halfDayHours: 12 })).toBeNull();
  });

  it('keeps at least one working day', () => {
    expect(
      rulesProblem({
        ...DEFAULT_RULES,
        weeklyOff: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'],
      }),
    ).toMatch(/working day/);
  });
});

describe('attendance tabs', () => {
  const staff = (over: Partial<AttendanceTabAccess> = {}): AttendanceTabAccess => ({
    isSuperAdmin: false,
    mark: true,
    leave: true,
    register: false,
    approveLeave: false,
    ...over,
  });

  it('gives staff on the defaults their own attendance only', () => {
    expect(allowedAttendanceTabs(staff())).toEqual(['mine']);
  });

  it('keeps "My attendance" while either marking or leave is allowed', () => {
    expect(allowedAttendanceTabs(staff({ mark: false }))).toEqual(['mine']);
    expect(allowedAttendanceTabs(staff({ leave: false }))).toEqual(['mine']);
    expect(allowedAttendanceTabs(staff({ mark: false, leave: false }))).toEqual([]);
  });

  it('adds the board and register, and leave requests, as allowed', () => {
    expect(allowedAttendanceTabs(staff({ register: true }))).toEqual(['mine', 'today', 'register']);
    expect(allowedAttendanceTabs(staff({ register: true, approveLeave: true }))).toEqual([
      'mine',
      'today',
      'register',
      'leave',
    ]);
  });

  it('gives the administrator everything but "My attendance" (they do not check in)', () => {
    expect(
      allowedAttendanceTabs({ isSuperAdmin: true, mark: true, leave: true, register: true, approveLeave: true }),
    ).toEqual(['today', 'register', 'leave', 'settings']);
  });

  it('opens the asked-for tab only when allowed', () => {
    expect(pickAttendanceTab('register', ['mine', 'today', 'register'])).toBe('register');
    expect(pickAttendanceTab('settings', ['mine'])).toBe('mine');
    expect(pickAttendanceTab(null, ['today', 'register'])).toBe('today');
    expect(pickAttendanceTab('mine', [])).toBeNull();
  });
});

describe('12-hour time picking', () => {
  it('splits HH:mm into hour, minutes and AM/PM', () => {
    expect(toClock12('21:50')).toEqual({ hour: 9, minute: 50, pm: true });
    expect(toClock12('09:05')).toEqual({ hour: 9, minute: 5, pm: false });
    expect(toClock12('00:15')).toEqual({ hour: 12, minute: 15, pm: false });
    expect(toClock12('12:00')).toEqual({ hour: 12, minute: 0, pm: true });
    expect(toClock12('')).toBeNull();
    expect(toClock12('25:00')).toBeNull();
  });

  it('puts them back together as HH:mm', () => {
    expect(fromClock12({ hour: 9, minute: 50, pm: true })).toBe('21:50');
    expect(fromClock12({ hour: 9, minute: 5, pm: false })).toBe('09:05');
    expect(fromClock12({ hour: 12, minute: 15, pm: false })).toBe('00:15');
    expect(fromClock12({ hour: 12, minute: 0, pm: true })).toBe('12:00');
  });

  it('goes round every minute of the day', () => {
    for (let m = 0; m < 24 * 60; m += 1) {
      const hhmm = `${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`;
      const parts = toClock12(hhmm);
      expect(parts && fromClock12(parts)).toBe(hhmm);
    }
  });
});

describe('a staff member\'s own hours', () => {
  it('accepts both or neither', () => {
    expect(staffHoursProblem('12:00', '21:00', 15)).toBeNull();
    expect(staffHoursProblem('', '', 15)).toBeNull();
    expect(staffHoursProblem('12:00', '', 15)).toMatch(/both/);
    expect(staffHoursProblem('', '21:00', 15)).toMatch(/both/);
  });

  it('keeps the day within one day', () => {
    expect(staffHoursProblem('21:00', '12:00', 15)).toMatch(/start before it ends/);
    expect(staffHoursProblem('12:00', '12:00', 15)).toMatch(/start before it ends/);
    expect(staffHoursProblem('23:50', '23:59', 15)).toMatch(/within the day/);
    expect(staffHoursProblem('9:00', '18:00', 15)).toMatch(/like 9:30 AM/);
  });

  it('reads the hours next to a name', () => {
    expect(ownHoursText('12:00', '21:00', false)).toBe('Own hours 12:00 PM–9:00 PM');
    expect(ownHoursText('12:00', '21:00', true)).toBe('Own hours 12:00 PM–9:00 PM · Remote');
    expect(ownHoursText(null, null, true)).toBe('Remote');
    expect(ownHoursText(null, null, false)).toBe('');
    expect(ownHoursText(undefined, undefined, undefined)).toBe('');
  });
});

