/**
 * Screenshots and one voice message to send with a ticket or a step: pick pictures (or take one
 * with the phone's camera), paste a screenshot (Ctrl+V on a computer), and record a voice message.
 * Pictures are made small on the phone first.
 */
import { useRef } from 'react';
import { ImagePlus, Mic, Square, Trash2, X } from 'lucide-react';
import { clock, IMAGES_MAX, VOICE_MAX_SECONDS } from '../ticketRules';
import type { TicketFilesState } from './useTicketFiles';

const smallBtn =
  'inline-flex items-center gap-1.5 h-[34px] px-3 rounded-[10px] border border-background-600 bg-background-800 text-[12.5px] font-medium text-text-700 hover:bg-background-700 transition-colors disabled:opacity-50';

export function TicketFilesInput({
  files,
  disabled,
  noun = 'screenshot',
}: {
  files: TicketFilesState;
  disabled?: boolean;
  /** What a picture is called on this screen: a screenshot (Tickets) or a photo (Service). */
  noun?: string;
}) {
  const Noun = noun.charAt(0).toUpperCase() + noun.slice(1);
  const input = useRef<HTMLInputElement>(null);
  const { images, busy, voice } = files;
  return (
    <div className="space-y-2.5">
      <div className="flex flex-wrap items-center gap-2">
        <button
          type="button"
          className={smallBtn}
          onClick={() => input.current?.click()}
          disabled={disabled || busy || images.length >= IMAGES_MAX}
        >
          <ImagePlus size={15} />
          {busy ? 'Adding…' : `Add ${noun}`}
        </button>
        <input
          ref={input}
          type="file"
          accept="image/*"
          multiple
          hidden
          onChange={(e) => {
            const list = e.target.files ? Array.from(e.target.files) : [];
            e.target.value = '';
            void files.addFiles(list);
          }}
        />
        {voice.recording ? (
          <button
            type="button"
            className={smallBtn}
            onClick={voice.stop}
            style={{ borderColor: 'var(--color-error)', color: 'var(--color-error)' }}
            aria-label="Stop recording"
          >
            <Square size={13} fill="currentColor" />
            Stop {clock(voice.seconds)} / {clock(VOICE_MAX_SECONDS)}
          </button>
        ) : (
          <button
            type="button"
            className={smallBtn}
            onClick={() => void voice.start()}
            disabled={disabled || voice.starting}
            aria-label={voice.voice ? 'Record the voice message again' : 'Record a voice message'}
          >
            <Mic size={15} />
            {voice.starting ? 'Starting…' : voice.voice ? 'Record again' : 'Voice message'}
          </button>
        )}
        <span className="text-[11.5px] text-text-500 hidden sm:inline">You can also paste a {noun} (Ctrl+V).</span>
      </div>
      {voice.error && <div className="text-[12px]" style={{ color: 'var(--color-error)' }}>{voice.error}</div>}

      {images.length > 0 && (
        <div className="flex flex-wrap gap-2">
          {images.map((p, i) => (
            <div key={p.url} className="relative w-[84px] h-[84px] rounded-[10px] overflow-hidden border border-background-600 bg-background-900">
              <img src={p.url} alt={`${Noun} ${i + 1}`} className="w-full h-full object-cover" />
              <button
                type="button"
                onClick={() => files.remove(i)}
                disabled={disabled}
                aria-label={`Remove ${noun} ${i + 1}`}
                className="absolute top-1 right-1 w-[22px] h-[22px] rounded-full flex items-center justify-center"
                style={{ background: 'rgba(0,0,0,0.6)', color: '#fff' }}
              >
                <X size={13} />
              </button>
            </div>
          ))}
        </div>
      )}

      {voice.voice && !voice.recording && (
        <div className="flex items-center gap-2 max-w-full">
          <audio controls src={voice.voice.url} className="h-[36px] min-w-0 flex-1 max-w-[320px]" />
          <span className="text-[11.5px] text-text-500 tabular-nums shrink-0">{clock(voice.voice.seconds)}</span>
          <button
            type="button"
            onClick={voice.clear}
            disabled={disabled}
            className="w-[32px] h-[32px] rounded-[9px] border border-background-600 flex items-center justify-center text-text-500 hover:text-text-900 shrink-0"
            aria-label="Remove the voice message"
          >
            <Trash2 size={14} />
          </button>
        </div>
      )}
    </div>
  );
}
