/**
 * Attendance API - RTK Query endpoints under /api/v1/attendance.
 *
 * Every time is stamped by the server clock: a check-in or check-out sends a note, where the phone
 * was and a photo (or why there is none), never a time from the browser.
 */
import { baseApi } from '@/app/baseApi';
import type { ApiResponse } from '@/types/api.types';
import type {
  AskLeaveBody,
  AttendanceDay,
  AttendanceRegister,
  AttendanceRules,
  AttendanceSettings,
  CheckBody,
  LeaveRequest,
  MyMonth,
  MyToday,
  OfficeLocationBody,
  TodayRow,
  CorrectRecordBody,
  DailyWork,
  SaveWorkSummaryBody,
  StaffHours,
  StaffHoursBody,
  StaffPick,
  WorkSummary,
} from './types';

const unwrap = <T,>(fallback: string) => (r: ApiResponse<T>): T => {
  if (r.success) {return r.data as T;}
  throw new Error(r.message || fallback);
};

// The tag is added here rather than in baseApi so the whole module lives in this folder.
// Tags: ME = the signed-in person's own day, month and requests; BOARD = the Today board and the
// register; LEAVE = the requests list; SETTINGS = rules and holidays; STAFF_HOURS = each person's
// own rules; STAFF = the list of active staff. A check-in changes the person's own day and the
// board; a correction, a decision or a rule change can change anybody's day, so those refresh
// everything.
const api = baseApi.enhanceEndpoints({ addTagTypes: ['Attendance'] });
const ME = { type: 'Attendance', id: 'ME' } as const;
const BOARD = { type: 'Attendance', id: 'BOARD' } as const;
const LEAVE = { type: 'Attendance', id: 'LEAVE' } as const;
const SETTINGS = { type: 'Attendance', id: 'SETTINGS' } as const;
const STAFF_HOURS = { type: 'Attendance', id: 'STAFF_HOURS' } as const;
const STAFF = { type: 'Attendance', id: 'STAFF' } as const;
// The daily work summary: MY_WORK = one's own notes, DAILY_WORK = everyone's for a day.
const MY_WORK = { type: 'Attendance', id: 'MY_WORK' } as const;
const DAILY_WORK = { type: 'Attendance', id: 'DAILY_WORK' } as const;

