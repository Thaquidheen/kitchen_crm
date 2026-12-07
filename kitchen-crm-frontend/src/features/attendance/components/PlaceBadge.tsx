import React from 'react';
import { MapPin, MapPinOff } from 'lucide-react';
import { stColours } from '../attendanceRules';
import { hasPosition, mapsUrl, placeMeta } from '../location';
import type { CheckLocation } from '../types';

/**
 * Where a check-in or check-out was done from: "Office", "Outside · 2.4 km", "Location" (no office
 * set) or "No location". With a position it opens the place on Google Maps in a new tab.
 */
export const PlaceBadge: React.FC<{ location?: CheckLocation | null; small?: boolean }> = ({ location, small }) => {
  const m = placeMeta(location);
  if (!m) {return null;}
  const Icon = location?.place === 'NONE' ? MapPinOff : MapPin;
  const className = `inline-flex items-center gap-1 rounded-full font-semibold whitespace-nowrap ${
    small ? 'px-1.5 py-[1px] text-[10.5px]' : 'px-2 py-[2px] text-[11.5px]'
  }`;
  const content = (
    <>
      <Icon size={small ? 11 : 12} />
      {m.label}
    </>
  );
  if (hasPosition(location)) {
    return (
      <a
        href={mapsUrl(location.latitude, location.longitude)}
        target="_blank"
        rel="noopener noreferrer"
        title={m.title}
        className={`${className} hover:underline`}
        style={stColours(m.st)}
        onClick={(e) => e.stopPropagation()}
      >
        {content}
      </a>
    );
  }
  return (
    <span title={m.title} className={className} style={stColours(m.st)}>
      {content}
    </span>
  );
};
