import { describe, expect, it, vi } from 'vitest';
import {
  fixUnanswered,
  fmtDistance,
  getPhoneLocation,
  gpsHelp,
  hasPosition,
  issueFromError,
  issueText,
  mapsUrl,
  officeLocationProblem,
  parseLatLngPair,
  phoneKind,
  placeFlag,
  placeMeta,
  placeToast,
} from './location';

type Success = (p: GeolocationPosition) => void;
type Failure = (e: GeolocationPositionError) => void;

/** A fake geolocation that answers each call with the next scripted answer. */
const fakeGeo = (answers: ({ lat: number; lng: number; acc?: number } | { code: number } | 'never')[]) => {
  const calls: PositionOptions[] = [];
  const geo = {
    getCurrentPosition: (ok: Success, fail?: Failure | null, options?: PositionOptions) => {
      calls.push(options ?? {});
      const a = answers.shift();
      if (a === 'never' || a === undefined) {return;}
      if ('code' in a) {
        fail?.({ code: a.code, message: '' } as GeolocationPositionError);
      } else {
        ok({ coords: { latitude: a.lat, longitude: a.lng, accuracy: a.acc ?? 10 } } as GeolocationPosition);
      }
    },
  };
  return { geo, calls };
};

describe('asking the phone', () => {
  it('reads the error codes', () => {
    expect(issueFromError(1)).toBe('DENIED');
    expect(issueFromError(2)).toBe('UNAVAILABLE');
    expect(issueFromError(3)).toBe('TIMEOUT');
    expect(issueFromError(undefined)).toBe('UNAVAILABLE');
  });

  it('takes the GPS position when there is one', async () => {
    const { geo, calls } = fakeGeo([{ lat: 9.9312, lng: 76.2673, acc: 12 }]);
    await expect(getPhoneLocation(geo, true)).resolves.toEqual({ ok: true, latitude: 9.9312, longitude: 76.2673, accuracy: 12 });
    expect(calls).toHaveLength(1);
    expect(calls[0].enableHighAccuracy).toBe(true);
  });

  it('settles for the rougher position when the GPS has no fix', async () => {
    const { geo, calls } = fakeGeo([{ code: 2 }, { lat: 9.93, lng: 76.26, acc: 900 }]);
    await expect(getPhoneLocation(geo, true)).resolves.toMatchObject({ ok: true, accuracy: 900 });
    expect(calls[1].enableHighAccuracy).toBe(false);
  });

  it('reports the first problem when both tries fail', async () => {
    const { geo } = fakeGeo([{ code: 3 }, { code: 2 }]);
    await expect(getPhoneLocation(geo, true)).resolves.toEqual({ ok: false, issue: 'TIMEOUT' });
  });

  it('does not ask again after a refusal', async () => {
    const { geo, calls } = fakeGeo([{ code: 1 }, { lat: 1, lng: 1 }]);
    await expect(getPhoneLocation(geo, true)).resolves.toEqual({ ok: false, issue: 'DENIED' });
    expect(calls).toHaveLength(1);
  });

  it('has no location without geolocation or on a page that is not https', async () => {
    await expect(getPhoneLocation(undefined, true)).resolves.toEqual({ ok: false, issue: 'UNSUPPORTED' });
    const { geo, calls } = fakeGeo([{ lat: 1, lng: 1 }]);
    await expect(getPhoneLocation(geo, false)).resolves.toEqual({ ok: false, issue: 'UNSUPPORTED' });
    expect(calls).toHaveLength(0);
  });

  it('gives up on a question nobody answers after one wait, without a second try', async () => {
    vi.useFakeTimers();
    try {
      const { geo, calls } = fakeGeo(['never', 'never']);
      const result = getPhoneLocation(geo, true, 1000);
      await vi.advanceTimersByTimeAsync(1100);
      await expect(result).resolves.toEqual({ ok: false, issue: 'TIMEOUT', unanswered: true });
      expect(calls).toHaveLength(1);
    } finally {
      vi.useRealTimers();
    }
  });

  it('tells a phone that was too slow from a question nobody answered', async () => {
    const { geo } = fakeGeo([{ code: 3 }, { code: 3 }]);
    const fix = await getPhoneLocation(geo, true);
    expect(fixUnanswered(fix)).toBe(false);
    expect(fixUnanswered({ ok: false, issue: 'TIMEOUT', unanswered: true })).toBe(true);
    expect(fixUnanswered({ ok: true, latitude: 1, longitude: 1, accuracy: 5 })).toBe(false);
  });

  it('treats a position that is not a number as no fix', async () => {
    const { geo } = fakeGeo([{ lat: Number.NaN, lng: 76 }, { lat: Number.NaN, lng: 76 }]);
    await expect(getPhoneLocation(geo, true)).resolves.toEqual({ ok: false, issue: 'UNAVAILABLE' });
  });

  it('copes with a browser that throws', async () => {
    const geo = {
      getCurrentPosition: () => {
        throw new Error('blocked');
      },
    };
    await expect(getPhoneLocation(geo, true)).resolves.toEqual({ ok: false, issue: 'UNSUPPORTED' });
  });
});

