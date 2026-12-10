/**
 * Check-in locations: asking the phone where it is, telling staff how to turn GPS on when it will
 * not say, and how a stored location reads on the screens.
 *
 * A location is never required. When the phone gives none, the screen asks the person to turn on
 * GPS (Location) and allow it for the site, with Try again; only then may they go on without one,
 * and that check-in is marked "no location". Whether a place was the office is the server's call
 * (it compares with the office location set on the Settings tab), not the browser's.
 */
import type { CheckLocation, LocationIssue } from './types';

/* ---------- Asking the phone ---------- */

/** What the phone can say went wrong (the server adds NOT_SENT and INVALID itself). */
export type PhoneIssue = Extract<LocationIssue, 'DENIED' | 'UNAVAILABLE' | 'TIMEOUT' | 'UNSUPPORTED'>;

export type PhoneFix =
  | { ok: true; latitude: number; longitude: number; accuracy: number | undefined }
  | {
      ok: false;
      issue: PhoneIssue;
      /** The browser's "allow location?" question was left unanswered until the hard limit. */
      unanswered?: boolean;
    };

/** True when the browser's location question was never answered (see HARD_LIMIT_MS). */
export const fixUnanswered = (fix: PhoneFix): boolean => 'unanswered' in fix && fix.unanswered === true;

/**
 * Why the phone gave no position, or null when it gave one. (The project compiles without
 * strictNullChecks, where `if (!fix.ok)` does not narrow the union; `in` does.)
 */
export const fixIssue = (fix: PhoneFix): PhoneIssue | null => ('issue' in fix ? fix.issue : null);

/** GeolocationPositionError codes: 1 refused, 2 no fix (GPS off), 3 too slow. */
export const issueFromError = (code: number | undefined): PhoneIssue =>
  code === 1 ? 'DENIED' : code === 3 ? 'TIMEOUT' : 'UNAVAILABLE';

type Geo = Pick<Geolocation, 'getCurrentPosition'>;

/**
 * A safety net over the browser's own timeout, which does not start while the "allow location?"
 * question is on screen: a question left unanswered still ends, as a timeout, instead of leaving
 * the button spinning for ever.
 */
const HARD_LIMIT_MS = 45000;

const once = (geo: Geo, options: PositionOptions, hardLimitMs: number): Promise<PhoneFix> =>
  new Promise((resolve) => {
    let done = false;
    const finish = (fix: PhoneFix) => {
      if (done) {return;}
      done = true;
      clearTimeout(timer);
      resolve(fix);
    };
    const timer = setTimeout(() => finish({ ok: false, issue: 'TIMEOUT', unanswered: true }), hardLimitMs);
    try {
      geo.getCurrentPosition(
        (pos) => {
          const { latitude, longitude, accuracy } = pos.coords;
          if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) {
            finish({ ok: false, issue: 'UNAVAILABLE' });
            return;
          }
          finish({ ok: true, latitude, longitude, accuracy: Number.isFinite(accuracy) ? accuracy : undefined });
        },
        (err) => finish({ ok: false, issue: issueFromError(err?.code) }),
        options,
      );
    } catch {
      finish({ ok: false, issue: 'UNSUPPORTED' });
    }
  });

/**
 * Where the phone is. First the GPS (precise, up to 10 seconds); when that is slow or has no fix,
 * the network's rougher position (up to 6 more). A refusal is final: asking again only asks the
 * same blocked setting. So is a question left unanswered: a second try would only wait behind the
 * same question, doubling the wait.
 */
export const getPhoneLocation = async (
  geo: Geo | undefined = typeof navigator !== 'undefined' ? navigator.geolocation : undefined,
  secure: boolean = typeof window === 'undefined' || window.isSecureContext !== false,
  hardLimitMs: number = HARD_LIMIT_MS,
): Promise<PhoneFix> => {
  // Browsers only give a location to an https page.
  if (!geo || !secure) {return { ok: false, issue: 'UNSUPPORTED' };}
  const precise = await once(geo, { enableHighAccuracy: true, timeout: 10000, maximumAge: 30000 }, hardLimitMs);
  const issue = fixIssue(precise);
  if (issue === null || issue === 'DENIED' || issue === 'UNSUPPORTED' || fixUnanswered(precise)) {return precise;}
  const rough = await once(geo, { enableHighAccuracy: false, timeout: 6000, maximumAge: 120000 }, hardLimitMs);
  return rough.ok ? rough : precise;
};

