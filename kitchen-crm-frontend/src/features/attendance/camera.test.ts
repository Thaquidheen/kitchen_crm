import { describe, expect, it } from 'vitest';
import { cameraHelp, fitWithin, issueFromCameraError, photoIssueText, takePicture, withoutPhoto } from './camera';
import { dayMatches, REGISTER_FILTERS, statusChips, TODAY_FILTERS } from './attendanceRules';

describe('the check-in photo', () => {
  it('reads what went wrong from the browser', () => {
    expect(issueFromCameraError('NotAllowedError')).toBe('DENIED');
    expect(issueFromCameraError('NotFoundError')).toBe('UNAVAILABLE');
    expect(issueFromCameraError('NotReadableError')).toBe('UNAVAILABLE');
    expect(issueFromCameraError('SecurityError')).toBe('UNSUPPORTED');
    expect(issueFromCameraError(undefined)).toBe('UNAVAILABLE');
  });

  it('shrinks to the long side and never enlarges', () => {
    expect(fitWithin(1280, 720, 640)).toEqual({ width: 640, height: 360 });
    expect(fitWithin(720, 1280, 640)).toEqual({ width: 360, height: 640 });
    expect(fitWithin(320, 240, 640)).toEqual({ width: 320, height: 240 });
  });

  it('takes nothing while the camera has no picture yet', () => {
    expect(takePicture({ videoWidth: 0, videoHeight: 0 } as HTMLVideoElement)).toBeNull();
  });

  it('says how to allow the camera on each phone', () => {
    expect(cameraHelp('DENIED', 'android').steps.join(' ')).toMatch(/Permissions → Camera/);
    expect(cameraHelp('DENIED', 'ios').steps.join(' ')).toMatch(/Safari/);
    expect(cameraHelp('UNAVAILABLE', 'android').intro).toMatch(/another app/);
    expect(cameraHelp('TIMEOUT', 'ios').intro).toMatch(/tap Allow/);
  });

  it('tells a missing photo from a day before photos', () => {
    expect(withoutPhoto(undefined)).toBe(false);
    expect(withoutPhoto(null)).toBe(false);
    expect(withoutPhoto({ id: 4 })).toBe(false);
    expect(withoutPhoto({ id: null, issue: 'DENIED' })).toBe(true);
    expect(photoIssueText('DENIED')).toMatch(/blocked/);
    expect(photoIssueText('SOMETHING_NEW')).toBe('no reason given');
  });

  it('finds the days without a photo, in or out', () => {
    const days = [
      { status: 'PRESENT', checkInPhoto: { id: 1 }, checkOutPhoto: { id: 2 } },
      { status: 'PRESENT', checkInPhoto: { id: 3 }, checkOutPhoto: { issue: 'DENIED' } },
      { status: 'IN', checkInPhoto: { issue: 'NOT_SENT' } },
      { status: 'PRESENT' },
    ];
    expect(days.map((d) => dayMatches('NO_PHOTO', d))).toEqual([false, true, true, false]);
    for (const filters of [TODAY_FILTERS, REGISTER_FILTERS]) {
      expect(statusChips(days, filters).find((c) => c.key === 'NO_PHOTO')).toMatchObject({ label: 'No photo', count: 2 });
    }
  });
});