describe('asking staff to turn GPS on', () => {
  const ANDROID = 'Mozilla/5.0 (Linux; Android 14; SM-A546E) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36';
  const IPHONE = 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 Version/18.1 Mobile Safari/604.1';
  const WINDOWS = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0 Safari/537.36';

  it('knows the phone', () => {
    expect(phoneKind(ANDROID)).toBe('android');
    expect(phoneKind(IPHONE)).toBe('ios');
    expect(phoneKind(WINDOWS)).toBe('other');
  });

  it('asks to turn GPS on when there was no fix, with the phone\'s own steps', () => {
    const android = gpsHelp('UNAVAILABLE', 'android');
    expect(android.title).toBe('Please turn on GPS (Location)');
    expect(android.steps[0]).toMatch(/Swipe down from the top/);
    const ios = gpsHelp('UNAVAILABLE', 'ios');
    expect(ios.steps[0]).toMatch(/Location Services/);
  });

  it('says to stand near a window when the phone was too slow', () => {
    expect(gpsHelp('TIMEOUT', 'android').intro).toMatch(/window/);
  });

  it('asks to allow location for the site when it was refused', () => {
    const h = gpsHelp('DENIED', 'android');
    expect(h.title).toBe('Please allow location for this site');
    expect(h.steps.join(' ')).toMatch(/Permissions → Location → Allow/);
    expect(gpsHelp('DENIED', 'ios').steps.join(' ')).toMatch(/While Using the App/);
  });

  it('asks to answer the browser\'s question when it was never answered', () => {
    const h = gpsHelp('TIMEOUT', 'android', true);
    expect(h.title).toBe('Please allow your location');
    expect(h.intro).toMatch(/tap Allow/);
  });

  it('after a reload on an iPhone, says to tap Check in again (the prompt is gone)', () => {
    expect(gpsHelp('DENIED', 'ios').steps.at(-1)).toMatch(/tap Check in \(or Check out\) again/);
  });

  it('sends a browser without location to Chrome or Safari, with no steps', () => {
    const h = gpsHelp('UNSUPPORTED', 'other');
    expect(h.intro).toMatch(/Chrome/);
    expect(h.steps).toEqual([]);
  });
});

