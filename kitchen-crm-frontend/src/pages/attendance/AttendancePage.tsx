/**
 * AttendancePage
 * Staff check in and out (the button is in the top bar), see their own month and ask for leave;
 * the administrator — and staff allowed to — see who is in today, the monthly register for
 * salary, and answer leave requests. Office rules and holidays are the administrator's.
 *
 * Every tab is shown only to who may open it; the server checks every call again. All times and
 * statuses come from the server clock, worked out when they are read.
 */
import type { ReactNode } from 'react';
import { useSearchParams } from 'react-router-dom';
import { CalendarDays, ClipboardList, NotebookPen, Settings2, Sun, Table2 } from 'lucide-react';
import { useIsSuperAdmin } from '@/features/auth/useIsSuperAdmin';
import { usePermissions } from '@/features/permissions/usePermissions';
import { NoAccess } from '@/features/permissions/NoAccess';
import { useGetLeaveRequestsQuery } from '@/features/attendance/attendanceAPI';
import {
  allowedAttendanceTabs,
  pickAttendanceTab,
  type AttendanceTab,
} from '@/features/attendance/attendanceRules';
import { MyAttendanceTab } from './MyAttendanceTab';
import { TodayTab } from './TodayTab';
import { DailyWorkTab } from './DailyWorkTab';
import { RegisterTab } from './RegisterTab';
import { LeaveRequestsTab } from './LeaveRequestsTab';
import { AttendanceSettingsTab } from './AttendanceSettingsTab';

const SUBTITLE: Record<AttendanceTab, string> = {
  mine: 'Your days this month and your leave. Check in and out with the button at the top.',
  today: 'Who is in today, who is late and who is away. Times are the office clock.',
  work: 'What each staff member did on a day, in their own words. Staff write it on My attendance.',
  register: 'Every staff member, every day of the month — export it for salary.',
  leave: 'Leave asked for by staff. Waiting requests come first.',
  settings:
    'When attendance started (days before it are not counted), office hours, when someone counts as late, the weekly off and the holidays.',
};

export function AttendancePage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const isSuperAdmin = useIsSuperAdmin();
  const { can, ready } = usePermissions();

  const allowedTabs = ready
    ? allowedAttendanceTabs({
        isSuperAdmin,
        mark: can('attendance.mark'),
        leave: can('attendance.leave'),
        register: can('attendance.register'),
        approveLeave: can('attendance.approve_leave'),
      })
    : [];
  const tab = pickAttendanceTab(searchParams.get('tab'), allowedTabs);
  const setTab = (t: AttendanceTab) => setSearchParams(t === allowedTabs[0] ? {} : { tab: t }, { replace: true });

  // How many requests wait, for the tab's badge.
  const canDecide = allowedTabs.includes('leave');
  const { data: pending = [] } = useGetLeaveRequestsQuery('PENDING', { skip: !canDecide, pollingInterval: 120000 });

  if (!tab) {
    // Blank, not a refusal, while the answers are still loading.
    return ready ? <NoAccess what="attendance" /> : null;
  }

  const tabs: { key: AttendanceTab; label: string; icon: ReactNode; count?: number }[] = [
    { key: 'mine', label: 'My attendance', icon: <CalendarDays size={14} /> },
    { key: 'today', label: 'Today', icon: <Sun size={14} /> },
    { key: 'work', label: 'Daily work', icon: <NotebookPen size={14} /> },
    { key: 'register', label: 'Register', icon: <Table2 size={14} /> },
    { key: 'leave', label: 'Leave requests', icon: <ClipboardList size={14} />, count: pending.length },
    { key: 'settings', label: 'Settings', icon: <Settings2 size={14} /> },
  ];

  return (
    <div className="w-full">
      <div className="mb-[18px]">
        <h1 className="m-0 text-[22px] font-[650] tracking-[-0.01em] text-text-900">Attendance</h1>
        <p className="mt-[5px] mb-0 text-[13px] text-text-700">{SUBTITLE[tab]}</p>
      </div>

      {allowedTabs.length > 1 && (
        <div className="flex gap-2 flex-wrap mb-4">
          {tabs
            .filter((t) => allowedTabs.includes(t.key))
            .map((t) => {
              const active = tab === t.key;
              return (
                <button
                  key={t.key}
                  onClick={() => setTab(t.key)}
                  className="flex items-center gap-2 px-[13px] py-2 rounded-[11px] border transition-colors"
                  style={
                    active
                      ? {
                          borderColor: 'var(--color-primary-600)',
                          background: 'color-mix(in oklab, var(--color-primary-600) 16%, transparent)',
                        }
                      : { borderColor: 'var(--color-background-600)', background: 'var(--color-background-800)' }
                  }
                >
                  <span className={active ? 'text-primary-600' : 'text-text-500'}>{t.icon}</span>
                  <span
                    className={`text-[12.5px] whitespace-nowrap ${
                      active ? 'font-semibold text-text-900' : 'font-medium text-text-700'
                    }`}
                  >
                    {t.label}
                  </span>
                  {!!t.count && (
                    <span className="min-w-[18px] h-[18px] px-1 rounded-full bg-primary-600 text-background-900 text-[10.5px] font-bold flex items-center justify-center tabular-nums">
                      {t.count}
                    </span>
                  )}
                </button>
              );
            })}
        </div>
      )}

      {tab === 'mine' ? (
        <MyAttendanceTab canMark={can('attendance.mark')} canLeave={can('attendance.leave')} />
      ) : tab === 'today' ? (
        <TodayTab />
      ) : tab === 'work' ? (
        <DailyWorkTab />
      ) : tab === 'register' ? (
        <RegisterTab canCorrect={can('attendance.correct')} />
      ) : tab === 'leave' ? (
        <LeaveRequestsTab />
      ) : (
        <AttendanceSettingsTab />
      )}
    </div>
  );
}

export default AttendancePage;
