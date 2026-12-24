/**
 * Screenshots and voice messages for tickets, made ready on the phone before they are sent:
 * pictures become JPEGs of at most 1600 px a side (a phone screenshot is 3–5 MB, this is a few
 * hundred KB), and voice is recorded in whatever the browser can (WebM/Opus on Android and
 * desktop, MP4/AAC on an iPhone). The server checks both again.
 */
import { useCallback, useEffect, useRef, useState } from 'react';
import { fitWithin } from '@/features/attendance/camera';
import { VOICE_MAX_SECONDS } from './ticketRules';

const SIDE = 1600;
const LIMIT = 1.9 * 1024 * 1024;

const loadImage = (file: Blob): Promise<HTMLImageElement> =>
  new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file);
    const img = new Image();
    img.onload = () => {
      URL.revokeObjectURL(url);
      resolve(img);
    };
    img.onerror = () => {
      URL.revokeObjectURL(url);
      reject(new Error('That file is not a picture'));
    };
    img.src = url;
  });

const toJpeg = (canvas: HTMLCanvasElement, quality: number): Promise<Blob | null> =>
  new Promise((resolve) => canvas.toBlob(resolve, 'image/jpeg', quality));

/** A picture as a JPEG small enough to send; rejects when the file is not a picture. */
export async function shrinkImage(file: Blob): Promise<Blob> {
  const img = await loadImage(file);
  const { width, height } = fitWithin(img.naturalWidth, img.naturalHeight, SIDE);
  const canvas = document.createElement('canvas');
  canvas.width = width;
  canvas.height = height;
  const ctx = canvas.getContext('2d');
  if (!ctx) {throw new Error('This browser cannot prepare pictures');}
  // Transparent screenshots (PNG) would turn black as JPEG: paint white underneath.
  ctx.fillStyle = '#ffffff';
  ctx.fillRect(0, 0, width, height);
  ctx.drawImage(img, 0, 0, width, height);
  for (const q of [0.85, 0.7, 0.55]) {
    const blob = await toJpeg(canvas, q);
    if (blob && blob.size <= LIMIT) {return blob;}
  }
  throw new Error('That picture is too large');
}

/** The first recording type this browser supports, or '' to let it choose. */
export const pickAudioType = (isSupported: (t: string) => boolean): string =>
  ['audio/webm;codecs=opus', 'audio/mp4', 'audio/ogg;codecs=opus', 'audio/webm'].find((t) => isSupported(t)) ?? '';

export const canRecord = (): boolean =>
  typeof window !== 'undefined' && typeof window.MediaRecorder !== 'undefined' && !!navigator.mediaDevices?.getUserMedia;

export interface Voice {
  blob: Blob;
  seconds: number;
  url: string;
}

/**
 * Record one voice message. start() asks for the microphone; stop() ends it and gives the
 * recording (it also stops by itself after five minutes). clear() throws it away.
 */
export function useVoiceRecorder() {
  const [recording, setRecording] = useState(false);
  const [seconds, setSeconds] = useState(0);
  const [voice, setVoice] = useState<Voice | null>(null);
  const [error, setError] = useState<string | null>(null);
  const recorder = useRef<MediaRecorder | null>(null);
  const stream = useRef<MediaStream | null>(null);
  const timer = useRef<number | null>(null);
  const startedAt = useRef(0);

  const release = useCallback(() => {
    if (timer.current !== null) {
      window.clearInterval(timer.current);
      timer.current = null;
    }
    stream.current?.getTracks().forEach((t) => t.stop());
    stream.current = null;
  }, []);

  const stop = useCallback(() => {
    if (recorder.current && recorder.current.state !== 'inactive') {
      recorder.current.stop();
    }
  }, []);

  const start = useCallback(async () => {
    setError(null);
    if (!canRecord()) {
      setError('This browser cannot record. Write the note instead.');
      return;
    }
    try {
      const s = await navigator.mediaDevices.getUserMedia({ audio: true });
      stream.current = s;
      const type = pickAudioType((t) => MediaRecorder.isTypeSupported(t));
      const r = type ? new MediaRecorder(s, { mimeType: type }) : new MediaRecorder(s);
      const chunks: Blob[] = [];
      r.ondataavailable = (e) => {
        if (e.data.size > 0) {chunks.push(e.data);}
      };
      r.onstop = () => {
        const took = (Date.now() - startedAt.current) / 1000;
        release();
        setRecording(false);
        const blob = new Blob(chunks, { type: r.mimeType || type || 'audio/webm' });
        if (blob.size > 0) {
          setVoice((old) => {
            if (old) {URL.revokeObjectURL(old.url);}
            return { blob, seconds: took, url: URL.createObjectURL(blob) };
          });
        }
      };
      recorder.current = r;
      startedAt.current = Date.now();
      setSeconds(0);
      r.start(1000);
      setRecording(true);
      timer.current = window.setInterval(() => {
        const s2 = (Date.now() - startedAt.current) / 1000;
        setSeconds(s2);
        if (s2 >= VOICE_MAX_SECONDS) {stop();}
      }, 250);
    } catch (e) {
      release();
      const name = (e as { name?: string })?.name;
      setError(
        name === 'NotAllowedError' || name === 'SecurityError'
          ? 'The microphone is blocked. Allow it for this site in the browser settings, then try again.'
          : 'The microphone could not be started.',
      );
    }
  }, [release, stop]);

  const clear = useCallback(() => {
    setVoice((old) => {
      if (old) {URL.revokeObjectURL(old.url);}
      return null;
    });
  }, []);

  // Leaving the page while recording: stop the microphone.
  useEffect(
    () => () => {
      if (recorder.current && recorder.current.state !== 'inactive') {
        recorder.current.onstop = null;
        recorder.current.stop();
      }
      release();
    },
    [release],
  );

  return { recording, seconds, voice, error, start, stop, clear };
}
