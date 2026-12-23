/**
 * The staff member's own daily work summary on "My attendance": a few lines on what they did,
 * for today or (forgotten at night) yesterday. The server decides which days may still be
 * changed; older days are not offered here. An emptied note is removed.
 */
import { useEffect, useState } from 'react';
import toast from 'react-hot-toast';
import { NotebookPen } from 'lucide-react';
import { errorText, useGetMyWorkSummaryQuery, useSaveMyWorkSummaryMutation } from '../attendanceAPI';
import { addDays, cleanSummary, summaryDayLabel, summaryLength, summarySavedText } from '../attendanceRules';
import { Panel } from './MonthSwitcher';

const DEFAULT_MAX = 2000;

export function WorkSummaryCard({ today }: { today: string }) {
  const yesterday = addDays(today, -1);
  const [day, setDay] = useState(today);
  // Past midnight the server's today moves on: start again from the new today.
  useEffect(() => {
    setDay(today);
  }, [today]);

  const { data, isLoading, isError } = useGetMyWorkSummaryQuery(day);
  const [save, { isLoading: saving }] = useSaveMyWorkSummaryMutation();
  // What is being typed, per day, until it is saved: switching days keeps both drafts.
  const [drafts, setDrafts] = useState<Record<string, string>>({});

  const loaded = data && data.date === day ? data : undefined;
  const saved = loaded?.summary ?? '';
  const text = drafts[day] ?? saved;
  const max = loaded?.maxChars ?? DEFAULT_MAX;
  // Counted as the server counts it: without the spaces and line breaks at either end.
  const length = summaryLength(cleanSummary(text));
  const tooLong = length > max;
  const editable = loaded ? loaded.editable : false;
  const dirty = !!loaded && cleanSummary(text) !== saved;
  const savedAt = summarySavedText(day, loaded?.updatedAt);

  const onSave = async () => {
    if (!dirty || tooLong || saving) {return;}
    try {
      const result = await save({ date: day, summary: cleanSummary(text) }).unwrap();
      setDrafts((d) => {
        const next = { ...d };
        delete next[day];
        return next;
      });
      toast.success(result.summary ? 'Work summary saved' : 'Work summary removed');
    } catch (e) {
      toast.error(errorText(e, 'Could not save your work summary'));
    }
  };

  const dayButton = (value: string) => {
    const active = value === day;
    return (
      <button
        key={value}
        type="button"
        onClick={() => setDay(value)}
        aria-pressed={active}
        className="h-[30px] px-3 rounded-[9px] text-[12.5px] font-medium transition-colors border"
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
        {summaryDayLabel(value, today)}
        {drafts[value] !== undefined && value !== day ? ' •' : ''}
      </button>
    );
  };

  return (
    <Panel
      title={
        <span className="flex items-center gap-2">
          <NotebookPen size={15} className="text-text-500" />
          Work summary
        </span>
      }
      right={<div className="flex items-center gap-1.5">{[today, yesterday].map(dayButton)}</div>}
    >
      <div className="p-3 sm:p-4 space-y-2.5">
        <label htmlFor="work-summary-text" className="block text-[12.5px] text-text-700">
          What did you do {day === today ? 'today' : 'yesterday'}? Sites visited, customers met, designs, quotations or
          orders worked on.
        </label>
        {isError ? (
          <div className="text-[13px] text-text-700 py-4 text-center">Your summary could not be loaded.</div>
        ) : (
          <textarea
            id="work-summary-text"
            aria-describedby="work-summary-count"
            aria-invalid={tooLong || undefined}
            value={isLoading && !loaded ? '' : text}
            onChange={(e) => setDrafts((d) => ({ ...d, [day]: e.target.value }))}
            onKeyDown={(e) => {
              if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') {
                e.preventDefault();
                void onSave();
              }
            }}
            disabled={!loaded || !editable || saving}
            placeholder={loaded ? 'Write a few lines…' : 'Loading…'}
            rows={5}
            className="w-full min-h-[120px] px-3 py-2.5 rounded-[10px] border border-background-600 bg-background-900 text-text-900 text-[13.5px] leading-relaxed outline-none focus:border-primary-600 transition-colors resize-y disabled:opacity-60"
          />
        )}
        <div className="flex flex-wrap items-center gap-x-3 gap-y-2">
          <span className="text-[12px] text-text-500">
            {dirty ? (
              <span style={{ color: 'var(--st-nego-fg)' }}>Not saved yet</span>
            ) : savedAt ? (
              `Saved ${savedAt}`
            ) : loaded ? (
              'Not written yet'
            ) : (
              ''
            )}
          </span>
          <span className="flex-1" />
          <span
            id="work-summary-count"
            aria-live="polite"
            className="text-[11.5px] tabular-nums"
            style={{ color: tooLong ? 'var(--color-error)' : 'var(--color-text-500)' }}
          >
            {tooLong ? `Too long: remove ${length - max} · ` : ''}
            {length} / {max}
          </span>
          <button
            type="button"
            onClick={() => void onSave()}
            disabled={!dirty || tooLong || saving || !editable}
            className="btn-raised-accent inline-flex items-center h-[36px] px-4 rounded-[10px] text-[13px] font-semibold disabled:opacity-50"
          >
            {saving ? 'Saving…' : 'Save'}
          </button>
        </div>
      </div>
    </Panel>
  );
}
