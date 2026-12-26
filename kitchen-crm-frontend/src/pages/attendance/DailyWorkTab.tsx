/**
 * "Daily work": what each staff member did on a day, in their own words, with their check-in and
 * check-out beside it. Pick the day with the arrows or the date box; those who wrote a summary come
 * first. Today's page is re-read every two minutes so notes appear as staff save them.
 */
import { useEffect, useState } from 'react';
import { ChevronLeft, ChevronRight, Clock, Mic } from 'lucide-react';
import { clock } from '@/features/tickets/ticketRules';
import { useGetDailyWorkQuery, useServerToday } from '@/features/attendance/attendanceAPI';
import { addDays, fmtDate, fmtSpan, summaryDayLabel, summarySavedText } from '@/features/attendance/attendanceRules';
import type { DailyWorkRow } from '@/features/attendance/types';
import { FIELD, Panel } from '@/features/attendance/components/MonthSwitcher';
import { SummaryVoicePlayer } from '@/features/attendance/components/WorkSummaryCard';

type Show = 'all' | 'written' | 'missing';

/** The later of two yyyy-MM-dd days (either may be missing). */
const latest = (a?: string | null, b?: string | null) => (a && b ? (a > b ? a : b) : a || b || undefined);

const initialOf = (name?: string | null) => (name ?? '').trim().charAt(0).toUpperCase() || '?';

/** A voice message is fetched only when the admin taps Play: a day can hold many of them. */
function VoiceOnTap({ id, seconds }: { id: number; seconds?: number | null }) {
  const [open, setOpen] = useState(false);
  if (open) {
    return <SummaryVoicePlayer id={id} seconds={seconds} />;
  }
  return (
    <button
      type="button"
      onClick={() => setOpen(true)}
      className="inline-flex items-center gap-1.5 h-[32px] px-3 rounded-[10px] border border-background-600 bg-background-900 text-[12.5px] font-medium text-text-900 hover:bg-background-700"
    >
      <Mic size={14} />
      Play voice message{seconds !== null && seconds !== undefined ? ` · ${clock(seconds)}` : ''}
    </button>
  );
}

const navBtn =
  'w-[36px] h-[36px] rounded-[10px] border border-background-600 flex items-center justify-center text-text-700 hover:bg-background-700 transition-colors disabled:opacity-40 disabled:hover:bg-transparent';