export const attendanceAPI = api.injectEndpoints({
  endpoints: (builder) => ({
    getMyWorkSummary: builder.query<WorkSummary, string>({
      query: (date) => ({ url: '/attendance/me/work-summary', params: { date } }),
      transformResponse: unwrap<WorkSummary>('Failed to load your work summary'),
      providesTags: [MY_WORK],
    }),
    saveMyWorkSummary: builder.mutation<WorkSummary, SaveWorkSummaryBody>({
      query: (body) => ({ url: '/attendance/me/work-summary', method: 'PUT', body }),
      transformResponse: unwrap<WorkSummary>('Could not save your work summary'),
      // The answer is the saved note: put it straight into the card's cache, so the box never
      // shows the old text while a re-read is on its way (typing then would build on it).
      async onQueryStarted(_body, { dispatch, queryFulfilled }) {
        try {
          const { data } = await queryFulfilled;
          dispatch(attendanceAPI.util.upsertQueryData('getMyWorkSummary', data.date, data));
        } catch {
          // The card shows the error; nothing to put back.
        }
      },
      invalidatesTags: [DAILY_WORK],
    }),
    /** The day's voice message; a new one replaces the old. The answer is the day's summary as saved. */
    saveMyWorkSummaryVoice: builder.mutation<WorkSummary, { date: string; audio: Blob; seconds?: number | null }>({
      query: ({ date, audio, seconds }) => {
        const form = new FormData();
        form.append('date', date);
        const name = audio.type.includes('mp4') ? 'voice.m4a' : audio.type.includes('ogg') ? 'voice.ogg' : 'voice.webm';
        form.append('audio', audio, name);
        if (seconds !== null && seconds !== undefined) {form.append('audioSeconds', String(Math.round(seconds)));}
        return {
          url: '/attendance/me/work-summary/voice',
          method: 'POST',
          body: form,
          headers: { 'X-Skip-Json-Content-Type': 'true' },
        };
      },
      transformResponse: unwrap<WorkSummary>('Could not save the voice message'),
      async onQueryStarted(_body, { dispatch, queryFulfilled }) {
        try {
          const { data } = await queryFulfilled;
          dispatch(attendanceAPI.util.upsertQueryData('getMyWorkSummary', data.date, data));
        } catch {
          // The card shows the error.
        }
      },
      invalidatesTags: [DAILY_WORK],
    }),
    deleteMyWorkSummaryVoice: builder.mutation<WorkSummary, string>({
      query: (date) => ({ url: '/attendance/me/work-summary/voice', method: 'DELETE', params: { date } }),
      transformResponse: unwrap<WorkSummary>('Could not remove the voice message'),
      async onQueryStarted(_date, { dispatch, queryFulfilled }) {
        try {
          const { data } = await queryFulfilled;
          dispatch(attendanceAPI.util.upsertQueryData('getMyWorkSummary', data.date, data));
        } catch {
          // The card shows the error.
        }
      },
      invalidatesTags: [DAILY_WORK],
    }),
    /** A voice message as a data URL (it needs the sign-in, so it cannot be linked). An id is always the same recording. */
    getWorkSummaryVoice: builder.query<string, number>({
      query: (id) => ({
        url: `/attendance/work-summaries/voice/${id}`,
        responseHandler: async (response) => {
          if (!response.ok) {return response.json().catch(() => null);}
          const blob = await response.blob();
          return new Promise<string>((resolve, reject) => {
            const reader = new FileReader();
            reader.onload = () => resolve(reader.result as string);
            reader.onerror = () => reject(reader.error);
            reader.readAsDataURL(blob);
          });
        },
      }),
      keepUnusedDataFor: 300,
    }),
    getDailyWork: builder.query<DailyWork, string>({
      query: (date) => ({ url: '/attendance/work-summaries', params: { date } }),
      transformResponse: unwrap<DailyWork>('Failed to load the daily work summaries'),
      providesTags: [DAILY_WORK],
    }),
    getMyToday: builder.query<MyToday, void>({
      query: () => '/attendance/me/today',
      transformResponse: unwrap<MyToday>('Failed to load your attendance'),
      providesTags: [ME],
    }),
    checkIn: builder.mutation<MyToday, CheckBody | void>({
      query: (body) => ({ url: '/attendance/check-in', method: 'POST', body: body ?? {} }),
      transformResponse: unwrap<MyToday>('Could not check in'),
      invalidatesTags: [ME, BOARD],
    }),
    checkOut: builder.mutation<MyToday, CheckBody | void>({
      query: (body) => ({ url: '/attendance/check-out', method: 'POST', body: body ?? {} }),
      transformResponse: unwrap<MyToday>('Could not check out'),
      invalidatesTags: [ME, BOARD],
    }),
    getMyMonth: builder.query<MyMonth, string>({
      query: (month) => ({ url: '/attendance/me/month', params: { month } }),
      transformResponse: unwrap<MyMonth>('Failed to load your month'),
      providesTags: [ME],
    }),

    /**
     * A check-in's photo as a data URL (it needs the sign-in, so an <img> cannot load it by its
     * address). An id always means the same picture: a new photo gets a new id.
     */
    getAttendancePhoto: builder.query<string, number>({
      query: (id) => ({
        url: `/attendance/photos/${id}`,
        responseHandler: async (response) => {
          if (!response.ok) {return response.json().catch(() => null);}
          const blob = await response.blob();
          return new Promise<string>((resolve, reject) => {
            const reader = new FileReader();
            reader.onload = () => resolve(reader.result as string);
            reader.onerror = () => reject(reader.error);
            reader.readAsDataURL(blob);
          });
        },
      }),
      keepUnusedDataFor: 300,
    }),

    getTodayBoard: builder.query<TodayRow[], void>({
      query: () => '/attendance/today',
      transformResponse: (r: ApiResponse<TodayRow[]>) => unwrap<TodayRow[]>('Failed to load today')(r) ?? [],
      providesTags: [BOARD],
    }),
    getRegister: builder.query<AttendanceRegister, string>({
      query: (month) => ({ url: '/attendance/register', params: { month } }),
      transformResponse: unwrap<AttendanceRegister>('Failed to load the register'),
      providesTags: [BOARD],
    }),
    /** Downloads the month as an Excel file (built by the server; needs the sign-in token, so not a plain link). */
    downloadRegister: builder.mutation<null, string>({
      query: (month) => ({
        url: '/attendance/register/export',
        params: { month },
        responseHandler: async (response) => {
          if (!response.ok) {return response.json().catch(() => null);}
          const blob = await response.blob();
          const url = URL.createObjectURL(blob);
          const a = document.createElement('a');
          a.href = url;
          a.download = `attendance-${month}.xlsx`;
          document.body.appendChild(a);
          a.click();
          a.remove();
          setTimeout(() => URL.revokeObjectURL(url), 1000);
          return null;
        },
      }),
    }),
    correctRecord: builder.mutation<AttendanceDay, CorrectRecordBody>({
      query: (body) => ({ url: '/attendance/records', method: 'PUT', body }),
      transformResponse: unwrap<AttendanceDay>('Could not save the times'),
      // The person's own screens show the day too.
      invalidatesTags: [BOARD, ME],
    }),

    askLeave: builder.mutation<LeaveRequest, AskLeaveBody>({
      query: (body) => ({ url: '/attendance/leave', method: 'POST', body }),
      transformResponse: unwrap<LeaveRequest>('Could not send the request'),
      invalidatesTags: [LEAVE],
    }),
    getMyLeave: builder.query<LeaveRequest[], void>({
      query: () => '/attendance/leave/mine',
      transformResponse: (r: ApiResponse<LeaveRequest[]>) => unwrap<LeaveRequest[]>('Failed to load your requests')(r) ?? [],
      providesTags: [LEAVE],
    }),
    cancelLeave: builder.mutation<LeaveRequest, number>({
      query: (id) => ({ url: `/attendance/leave/${id}/cancel`, method: 'PUT' }),
      transformResponse: unwrap<LeaveRequest>('Could not cancel the request'),
      // An approved leave that is taken back no longer covers its days.
      invalidatesTags: [LEAVE, ME, BOARD],
    }),
    getLeaveRequests: builder.query<LeaveRequest[], 'PENDING' | 'ALL'>({
      query: (status) => ({ url: '/attendance/leave', params: { status } }),
      transformResponse: (r: ApiResponse<LeaveRequest[]>) => unwrap<LeaveRequest[]>('Failed to load leave requests')(r) ?? [],
      providesTags: [LEAVE],
    }),
    decideLeave: builder.mutation<LeaveRequest, { id: number; approve: boolean; note?: string }>({
      query: ({ id, ...body }) => ({ url: `/attendance/leave/${id}/decide`, method: 'PUT', body }),
      transformResponse: unwrap<LeaveRequest>('Could not save the decision'),
      invalidatesTags: [LEAVE, ME, BOARD],
    }),
    /**
     * An approver records leave for someone else (approved at once, up to a year back): an absence
     * that should have been leave, or leave the person could not ask for themselves.
     */
    recordLeave: builder.mutation<LeaveRequest, AskLeaveBody>({
      query: (body) => ({ url: '/attendance/leave/record', method: 'POST', body }),
      transformResponse: unwrap<LeaveRequest>('Could not record the leave'),
      invalidatesTags: [LEAVE, ME, BOARD],
    }),
    /** An approver takes approved leave back, past or ahead: a recording or an approval that was a mistake. */
    revokeLeave: builder.mutation<LeaveRequest, { id: number; note?: string }>({
      query: ({ id, ...body }) => ({ url: `/attendance/leave/${id}/revoke`, method: 'PUT', body }),
      transformResponse: unwrap<LeaveRequest>('Could not revoke the leave'),
      invalidatesTags: [LEAVE, ME, BOARD],
    }),
    /** The active staff whose leave can be recorded. */
    getLeaveStaff: builder.query<StaffPick[], void>({
      query: () => '/attendance/leave/staff',
      transformResponse: (r: ApiResponse<StaffPick[]>) => unwrap<StaffPick[]>('Failed to load the staff list')(r) ?? [],
      providesTags: [STAFF],
    }),

    getAttendanceSettings: builder.query<AttendanceSettings, void>({
      query: () => '/attendance/settings',
      transformResponse: unwrap<AttendanceSettings>('Failed to load the office rules'),
      providesTags: [SETTINGS],
    }),
    saveAttendanceRules: builder.mutation<AttendanceSettings, AttendanceRules>({
      query: (body) => ({ url: '/attendance/settings', method: 'PUT', body }),
      transformResponse: unwrap<AttendanceSettings>('Could not save the office rules'),
      // Office hours, weekly offs and paid leave days change how every day reads, and how much of each
      // leave request is paid.
      invalidatesTags: [SETTINGS, ME, BOARD, LEAVE],
    }),
    saveOfficeLocation: builder.mutation<AttendanceSettings, OfficeLocationBody>({
      query: (body) => ({ url: '/attendance/settings/office-location', method: 'PUT', body }),
      transformResponse: unwrap<AttendanceSettings>('Could not save the office location'),
      // Every check-in is compared with it when shown, so the board and the register change too.
      invalidatesTags: [SETTINGS, ME, BOARD],
    }),
    getStaffHours: builder.query<StaffHours[], void>({
      query: () => '/attendance/staff-hours',
      transformResponse: (r: ApiResponse<StaffHours[]>) => unwrap<StaffHours[]>('Failed to load staff hours')(r) ?? [],
      providesTags: [STAFF_HOURS],
    }),
    saveStaffHours: builder.mutation<StaffHours[], StaffHoursBody>({
      query: (body) => ({ url: '/attendance/staff-hours', method: 'PUT', body }),
      transformResponse: (r: ApiResponse<StaffHours[]>) => unwrap<StaffHours[]>('Could not save the hours')(r) ?? [],
      // Someone's own rules change whether they are late, absent, off or on paid leave, everywhere,
      // and the paid and unpaid share of their leave requests.
      invalidatesTags: [STAFF_HOURS, ME, BOARD, LEAVE],
    }),
    // Both answer with the whole settings (rules, start date and the holiday list as it now stands).
    // A holiday inside a leave request changes its working days and its split, so the lists refresh too.
    addHoliday: builder.mutation<AttendanceSettings, { date: string; name: string }>({
      query: (body) => ({ url: '/attendance/holidays', method: 'POST', body }),
      transformResponse: unwrap<AttendanceSettings>('Could not add the holiday'),
      invalidatesTags: [SETTINGS, ME, BOARD, LEAVE],
    }),
    deleteHoliday: builder.mutation<AttendanceSettings, number>({
      query: (id) => ({ url: `/attendance/holidays/${id}`, method: 'DELETE' }),
      transformResponse: unwrap<AttendanceSettings>('Could not remove the holiday'),
      invalidatesTags: [SETTINGS, ME, BOARD, LEAVE],
    }),
  }),
  overrideExisting: false,
});

