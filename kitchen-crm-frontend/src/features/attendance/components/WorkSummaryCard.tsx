/**
 * The staff member's own daily work summary on "My attendance": a few lines on what they did,
 * for today or (forgotten at night) yesterday. The server decides which days may still be
 * changed; older days are not offered here. An emptied note is removed.
 */
import { useEffect, useRef, useState } from 'react';
import toast from 'react-hot-toast';
import { Mic, NotebookPen, Square, Trash2 } from 'lucide-react';
import {
  errorText,
  useDeleteMyWorkSummaryVoiceMutation,
  useGetMyWorkSummaryQuery,
  useGetWorkSummaryVoiceQuery,
  useSaveMyWorkSummaryMutation,
  useSaveMyWorkSummaryVoiceMutation,
} from '../attendanceAPI';
import { useVoiceRecorder } from '@/features/tickets/media';
import { clock, VOICE_MAX_SECONDS } from '@/features/tickets/ticketRules';
import { addDays, cleanSummary, summaryDayLabel, summaryLength, summarySavedText } from '../attendanceRules';
import { Panel } from './MonthSwitcher';

const DEFAULT_MAX = 2000;

/**
 * A saved voice message, played from a blob address made from the fetched file (Safari on an
 * iPhone does not play long data: addresses reliably). Freed when it leaves the screen.
 */
export function SummaryVoicePlayer({ id, seconds }: { id: number; seconds?: number | null }) {
  const { data, isError } = useGetWorkSummaryVoiceQuery(id);
  const [url, setUrl] = useState<string | null>(null);
  useEffect(() => {
    if (!data) {return undefined;}
    let made: string | null = null;
    let alive = true;
    void fetch(data)
      .then((r) => r.blob())
      .then((b) => {
        if (!alive) {return;}
        made = URL.createObjectURL(b);
        setUrl(made);
      })
      .catch(() => {
        if (alive) {setUrl(data);}
      });
    return () => {
      alive = false;
      if (made) {URL.revokeObjectURL(made);}
    };
  }, [data]);
  return (
    <span className="inline-flex items-center gap-2 min-w-0 max-w-full">
      {url ? (
        <audio controls src={url} preload="metadata" className="h-[34px] min-w-0 w-[240px] max-w-full" />
      ) : (
        <span className="text-[12px] text-text-500">{isError ? 'Voice message not available' : 'Loading voice message…'}</span>
      )}
      {seconds !== null && seconds !== undefined && (
        <span className="text-[11.5px] text-text-500 tabular-nums shrink-0">{clock(seconds)}</span>
      )}
    </span>
  );
}

export function WorkSummaryCard({
  today,
  onBusyChange,
}: {
  today: string;
  /** Told when a voice message is being recorded or saved: a window holding the card stays open then. */
  onBusyChange?: (busy: boolean) => void;
}) {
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

  // The voice message: recorded here, saved as soon as the recording stops (for the day shown then).
  const voice = useVoiceRecorder();
  const [saveVoice, { isLoading: savingVoice }] = useSaveMyWorkSummaryVoiceMutation();
  const [deleteVoice, { isLoading: removingVoice }] = useDeleteMyWorkSummaryVoiceMutation();
  const recordedFor = useRef(day);
  const uploadVoice = async () => {
    const v = voice.voice;
    if (!v) {return;}
    try {
      await saveVoice({ date: recordedFor.current, audio: v.blob, seconds: v.seconds }).unwrap();
      voice.clear();
      toast.success('Voice message saved');
    } catch (e) {
      toast.error(errorText(e, 'Could not save the voice message'));
    }
  };
  const recorded = voice.voice;
  useEffect(() => {
    if (recorded) {void uploadVoice();}
    // Only when a new recording is ready.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [recorded]);
  const startVoice = () => {
    // A recording that could not be saved is replaced by the new one.
    voice.clear();
    recordedFor.current = day;
    void voice.start();
  };
  // Recording or saving: the day stays as it is, and a window holding the card does not close.
  const voiceBusy = voice.recording || voice.starting || savingVoice || !!recorded;
  useEffect(() => {
    onBusyChange?.(voiceBusy);
  }, [voiceBusy, onBusyChange]);
  const onRemoveVoice = async () => {
    try {
      await deleteVoice(day).unwrap();
      toast.success('Voice message removed');
    } catch (e) {
      toast.error(errorText(e, 'Could not remove the voice message'));
    }
  };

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
        disabled={voiceBusy && value !== day}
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
              loaded.voiceId ? 'Voice message only' : 'Not written yet'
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

        {/* Speak instead of (or as well as) typing: saved as soon as the recording stops. */}
        {(voice.recording || (loaded && (editable || loaded.voiceId))) && (
          <div className="pt-2.5 border-t border-background-600 space-y-2">
            <div className="flex flex-wrap items-center gap-2">
              {(editable || voice.recording) &&
                (voice.recording ? (
                  <button
                    type="button"
                    onClick={voice.stop}
                    className="inline-flex items-center gap-1.5 h-[34px] px-3 rounded-[10px] border text-[12.5px] font-medium"
                    style={{ borderColor: 'var(--color-error)', color: 'var(--color-error)' }}
                    aria-label="Stop recording and save"
                  >
                    <Square size={13} fill="currentColor" />
                    Stop and save {clock(voice.seconds)} / {clock(loaded?.maxVoiceSeconds ?? VOICE_MAX_SECONDS)}
                  </button>
                ) : (
                  <button
                    type="button"
                    onClick={startVoice}
                    disabled={voice.starting || savingVoice}
                    className="inline-flex items-center gap-1.5 h-[34px] px-3 rounded-[10px] border border-background-600 bg-background-800 text-[12.5px] font-medium text-text-700 hover:bg-background-700 disabled:opacity-50"
                  >
                    <Mic size={15} />
                    {savingVoice
                      ? 'Saving voice…'
                      : voice.starting
                        ? 'Starting…'
                        : loaded?.voiceId
                          ? 'Record again'
                          : 'Record a voice message'}
                  </button>
                ))}
              {recorded && !savingVoice && !voice.recording && (
                <button
                  type="button"
                  onClick={() => void uploadVoice()}
                  className="h-[34px] px-3 rounded-[10px] text-[12.5px] font-semibold text-primary-600 hover:bg-background-700"
                >
                  Save the recording again
                </button>
              )}
            </div>
            {voice.error && (
              <div className="text-[12px]" style={{ color: 'var(--color-error)' }}>
                {voice.error}
              </div>
            )}
            {loaded?.voiceId && !voice.recording && (
              <div className="flex flex-wrap items-center gap-2">
                <SummaryVoicePlayer id={loaded.voiceId} seconds={loaded.voiceSeconds} />
                {editable && (
                  <button
                    type="button"
                    onClick={() => void onRemoveVoice()}
                    disabled={removingVoice}
                    className="inline-flex items-center gap-1 h-[30px] px-2 rounded-[9px] text-[12px] text-text-500 hover:text-text-900 hover:bg-background-700 disabled:opacity-50"
                    aria-label="Remove the voice message"
                  >
                    <Trash2 size={13} /> Remove
                  </button>
                )}
              </div>
            )}
          </div>
        )}
      </div>
    </Panel>
  );
}