export function DailyWorkTab() {
  const settingsToday = useServerToday();
  // The settings are read once; every answer here carries the server's today too, so a page left
  // open overnight moves on to the new day with its next two-minute re-read.
  const [seenToday, setSeenToday] = useState<string | undefined>(undefined);
  const today = latest(settingsToday, seenToday);
  const [picked, setPicked] = useState<string | null>(null);
  const [show, setShow] = useState<Show>('all');
  const day = picked && today && picked <= today ? picked : today;

  const { data, isLoading, isError } = useGetDailyWorkQuery(day ?? '', {
    skip: !day,
    pollingInterval: day && day === today ? 120000 : 0,
  });
  useEffect(() => {
    if (data?.today) {
      setSeenToday((t) => latest(t, data.today));
    }
  }, [data?.today]);

  if (!day || !today) {
    return (
      <Panel>
        <div className="py-10 text-center text-[13px] text-text-500">Loading…</div>
      </Panel>
    );
  }

  const rows = data && data.date === day ? data.rows : [];
  // Written = a note, a voice message, or both.
  const hasSummary = (r: DailyWorkRow) => !!r.summary || !!r.voiceId;
  const written = rows.filter(hasSummary).length;
  const missing = rows.length - written;
  const shown = rows.filter((r) => (show === 'written' ? hasSummary(r) : show === 'missing' ? !hasSummary(r) : true));

  const chip = (key: Show, label: string, count: number) => {
    const active = show === key;
    return (
      <button
        key={key}
        type="button"
        onClick={() => setShow(key)}
        aria-pressed={active}
        className="inline-flex items-center gap-1.5 h-[30px] px-3 rounded-[9px] border text-[12.5px] font-medium transition-colors"
        style={
          active
            ? {
                background: 'color-mix(in oklab, var(--color-primary-600) 16%, transparent)',
                borderColor: 'var(--color-primary-600)',
                color: 'var(--color-primary-600)',
              }
            : { borderColor: 'var(--color-background-600)', color: 'var(--color-text-700)' }
        }
      >
        {label}
        <span className="tabular-nums font-semibold">{count}</span>
      </button>
    );
  };

  return (
    <Panel
      title={
        <span>
          {summaryDayLabel(day, today)}
          {day === today || day === addDays(today, -1) ? (
            <span className="ml-1.5 text-[12px] font-normal text-text-500">{fmtDate(day)}</span>
          ) : null}
        </span>
      }
      right={
        <div className="flex items-center gap-1.5">
          <button type="button" className={navBtn} onClick={() => setPicked(addDays(day, -1))} aria-label="Previous day">
            <ChevronLeft size={16} />
          </button>
          <input
            type="date"
            value={day}
            max={today}
            onChange={(e) => setPicked(e.target.value || null)}
            className={`${FIELD} w-[150px]`}
            aria-label="Day"
          />
          <button
            type="button"
            className={navBtn}
            onClick={() => setPicked(addDays(day, 1))}
            disabled={day >= today}
            aria-label="Next day"
          >
            <ChevronRight size={16} />
          </button>
          {day !== today && (
            <button
              type="button"
              onClick={() => setPicked(null)}
              className="h-[36px] px-3 rounded-[10px] border border-background-600 text-[12.5px] font-medium text-text-700 hover:bg-background-700 transition-colors"
            >
              Today
            </button>
          )}
        </div>
      }
    >
      <div className="p-3 sm:p-4 space-y-3">
        {isError ? (
          <div className="text-[13px] text-text-700 py-8 text-center">The summaries could not be loaded.</div>
        ) : isLoading || !data || data.date !== day ? (
          <div className="text-[13px] text-text-500 py-8 text-center">Loading…</div>
        ) : rows.length === 0 ? (
          <div className="text-[13px] text-text-500 py-8 text-center">No staff on this day.</div>
        ) : (
          <>
            <div className="flex flex-wrap items-center gap-1.5">
              {chip('all', 'All', rows.length)}
              {chip('written', 'Written', written)}
              {chip('missing', 'Not written', missing)}
            </div>
            {shown.length === 0 ? (
              <div className="text-[13px] text-text-500 py-8 text-center">
                {show === 'written' ? 'Nobody has written a summary for this day yet.' : 'Everyone has written one.'}
              </div>
            ) : (
              <div className="grid gap-3 lg:grid-cols-2">
                {shown.map((r) => (
                  <SummaryCard key={r.userId} row={r} day={day} />
                ))}
              </div>
            )}
          </>
        )}
      </div>
    </Panel>
  );
}

function SummaryCard({ row, day }: { row: DailyWorkRow; day: string }) {
  const span = fmtSpan(row.checkInAt, row.checkOutAt);
  const savedAt = summarySavedText(day, row.updatedAt);
  return (
    <div className="rounded-[12px] border border-background-600 bg-background-700 px-3.5 py-3 min-w-0">
      <div className="flex items-start gap-2.5">
        <span className="w-8 h-8 rounded-full bg-background-800 border border-background-600 text-[12px] font-bold flex items-center justify-center shrink-0 text-text-800">
          {initialOf(row.name)}
        </span>
        <div className="flex-1 min-w-0">
          <div className="flex flex-wrap items-center gap-x-2 gap-y-0.5">
            <span className="text-[13.5px] font-semibold text-text-900 break-words">{row.name}</span>
            {!row.active && (
              <span className="px-1.5 py-[1px] rounded-full text-[10.5px] font-semibold bg-background-600 text-text-700">
                Inactive
              </span>
            )}
          </div>
          <div className="text-[11.5px] text-text-500 flex flex-wrap items-center gap-x-1.5">
            {row.staffTypeLabel && <span>{row.staffTypeLabel}</span>}
            {row.staffTypeLabel && <span aria-hidden>·</span>}
            <span className="inline-flex items-center gap-1">
              <Clock size={11} />
              {span || 'No check-in'}
            </span>
          </div>
        </div>
      </div>
      {row.summary || row.voiceId ? (
        <>
          {row.summary && (
            <p className="mt-2.5 mb-0 text-[13px] leading-relaxed text-text-800 whitespace-pre-wrap break-words">
              {row.summary}
            </p>
          )}
          {row.voiceId && (
            <div className="mt-2.5">
              <VoiceOnTap id={row.voiceId} seconds={row.voiceSeconds} />
            </div>
          )}
          {savedAt && <div className="mt-2 text-[11px] text-text-500">Saved {savedAt}</div>}
        </>
      ) : (
        <p className="mt-2.5 mb-0 text-[12.5px] italic text-text-500">No summary written.</p>
      )}
    </div>
  );
}
