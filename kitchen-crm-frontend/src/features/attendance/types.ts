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
 * shows a dash. LEAVE and HALF_LEAVE are approved leave the month's paid leave days cover;
 * LEAVE_UNPAID and HALF_LEAVE_UNPAID approved leave beyond them (loss of pay). A holiday or weekly
 * off inside a leave stays a HOLIDAY or WEEKLY_OFF and spends no paid leave.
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
  | 'LEAVE_UNPAID'
  | 'HALF_LEAVE_UNPAID'
  | 'HOLIDAY'
  | 'WEEKLY_OFF'
  | 'NOT_IN_YET'
  | 'ABSENT';

/**
 * Where a check-in or check-out was done from, from the phone's GPS. Worked out against the office
 * location each time it is read, never stored: OFFICE within the radius, OUTSIDE beyond it,
 * NO_OFFICE while no office location is set, NONE when done without a location (issue says why),
 * REMOTE for someone who works away from the office (never judged against it, nor flagged).
 * A day with nothing to say (from before locations were kept, or set by hand) has no location.
 */
export type LocationPlace = 'OFFICE' | 'OUTSIDE' | 'NO_OFFICE' | 'NONE' | 'REMOTE';

/** Why the phone gave no location. The screens send the first four; the server adds the others. */
export type LocationIssue = 'DENIED' | 'UNAVAILABLE' | 'TIMEOUT' | 'UNSUPPORTED' | 'NOT_SENT' | 'INVALID';

export interface CheckLocation {
  /** Degrees; absent when done without a location. */
  latitude?: number | null;
  longitude?: number | null;
  /** How far off the phone said it might be, metres. */
  accuracyMeters?: number | null;
  /** Metres from the office; absent without an office location. */
  distanceMeters?: number | null;
  place: LocationPlace | string;
  issue?: LocationIssue | string | null;
  /**
   * The place in words ("MG Road, Ernakulam, Kochi, Kerala, India"), looked up from the position
   * by OpenStreetMap a moment after the check-in; absent until then, or when nothing is known there.
   */
  address?: string | null;
}

/** Why there is no photo. The screens send the first four; the server adds the others. */
export type PhotoIssue = 'DENIED' | 'UNAVAILABLE' | 'TIMEOUT' | 'UNSUPPORTED' | 'NOT_SENT' | 'INVALID';

/**
 * The photo of a check-in or check-out: its id (GET /photos/{id} gives the picture), or why there
 * is none. A day from before photos were taken, or one set by hand, has neither and is not sent.
 */
export interface CheckPhoto {
  id?: number | null;
  issue?: PhotoIssue | string | null;
}

/** POST /check-in and /check-out. A location and a photo, or the reason there is none; never a time. */
export interface CheckBody {
  note?: string;
  latitude?: number;
  longitude?: number;
  accuracy?: number;
  locationIssue?: LocationIssue;
  /** A JPEG data URL from the phone's camera. */
  photo?: string;
  photoIssue?: PhotoIssue;
}

/** PUT /settings/office-location. Latitude and longitude both null remove the office location. */
export interface OfficeLocationBody {
  latitude: number | null;
  longitude: number | null;
  radiusMeters?: number;
}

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
  checkInLocation?: CheckLocation | null;
  checkOutLocation?: CheckLocation | null;
  checkInPhoto?: CheckPhoto | null;
  checkOutPhoto?: CheckPhoto | null;
  /** "HH:mm": when this person's day starts and ends (their own hours when they have them). */
  officeStart: string;
  officeEnd: string;
  /** True when officeStart and officeEnd are this person's own hours, not the office's. */
  ownHours?: boolean | null;
  /** Works away from the office: the button does not ask for a location. */
  remote?: boolean | null;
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
  /**
   * Of the working days it covers, how many the month's paid leave days pay for and how many are
   * without pay, as the server works it out for waiting and approved requests (null for others).
   */
  paidDays?: number | string | null;
  unpaidDays?: number | string | null;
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
  checkInLocation?: CheckLocation | null;
  /** Where the last check-out was done from. */
  checkOutLocation?: CheckLocation | null;
  checkInPhoto?: CheckPhoto | null;
  checkOutPhoto?: CheckPhoto | null;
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
  /** Approved leave beyond the month's paid leave days (loss of pay), full and half days. */
  unpaidLeave: number;
  unpaidHalfLeave: number;
  /** Hours worked in the month (decimal). */
  hours: number;
  /** Check-ins outside the office (needs an office location). */
  outsideOffice?: number;
  /** Check-ins without a location. */
  noLocation?: number;
  /** The month's paid leave days (the office's number or the person's own), used, and left. */
  paidLeaveDays?: number | string | null;
  paidLeaveTaken?: number | string | null;
  paidLeaveLeft?: number | string | null;
  /** Absent days plus leave without pay (a half day counts half). */
  lossOfPayDays?: number | string | null;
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
  checkInLocation?: CheckLocation | null;
  checkOutLocation?: CheckLocation | null;
  checkInPhoto?: CheckPhoto | null;
  checkOutPhoto?: CheckPhoto | null;
  /** "HH:mm", their own hours; both absent when they keep the office hours. */
  workStart?: string | null;
  workEnd?: string | null;
  /** Works away from the office. */
  remote?: boolean | null;
  /** Their own days off instead of the office's (an empty list: none); absent when they keep the office's. */
  ownWeeklyOff?: DayOfWeekName[] | null;
  /** Their own paid leave days a month; absent when they keep the office's number. */
  ownPaidLeaveDays?: number | string | null;
}

