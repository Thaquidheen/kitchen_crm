/**
 * Attendance shapes, as the server sends them (/api/v1/attendance).
 *
 * Every time here comes from the server clock. Times are naive local date-times
 * ("2026-12-06T09:42:00") or plain "HH:mm"; the screens split the strings and never put them
 * through new Date(), which would shift them into the browser's own timezone.
 */

/**
 * How a day went for one person. Worked out by the server on every read, never stored.
 * FUTURE (after today) shows nothing; BEFORE_START (before the person's account existed or before
 * attendance started) and AFTER_END (after the last check-in of someone made inactive) a dash, and
 * neither counts in the totals; anything the server adds later that the screens do not know also
 * shows a dash.
 */
export type DayStatus =
  | 'FUTURE'
  | 'BEFORE_START'
  | 'AFTER_END'
  | 'IN'
  | 'PRESENT'
  | 'LATE'
  | 'HALF_DAY'
  | 'NO_CHECKOUT'
  | 'LEAVE'
  | 'HALF_LEAVE'
  | 'HOLIDAY'
  | 'WEEKLY_OFF'
  | 'NOT_IN_YET'
  | 'ABSENT';

export type DayOfWeekName = 'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY';

/** GET /me/today, and the answer to a check-in or check-out. */
export interface MyToday {
  /** yyyy-MM-dd, the server's today. */
  date: string;
  status: DayStatus | string | null;
  /** Checked in after office start + the grace minutes, whatever the status says (IN can be late). */
  late?: boolean | null;
  checkInAt: string | null;
  checkOutAt: string | null;
  /** Hours worked so far (decimal), null before a check-in. */
  hoursWorked: number | null;
  canCheckIn: boolean;
  canCheckOut: boolean;
  /** "HH:mm" */
  officeStart: string;
  officeEnd: string;
}

export interface LeaveRequest {
  id: number;
  userId?: number;
  name?: string;
  /** yyyy-MM-dd */
  startDate: string;
  endDate: string;
  halfDay: boolean;
  /** Days the request covers (0.5 for a half day). */
  days?: number;
  /** The server's answer to "may the person still take it back". */
  canCancel?: boolean | null;
  reason?: string | null;
  status: LeaveStatus;
  decidedByName?: string | null;
  decidedAt?: string | null;
  decisionNote?: string | null;
  createdAt?: string;
}

export type LeaveStatus = 'PENDING' | 'APPROVED' | 'REFUSED' | 'CANCELLED';

/** One day of one person. */
export interface AttendanceDay {
  /** yyyy-MM-dd */
  date: string;
  status: DayStatus | string | null;
  /** Checked in late, whatever the status says (a late half day is HALF_DAY). */
  late?: boolean | null;
  checkInAt: string | null;
  checkOutAt: string | null;
  hours: number | null;
  /** Someone set or changed the times by hand. */
  corrected?: boolean;
  correctedByName?: string | null;
  correctionReason?: string | null;
  /** The approved leave covering the day (own month only). */
  leave?: Partial<LeaveRequest> | null;
}

export interface AttendanceTotals {
  present: number;
  late: number;
  halfDay: number;
  absent: number;
  leave: number;
  halfLeave: number;
  holiday: number;
  weeklyOff: number;
  noCheckout: number;
  /** Hours worked in the month (decimal). */
  hours: number;
}

/** GET /me/month */
export interface MyMonth {
  /** yyyy-MM */
  month: string;
  days: AttendanceDay[];
  totals?: AttendanceTotals | null;
}

/** One row of GET /today. */
export interface TodayRow {
  userId: number;
  name: string;
  staffTypeLabel?: string | null;
  status: DayStatus | string | null;
  /** Checked in late, whatever the status says (someone late and still working is IN). */
  late?: boolean | null;
  checkInAt: string | null;
  checkOutAt: string | null;
  hours: number | null;
}

export interface RegisterStaff {
  userId: number;
  name: string;
  staffTypeLabel?: string | null;
  /** False for someone made inactive since (listed only when they worked in the month). */
  active?: boolean;
  days: AttendanceDay[];
  totals: AttendanceTotals;
}

/** GET /register */
export interface AttendanceRegister {
  month: string;
  /** yyyy-MM-dd, the server's today. */
  today?: string;
  /** yyyy-MM-dd, every day of the month. */
  days: string[];
  staff: RegisterStaff[];
}

export interface Holiday {
  id: number;
  /** yyyy-MM-dd */
  date: string;
  name: string;
}

export interface AttendanceRules {
  /** "HH:mm" */
  officeStart: string;
  officeEnd: string;
  lateAfterMinutes: number;
  halfDayHours: number;
  weeklyOff: DayOfWeekName[];
  /**
   * yyyy-MM-dd, not after today: days before it are not counted for anybody. Sent when saving;
   * left out, the server keeps the start as it is.
   */
  startDate?: string;
}

/** GET /settings */
export interface AttendanceSettings extends AttendanceRules {
  /** Always sent: the administrator's date, or else the first check-in (today while there is none). */
  startDate: string;
  /** True when the administrator chose the start date; false when it follows the first check-in. */
  startDateSet?: boolean;
  /** yyyy-MM-dd, the server's today: the screens go by it, not by the browser's calendar. */
  today: string;
  holidays: Holiday[];
}

/** PUT /records: set or clear one person's day. Both times null removes the record. */
export interface CorrectRecordBody {
  userId: number;
  date: string;
  /** "HH:mm" or null */
  checkInAt: string | null;
  checkOutAt: string | null;
  reason: string;
}

export interface AskLeaveBody {
  startDate: string;
  endDate: string;
  halfDay: boolean;
  reason?: string;
}
