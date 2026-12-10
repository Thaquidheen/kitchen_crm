import React from 'react';
import { MapPin, MapPinOff } from 'lucide-react';
import { stColours } from '../attendanceRules';
import { hasPosition, mapsUrl, placeMeta } from '../location';
import type { CheckLocation } from '../types';

/**
 * Where a check-in or check-out was done from: "Office", "Outside · 2.4 km", "Location" (no office
 * set), "No location" or "Remote". With a position it opens the place on Google Maps in a new tab.
 * With `address`, the place in words (looked up by OpenStreetMap after the check-in) goes under it
 * once the server has it.
 */
export const PlaceBadge: React.FC<{ location?: CheckLocation | null; small?: boolean; address?: boolean }> = ({
  location,
  small,
  address,
}) => {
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
  const badge = hasPosition(location) ? (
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
  ) : (
    <span title={m.title} className={className} style={stColours(m.st)}>
      {content}
    </span>
  );
  const where = address && location?.address ? location.address.trim() : '';
  if (!where) {return badge;}
  return (
    <span className="inline-flex flex-col items-start gap-[2px] min-w-0">
      {badge}
      <span
        className={`${small ? 'text-[10.5px]' : 'text-[11.5px]'} leading-tight text-text-500 whitespace-normal break-words max-w-[240px]`}
        title={where}
      >
        {where}
      </span>
    </span>
  );
};

/** Where the place names come from; shown once wherever addresses are. */
export const PlaceAttribution: React.FC<{ className?: string }> = ({ className }) => (
  <span className={`text-[10.5px] text-text-500 ${className ?? ''}`}>
    Addresses are approximate, from the position the phone gave. Place names ©{' '}
    <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener noreferrer" className="hover:underline">
      OpenStreetMap
    </a>{' '}
    contributors.
  </span>
);

/** True when any of the locations carries an address, so the attribution is due. */
export const anyAddress = (locations: (CheckLocation | null | undefined)[]): boolean =>
  locations.some((l) => !!l?.address);