export interface RegisterStaff {
  userId: number;
  name: string;
  staffTypeLabel?: string | null;
  /** False for someone made inactive since (listed only when they worked in the month). */
  active?: boolean;
  /** "HH:mm", their own hours; both absent when they keep the office hours. */
  workStart?: string | null;
  workEnd?: string | null;
  /** Works away from the office. */
  remote?: boolean | null;
  /** Their own days off instead of the office's (an empty list: none); absent when they keep the office's. */
  ownWeeklyOff?: DayOfWeekName[] | null;
  /** Their own paid leave days a month; absent when they keep the office's number. */
  ownPaidLeaveDays?: number | string | null;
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
   * Paid leave days a month for everyone (whole or half days, 0 to 31). Approved leave on working
   * days is paid while they last and leave without pay after; unused days lapse with the month.
   * Left out when saving, the server keeps the number as it is.
   */
  paidLeaveDays?: number | string | null;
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
  /** The office's position for check-in locations; absent while not set. */
  officeLatitude?: number | null;
  officeLongitude?: number | null;
  /** Metres from it that still count as the office. */
  officeRadiusMeters?: number | null;
}

/** GET /staff-hours: one active staff member, with whatever rules of their own they have. */
export interface StaffHours {
  userId: number;
  name: string;
  staffTypeLabel?: string | null;
  /** "HH:mm" on the office clock; both null for the office hours. */
  workStart: string | null;
  workEnd: string | null;
  remote: boolean;
  /** Their own days off (an empty list: none); null for the office's. */
  weeklyOff?: DayOfWeekName[] | null;
  /** Their own paid leave days a month; null for the office's number. */
  paidLeaveDays?: number | string | null;
}

/**
 * PUT /staff-hours. Both times null for the office hours, weeklyOff null for the office's days
 * off, paidLeaveDays null for the office's number; everything null and not remote puts the
 * person back on the office rules.
 */
export interface StaffHoursBody {
  userId: number;
  workStart: string | null;
  workEnd: string | null;
  remote: boolean;
  weeklyOff?: DayOfWeekName[] | null;
  paidLeaveDays?: number | null;
}

/** GET /leave/staff: an active staff member whose leave an approver can record. */
export interface StaffPick {
  userId: number;
  name: string;
  staffTypeLabel?: string | null;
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

/** POST /leave (own request) and POST /leave/record (an approver records someone's, approved at once). */
export interface AskLeaveBody {
  startDate: string;
  endDate: string;
  halfDay: boolean;
  reason?: string;
  /** Only for /leave/record: whose leave it is. */
  userId?: number;
}

/* ---------- The daily work summary ---------- */

/** A staff member's own summary of one day (GET/PUT /attendance/me/work-summary). */
export interface WorkSummary {
  /** yyyy-MM-dd, the day this note is about. */
  date: string;
  /** yyyy-MM-dd, the server's today. */
  today: string;
  /** False for the administrator, who keeps no attendance. */
  staff: boolean;
  /** '' when nothing is written yet. */
  summary: string;
  /** "2026-12-18T17:42:10", or null when nothing is written. */
  updatedAt: string | null;
  /** Whether it may still be changed: today or yesterday. */
  editable: boolean;
  maxChars: number;
  /** The day's voice message, when there is one: its id for playing it, its length, when it was saved. */
  voiceId?: number | null;
  voiceSeconds?: number | null;
  voiceAt?: string | null;
  /** The longest voice message kept, in seconds. */
  maxVoiceSeconds?: number;
}

/** Save one's own summary of a day; an empty summary removes the note. */
export interface SaveWorkSummaryBody {
  date: string;
  summary: string;
}

/** One staff member on the "Daily work" tab. */
export interface DailyWorkRow {
  userId: number;
  name: string;
  staffTypeLabel?: string | null;
  active: boolean;
  /** "HH:mm", or null. */
  checkInAt: string | null;
  checkOutAt: string | null;
  /** null when they wrote nothing that day. */
  summary: string | null;
  updatedAt: string | null;
  /** The day's voice message, when they recorded one. */
  voiceId?: number | null;
  voiceSeconds?: number | null;
}

/** Everyone's summary for one day (GET /attendance/work-summaries): writers first, then the rest. */
export interface DailyWork {
  date: string;
  today: string;
  written: number;
  rows: DailyWorkRow[];
}