/* ---------- Asking staff to turn GPS on ---------- */

export type PhoneKind = 'android' | 'ios' | 'other';

export const phoneKind = (userAgent: string): PhoneKind => {
  if (/iPhone|iPad|iPod/i.test(userAgent)) {return 'ios';}
  if (/Android/i.test(userAgent)) {return 'android';}
  return 'other';
};

export interface GpsHelp {
  title: string;
  intro: string;
  steps: string[];
}

/** What to tell the person, for what went wrong on their kind of phone. */
export const gpsHelp = (issue: PhoneIssue, kind: PhoneKind, unanswered = false): GpsHelp => {
  if (unanswered) {
    return {
      title: 'Please allow your location',
      intro:
        'Your browser is asking whether the CRM may use your location (a box on the screen, or an icon in the address bar). Please tap Allow, then Try again.',
      steps: [],
    };
  }
  if (issue === 'UNSUPPORTED') {
    return {
      title: 'This browser cannot share your location',
      intro: 'Please open the CRM in Chrome (Android) or Safari (iPhone) on your phone to check in with your location.',
      steps: [],
    };
  }
  if (issue === 'DENIED') {
    const steps: Record<PhoneKind, string[]> = {
      android: [
        'Tap the icon at the left of the address bar (the lock or ⓘ), then Permissions → Location → Allow.',
        'Make sure GPS is on: swipe down from the top of the screen and tap Location.',
        'Come back here and tap Try again.',
      ],
      ios: [
        'Open Settings → Privacy & Security → Location Services and turn it on.',
        'In the same list tap Safari Websites (or your browser) and choose "While Using the App".',
        'Come back, reload this page and tap Check in (or Check out) again.',
      ],
      other: [
        'Click the icon at the left of the address bar, then Site settings → Location → Allow.',
        'Make sure location is on for this device.',
        'Tap Try again.',
      ],
    };
    return {
      title: 'Please allow location for this site',
      intro: 'Location is blocked for the CRM, so your phone cannot share where you are.',
      steps: steps[kind],
    };
  }
  const steps: Record<PhoneKind, string[]> = {
    android: [
      'Swipe down from the top of the screen and tap Location (GPS) to turn it on.',
      'Tap Try again below.',
    ],
    ios: [
      'Open Settings → Privacy & Security → Location Services and turn it on.',
      'Come back here and tap Try again.',
    ],
    other: ['Turn on location for this device.', 'Tap Try again below.'],
  };
  return {
    title: 'Please turn on GPS (Location)',
    intro:
      issue === 'TIMEOUT'
        ? 'Your phone took too long to find where you are. Please check GPS is on; inside a building, standing near a window helps.'
        : 'Your phone did not give your location. Please turn on GPS and try again.',
    steps: steps[kind],
  };
};

/* ---------- How a stored location reads ---------- */

/** "350 m", "2.4 km". */
export const fmtDistance = (metres: number | null | undefined): string => {
  if (metres === null || metres === undefined || !Number.isFinite(metres)) {return '';}
  return metres < 1000 ? `${Math.round(metres)} m` : `${(metres / 1000).toFixed(1)} km`;
};

export const hasPosition = (loc: CheckLocation | null | undefined): loc is CheckLocation & { latitude: number; longitude: number } =>
  !!loc && typeof loc.latitude === 'number' && Number.isFinite(loc.latitude)
  && typeof loc.longitude === 'number' && Number.isFinite(loc.longitude);

/** The place on Google Maps (a pin, nothing else in the address). */
/** True when any of the locations carries an address, so the attribution is due. */
export const anyAddress = (locations: (CheckLocation | null | undefined)[]): boolean =>
  locations.some((l) => !!l?.address);

export const mapsUrl = (latitude: number, longitude: number): string =>
  `https://www.google.com/maps?q=${latitude.toFixed(6)},${longitude.toFixed(6)}`;

const ISSUE_TEXT: Record<string, string> = {
  DENIED: 'location was blocked on the phone',
  UNAVAILABLE: 'GPS was off or had no signal',
  TIMEOUT: 'the phone took too long to find it',
  UNSUPPORTED: 'the browser cannot share location',
  NOT_SENT: 'checked in from an older screen',
  INVALID: 'the phone sent a wrong position',
};

