/** The screenshots and voice message being prepared for a ticket or a step (see TicketFilesInput). */
import { useCallback, useEffect, useRef, useState } from 'react';
import type React from 'react';
import toast from 'react-hot-toast';
import { shrinkImage, useVoiceRecorder } from '../media';
import { IMAGES_MAX } from '../ticketRules';
import type { TicketFiles } from '../types';

export interface PickedImage {
  blob: Blob;
  url: string;
}

/** The files being prepared, with what the form needs to send and to clear them. */
/** {@code noun}: what a picture is called in the messages (a screenshot on Tickets, a photo on Service). */
export function useTicketFiles(noun = 'screenshot') {
  const [images, setImages] = useState<PickedImage[]>([]);
  const [busy, setBusy] = useState(false);
  const voice = useVoiceRecorder();
  const imagesRef = useRef(images);
  imagesRef.current = images;

  const addFiles = useCallback(async (files: Iterable<Blob>) => {
    const list = Array.from(files).filter((f) => f.type.startsWith('image/'));
    if (list.length === 0) {return;}
    const room = IMAGES_MAX - imagesRef.current.length;
    if (room <= 0) {
      toast.error(`At most ${IMAGES_MAX} ${noun}s at a time`);
      return;
    }
    if (list.length > room) {toast.error(`Only ${room} more ${noun}${room === 1 ? '' : 's'} fit`);}
    setBusy(true);
    try {
      const added: PickedImage[] = [];
      for (const f of list.slice(0, room)) {
        try {
          const blob = await shrinkImage(f);
          added.push({ blob, url: URL.createObjectURL(blob) });
        } catch (e) {
          toast.error((e as Error).message || 'That picture could not be added');
        }
      }
      // Two adds at once (a paste while pictures are still being prepared) can overshoot: what
      // does not fit is let go, its preview freed.
      setImages((old) => {
        const all = [...old, ...added];
        all.slice(IMAGES_MAX).forEach((p) => URL.revokeObjectURL(p.url));
        return all.slice(0, IMAGES_MAX);
      });
    } finally {
      setBusy(false);
    }
  }, [noun]);

  const remove = useCallback((i: number) => {
    setImages((old) => {
      const gone = old[i];
      if (gone) {URL.revokeObjectURL(gone.url);}
      return old.filter((_, j) => j !== i);
    });
  }, []);

  const reset = useCallback(() => {
    setImages((old) => {
      old.forEach((p) => URL.revokeObjectURL(p.url));
      return [];
    });
    voice.clear();
  }, [voice]);

  // Free the previews when the form goes away.
  useEffect(() => () => imagesRef.current.forEach((p) => URL.revokeObjectURL(p.url)), []);

  /** A pasted screenshot (Ctrl+V) goes in with the others. */
  const onPaste = useCallback(
    (e: React.ClipboardEvent) => {
      const files = Array.from(e.clipboardData?.files ?? []).filter((f) => f.type.startsWith('image/'));
      if (files.length > 0) {
        e.preventDefault();
        void addFiles(files);
      }
    },
    [addFiles],
  );

  const payload = (): TicketFiles => ({
    images: images.map((p) => p.blob),
    audio: voice.voice?.blob ?? null,
    audioSeconds: voice.voice ? voice.voice.seconds : null,
  });

  const hasAny = images.length > 0 || !!voice.voice;

  return { images, busy, voice, addFiles, remove, reset, onPaste, payload, hasAny };
}

export type TicketFilesState = ReturnType<typeof useTicketFiles>;
