/**
 * Check-in photos: opening the phone's front camera, making the small picture that is sent, and
 * telling staff how to allow the camera when it will not open.
 *
 * Like the location, a photo never stops a check-in: when the camera cannot be used the person may
 * go on without one, and the check-in is marked "no photo". The picture only ever comes from the
 * live camera; there is no choosing a file, so an old picture cannot be sent from the screen.
 */
import { phoneKind, type PhoneKind } from './location';
import type { CheckPhoto, PhotoIssue } from './types';

/** What the phone can say went wrong (the server adds NOT_SENT and INVALID itself). */
export type CameraIssue = Extract<PhotoIssue, 'DENIED' | 'UNAVAILABLE' | 'TIMEOUT' | 'UNSUPPORTED'>;

/** A check-in's photo: the picture (a data URL), or why there is none. */
export type Shot = { photo: string } | { photoIssue: CameraIssue };

/** How long the browser's "allow camera?" question may stay unanswered before help is shown. */
export const CAMERA_WAIT_MS = 20000;

/** How long an opened camera may go without giving a picture (another app holds it, its cover is shut). */
export const PICTURE_WAIT_MS = 8000;

/** The long side of the picture sent, pixels: enough to recognise a face, about 50 KB. */
export const PHOTO_SIDE = 640;
const PHOTO_QUALITY = 0.75;

/** getUserMedia's error, by its name. */
export const issueFromCameraError = (name: string | undefined): CameraIssue => {
  switch (name) {
    case 'NotAllowedError':
    case 'PermissionDeniedError':
      return 'DENIED';
    // The page may not use a camera at all.
    case 'SecurityError':
    case 'TypeError':
      return 'UNSUPPORTED';
    default:
      // NotFoundError (no camera), NotReadableError (another app has it), and the rest.
      return 'UNAVAILABLE';
  }
};

/** True when the browser can give a camera at all (https, and not a very old browser). */
export const cameraSupported = (): boolean =>
  typeof navigator !== 'undefined' && typeof navigator.mediaDevices?.getUserMedia === 'function';

/** The size that fits a side limit, keeping the shape; never enlarged. */
export const fitWithin = (width: number, height: number, side: number): { width: number; height: number } => {
  const scale = Math.min(1, side / Math.max(width, height));
  return { width: Math.max(1, Math.round(width * scale)), height: Math.max(1, Math.round(height * scale)) };
};

/** The camera's picture right now as a small JPEG data URL; null when it has none to give. */
export const takePicture = (video: HTMLVideoElement): string | null => {
  if (!video.videoWidth || !video.videoHeight) {return null;}
  const { width, height } = fitWithin(video.videoWidth, video.videoHeight, PHOTO_SIDE);
  const canvas = document.createElement('canvas');
  canvas.width = width;
  canvas.height = height;
  const ctx = canvas.getContext('2d');
  if (!ctx) {return null;}
  ctx.drawImage(video, 0, 0, width, height);
  const url = canvas.toDataURL('image/jpeg', PHOTO_QUALITY);
  return url.startsWith('data:image/jpeg') ? url : null;
};

/* ---------- Asking staff to allow the camera ---------- */

export interface CameraHelp {
  title: string;
  intro: string;
  steps: string[];
}

/** What to tell the person, for what went wrong on their kind of phone. */
export const cameraHelp = (issue: CameraIssue, kind: PhoneKind): CameraHelp => {
  if (issue === 'TIMEOUT') {
    return {
      title: 'Please allow the camera',
      intro:
        'Your browser is asking whether the CRM may use your camera (a box on the screen, or an icon in the address bar). Please tap Allow, then Try again.',
      steps: [],
    };
  }
  if (issue === 'UNSUPPORTED') {
    return {
      title: 'This browser cannot use the camera',
      intro: 'Please open the CRM in Chrome (Android) or Safari (iPhone) on your phone to take the photo.',
      steps: [],
    };
  }
  if (issue === 'UNAVAILABLE') {
    return {
      title: 'The camera did not open',
      intro:
        'No camera was found, or another app is using it. Close other apps that use the camera (a video call, for example), then Try again.',
      steps: [],
    };
  }
  const steps: Record<PhoneKind, string[]> = {
    android: [
      'Tap the icon at the left of the address bar (the lock or ⓘ), then Permissions → Camera → Allow.',
      'If it is still blocked, open the phone Settings → Apps → Chrome → Permissions → Camera → Allow.',
      'Come back here and tap Try again.',
    ],
    ios: [
      'In Safari, tap the icon at the left of the address bar, then Website Settings → Camera → Allow.',
      'In another browser, open the phone Settings, find that browser and turn Camera on.',
      'Come back, reload this page and tap Check in (or Check out) again.',
    ],
    other: [
      'Click the icon at the left of the address bar, then Site settings → Camera → Allow.',
      'Tap Try again.',
    ],
  };
  return {
    title: 'Please allow the camera for this site',
    intro: 'The camera is blocked for the CRM, so a photo cannot be taken.',
    steps: steps[kind],
  };
};

export const myPhoneKind = (): PhoneKind => phoneKind(typeof navigator === 'undefined' ? '' : navigator.userAgent);

/* ---------- How a stored photo reads ---------- */

const ISSUE_TEXT: Record<string, string> = {
  DENIED: 'the camera was blocked on the phone',
  UNAVAILABLE: 'no camera was found, or another app was using it',
  TIMEOUT: 'the camera question was not answered',
  UNSUPPORTED: 'the browser cannot use the camera',
  NOT_SENT: 'done from an older screen',
  INVALID: 'the phone sent a picture that cannot be read',
};

export const photoIssueText = (issue: string | null | undefined): string =>
  (issue && ISSUE_TEXT[issue]) || 'no reason given';

/** Done without a photo since photos are asked for (a day from before then says nothing, and is not one). */
export const withoutPhoto = (p: CheckPhoto | null | undefined): boolean => !!p && !p.id;