export const issueText = (issue: string | null | undefined): string =>
  (issue && ISSUE_TEXT[issue]) || 'no reason given';

export interface PlaceMeta {
  /** "Office", "Outside · 2.4 km", "Location", "No location" */
  label: string;
  /** Colour token, see stColours. */
  st: string;
  /** The longer explanation, for a tooltip. */
  title: string;
}

/** How a check-in's place reads; null when there is nothing to show. */
export const placeMeta = (loc: CheckLocation | null | undefined): PlaceMeta | null => {
  if (!loc) {return null;}
  const accuracy = typeof loc.accuracyMeters === 'number' ? ` (±${fmtDistance(loc.accuracyMeters)})` : '';
  switch (loc.place) {
    case 'OFFICE':
      return { label: 'Office', st: 'confirmed', title: `At the office${accuracy}` };
    case 'OUTSIDE': {
      const d = fmtDistance(loc.distanceMeters);
      return {
        label: d ? `Outside · ${d}` : 'Outside office',
        st: 'potential',
        title: `Outside the office${d ? `, ${d} away` : ''}${accuracy}. Open the map to see where.`,
      };
    }
    case 'NO_OFFICE':
      return { label: 'Location', st: 'draft', title: `Location kept${accuracy}; no office location is set to compare with.` };
    case 'NONE':
      return { label: 'No location', st: 'lost', title: `Without a location: ${issueText(loc.issue)}` };
    case 'REMOTE':
      return {
        label: 'Remote',
        st: 'lead',
        title: hasPosition(loc) ? `Works remotely${accuracy}. Open the map to see where.` : 'Works remotely',
      };
    default:
      return null;
  }
};

/** For the register's marks: a check-in away from the office, or without a location. */
export const placeFlag = (loc: CheckLocation | null | undefined): 'outside' | 'none' | null =>
  loc?.place === 'OUTSIDE' ? 'outside' : loc?.place === 'NONE' ? 'none' : null;

/** Added to the "Checked in at 9:42 AM" message. */
export const placeToast = (loc: CheckLocation | null | undefined): string => {
  switch (loc?.place) {
    case 'OFFICE':
      return ' · at the office';
    case 'OUTSIDE': {
      const d = fmtDistance(loc.distanceMeters);
      return ` · outside the office${d ? ` (${d} away)` : ''}`;
    }
    case 'NONE':
      return ' · without location';
    case 'REMOTE':
      return ' · remote';
    default:
      return '';
  }
};

/* ---------- The office location form ---------- */

export const DEFAULT_RADIUS_M = 200;
export const MIN_RADIUS_M = 50;
export const MAX_RADIUS_M = 5000;

/**
 * "9.931200, 76.267300" (as Google Maps copies it) -> both numbers; anything else null. Lets the
 * administrator paste the pair into the latitude box.
 */
export const parseLatLngPair = (text: string): { latitude: number; longitude: number } | null => {
  const m = text.trim().match(/^(-?\d+(?:\.\d+)?)\s*[,\s]\s*(-?\d+(?:\.\d+)?)$/);
  if (!m) {return null;}
  const latitude = Number(m[1]);
  const longitude = Number(m[2]);
  return validLatLng(latitude, longitude) ? { latitude, longitude } : null;
};

export const validLatLng = (latitude: number, longitude: number): boolean =>
  Number.isFinite(latitude) && Number.isFinite(longitude)
  && latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180;

/** What is wrong with the office location form, or null. */
export const officeLocationProblem = (latText: string, lngText: string, radiusText: string): string | null => {
  const lat = latText.trim();
  const lng = lngText.trim();
  if (!lat || !lng) {return 'Give both the latitude and the longitude, or use your current location';}
  const latitude = Number(lat);
  const longitude = Number(lng);
  if (!validLatLng(latitude, longitude)) {return 'Latitude is between -90 and 90, longitude between -180 and 180';}
  const radius = Number(radiusText.trim());
  if (!radiusText.trim() || !Number.isInteger(radius) || radius < MIN_RADIUS_M || radius > MAX_RADIUS_M) {
    return `The radius is a whole number of metres from ${MIN_RADIUS_M} to ${MAX_RADIUS_M}`;
  }
  return null;
};
