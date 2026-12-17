/**
 * The customer's project-type tags: "Kitchen", "Wardrobe", or both. Shown next to the customer's
 * name wherever they appear, so a wardrobe customer is told apart at a glance.
 */
import type { CSSProperties } from 'react';
import { normalizeProjectTypes, projectTypeLabel } from '../projectType';

interface Props {
  types?: ReadonlyArray<string> | null;
  /** xs: inside a list row; sm: a page header or a detail line. */
  size?: 'xs' | 'sm';
  /** Say "Not set" when the customer has none, instead of showing nothing. */
  showEmpty?: boolean;
  className?: string;
}

const STYLE: Record<string, CSSProperties> = {
  KITCHEN: {
    background: 'color-mix(in oklab, var(--color-primary-600) 14%, transparent)',
    color: 'var(--color-primary-600)',
  },
  WARDROBE: {
    background: 'var(--st-design-bg)',
    color: 'var(--st-design-fg)',
  },
};

export function ProjectTypeTags({ types, size = 'xs', showEmpty = false, className = '' }: Props) {
  const list = normalizeProjectTypes(types);
  const text = size === 'sm' ? 'text-[11.5px] px-2 py-[2px]' : 'text-[10px] px-1.5 py-[1px]';
  if (list.length === 0) {
    return showEmpty ? (
      <span className={`inline-flex items-center rounded-full border border-dashed border-background-500 ${text} font-medium text-text-500 ${className}`}>
        Not set
      </span>
    ) : null;
  }
  return (
    <span className={`inline-flex items-center gap-1 shrink-0 ${className}`} aria-label={`Project type: ${list.map(projectTypeLabel).join(', ')}`}>
      {list.map((t) => (
        <span
          key={t}
          className={`inline-flex items-center rounded-full ${text} font-semibold uppercase tracking-wide whitespace-nowrap`}
          style={STYLE[t]}
        >
          {projectTypeLabel(t)}
        </span>
      ))}
    </span>
  );
}

export default ProjectTypeTags;