export const {
  useGetMyWorkSummaryQuery,
  useSaveMyWorkSummaryMutation,
  useSaveMyWorkSummaryVoiceMutation,
  useDeleteMyWorkSummaryVoiceMutation,
  useGetWorkSummaryVoiceQuery,
  useGetDailyWorkQuery,
  useGetMyTodayQuery,
  useCheckInMutation,
  useCheckOutMutation,
  useGetMyMonthQuery,
  useGetAttendancePhotoQuery,
  useGetTodayBoardQuery,
  useGetRegisterQuery,
  useDownloadRegisterMutation,
  useCorrectRecordMutation,
  useAskLeaveMutation,
  useGetMyLeaveQuery,
  useCancelLeaveMutation,
  useGetLeaveRequestsQuery,
  useDecideLeaveMutation,
  useRecordLeaveMutation,
  useRevokeLeaveMutation,
  useGetLeaveStaffQuery,
  useGetAttendanceSettingsQuery,
  useSaveAttendanceRulesMutation,
  useSaveOfficeLocationMutation,
  useAddHolidayMutation,
  useDeleteHolidayMutation,
  useGetStaffHoursQuery,
  useSaveStaffHoursMutation,
} = attendanceAPI;

/**
 * The server's today (yyyy-MM-dd), from the settings answer; undefined until it has come. The
 * screens go by it rather than the browser's calendar, which can be on another day (a wrong clock,
 * another timezone). Anyone who may open an attendance tab may read the settings.
 */
export const useServerToday = (): string | undefined => useGetAttendanceSettingsQuery().data?.today;

/** The server's message for a refused call (the envelope's message), else the fallback. */
export const errorText = (e: unknown, fallback: string): string => {
  const err = e as { data?: { message?: string }; message?: string } | undefined;
  return err?.data?.message || err?.message || fallback;
};