describe('how a location reads', () => {
  it('writes distances', () => {
    expect(fmtDistance(0)).toBe('0 m');
    expect(fmtDistance(349.6)).toBe('350 m');
    expect(fmtDistance(999)).toBe('999 m');
    expect(fmtDistance(2400)).toBe('2.4 km');
    expect(fmtDistance(null)).toBe('');
    expect(fmtDistance(Number.NaN)).toBe('');
  });

  it('links a pin on Google Maps', () => {
    expect(mapsUrl(9.9312, 76.2673)).toBe('https://www.google.com/maps?q=9.931200,76.267300');
  });

  it('only has a position with both numbers', () => {
    expect(hasPosition({ place: 'OFFICE', latitude: 9.9, longitude: 76.2 })).toBe(true);
    expect(hasPosition({ place: 'NONE' })).toBe(false);
    expect(hasPosition({ place: 'OFFICE', latitude: 9.9, longitude: null })).toBe(false);
    expect(hasPosition(null)).toBe(false);
  });

  it('labels each place', () => {
    expect(placeMeta({ place: 'OFFICE', accuracyMeters: 12 })).toMatchObject({ label: 'Office', st: 'confirmed', title: 'At the office (±12 m)' });
    expect(placeMeta({ place: 'OUTSIDE', distanceMeters: 2400 })).toMatchObject({ label: 'Outside · 2.4 km', st: 'potential' });
    expect(placeMeta({ place: 'OUTSIDE' })?.label).toBe('Outside office');
    expect(placeMeta({ place: 'NO_OFFICE' })?.label).toBe('Location');
    expect(placeMeta({ place: 'NONE', issue: 'DENIED' })).toMatchObject({
      label: 'No location',
      st: 'lost',
      title: 'Without a location: location was blocked on the phone',
    });
    expect(placeMeta({ place: 'REMOTE' })).toMatchObject({ label: 'Remote', title: 'Works remotely' });
    expect(placeMeta({ place: 'REMOTE', latitude: 24.45, longitude: 54.38, accuracyMeters: 20 })?.title).toMatch(/map/);
    expect(placeMeta(null)).toBeNull();
    expect(placeMeta({ place: 'SOMETHING_NEW' })).toBeNull();
  });

  it('explains every reason, and an unknown one', () => {
    for (const i of ['DENIED', 'UNAVAILABLE', 'TIMEOUT', 'UNSUPPORTED', 'NOT_SENT', 'INVALID']) {
      expect(issueText(i)).not.toBe('no reason given');
    }
    expect(issueText('X')).toBe('no reason given');
    expect(issueText(null)).toBe('no reason given');
  });

  it('marks register days outside or without a location', () => {
    expect(placeFlag({ place: 'OUTSIDE' })).toBe('outside');
    expect(placeFlag({ place: 'NONE' })).toBe('none');
    expect(placeFlag({ place: 'OFFICE' })).toBeNull();
    expect(placeFlag({ place: 'NO_OFFICE' })).toBeNull();
    expect(placeFlag({ place: 'REMOTE' })).toBeNull();
    expect(placeFlag(undefined)).toBeNull();
  });

  it('adds the place to the check-in message', () => {
    expect(placeToast({ place: 'OFFICE' })).toBe(' · at the office');
    expect(placeToast({ place: 'OUTSIDE', distanceMeters: 1500 })).toBe(' · outside the office (1.5 km away)');
    expect(placeToast({ place: 'NONE' })).toBe(' · without location');
    expect(placeToast({ place: 'REMOTE' })).toBe(' · remote');
    expect(placeToast({ place: 'NO_OFFICE' })).toBe('');
    expect(placeToast(null)).toBe('');
  });
});

describe('the office location form', () => {
  it('reads a pair pasted from Google Maps', () => {
    expect(parseLatLngPair('9.931200, 76.267300')).toEqual({ latitude: 9.9312, longitude: 76.2673 });
    expect(parseLatLngPair(' 9.9312 76.2673 ')).toEqual({ latitude: 9.9312, longitude: 76.2673 });
    expect(parseLatLngPair('-33.8688,151.2093')).toEqual({ latitude: -33.8688, longitude: 151.2093 });
    expect(parseLatLngPair('9.9312')).toBeNull();
    expect(parseLatLngPair('95, 76')).toBeNull();
    expect(parseLatLngPair('Kochi')).toBeNull();
  });

  it('checks the form', () => {
    expect(officeLocationProblem('9.9312', '76.2673', '200')).toBeNull();
    expect(officeLocationProblem('', '76.2673', '200')).toMatch(/both/);
    expect(officeLocationProblem('91', '76.2673', '200')).toMatch(/between -90 and 90/);
    expect(officeLocationProblem('abc', '76', '200')).toMatch(/between -90 and 90/);
    expect(officeLocationProblem('9.93', '76.26', '20')).toMatch(/50 to 5000/);
    expect(officeLocationProblem('9.93', '76.26', '5001')).toMatch(/50 to 5000/);
    expect(officeLocationProblem('9.93', '76.26', '150.5')).toMatch(/whole number/);
    expect(officeLocationProblem('9.93', '76.26', '')).toMatch(/whole number/);
  });
});
