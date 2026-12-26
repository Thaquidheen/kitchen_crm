/**
 * Kitchen / Wardrobe on the Designs page: show every design, or only the kitchen or only the
 * wardrobe designs. A customer with both has one of each, so they appear under both.
 */
import { ChefHat, Shirt } from 'lucide-react';
import { DESIGN_TYPE_SWITCH, type DesignTypeSwitch as SwitchValue } from '../designTypes';

export function DesignTypeSwitch({
  value,
  onChange,
  counts,
}: {
  value: SwitchValue;
  onChange: (v: SwitchValue) => void;
  /** How many designs each choice would show, when known. */
  counts?: Partial<Record<SwitchValue, number>>;
}) {
  return (
    <div
      role="radiogroup"
      aria-label="Kitchen or wardrobe designs"
      className="inline-flex p-[3px] gap-[3px] rounded-[11px] border border-background-600 bg-background-800"
    >
      {DESIGN_TYPE_SWITCH.map((o) => {
        const active = value === o.value;
        const n = counts?.[o.value];
        return (
          <button
            key={o.value}
            type="button"
            role="radio"
            aria-checked={active}
            onClick={() => onChange(o.value)}
            className={`inline-flex items-center gap-1.5 h-8 px-3 rounded-[8px] text-[12.5px] whitespace-nowrap transition-colors ${
              active ? 'font-semibold text-text-900' : 'font-medium text-text-600 hover:text-text-900'
            }`}
            style={active ? { background: 'color-mix(in oklab, var(--color-primary-600) 16%, transparent)' } : undefined}
          >
            {o.value === 'KITCHEN' && <ChefHat size={14} />}
            {o.value === 'WARDROBE' && <Shirt size={14} />}
            {o.label}
            {n !== undefined && <span className="text-[11px] text-text-500 tabular-nums">{n}</span>}
          </button>
        );
      })}
    </div>
  );
}
