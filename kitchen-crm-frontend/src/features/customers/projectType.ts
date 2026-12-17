/**
 * A customer's project type: what is being made for them, a kitchen, wardrobes, or both. Chosen
 * when the customer is added and shown as a tag wherever the customer appears, so a wardrobe
 * customer is told apart at a glance on the quotation, design and production screens.
 */
import type { ProjectType, ProjectTypeFilter } from './types';

export const PROJECT_TYPE_OPTIONS: ReadonlyArray<{ value: ProjectType; label: string }> = [
  { value: 'KITCHEN', label: 'Kitchen' },
  { value: 'WARDROBE', label: 'Wardrobe' },
];

/** The order the tags are shown in. */
const ORDER: ReadonlyArray<ProjectType> = PROJECT_TYPE_OPTIONS.map((o) => o.value);

export const PROJECT_TYPE_REQUIRED = 'Choose Kitchen, Wardrobe or both';

export const projectTypeLabel = (type: string): string =>
  PROJECT_TYPE_OPTIONS.find((o) => o.value === type)?.label ?? type;

/** The types in display order, each once, words the screens do not know left out. */
export function normalizeProjectTypes(types: ReadonlyArray<string> | null | undefined): ProjectType[] {
  if (!types) {
    return [];
  }
  return ORDER.filter((t) => types.includes(t));
}

/** Tick or untick one type. */
export function toggleProjectType(types: ReadonlyArray<ProjectType>, type: ProjectType): ProjectType[] {
  const current = normalizeProjectTypes(types);
  return current.includes(type) ? current.filter((t) => t !== type) : normalizeProjectTypes([...current, type]);
}

/** "Kitchen", "Wardrobe" or "Kitchen + Wardrobe"; empty when none is set. */
export function projectTypesText(types: ReadonlyArray<string> | null | undefined): string {
  return normalizeProjectTypes(types).map(projectTypeLabel).join(' + ');
}

export const PROJECT_TYPE_FILTERS: ReadonlyArray<{ value: ProjectTypeFilter; label: string }> = [
  { value: 'KITCHEN', label: 'Kitchen' },
  { value: 'WARDROBE', label: 'Wardrobe' },
  { value: 'BOTH', label: 'Kitchen + Wardrobe' },
  { value: 'NONE', label: 'Not set' },
];

/** Whether a customer with these types is in the filter (the server's rule, for the screens' own lists). */
export function matchesProjectType(
  types: ReadonlyArray<string> | null | undefined,
  filter: ProjectTypeFilter | undefined,
): boolean {
  const list = normalizeProjectTypes(types);
  switch (filter) {
    case 'KITCHEN':
      return list.includes('KITCHEN');
    case 'WARDROBE':
      return list.includes('WARDROBE');
    case 'BOTH':
      return list.includes('KITCHEN') && list.includes('WARDROBE');
    case 'NONE':
      return list.length === 0;
    default:
      return true;
  }
}

/**
 * The kitchen names the quotation builder suggests for a customer: their kitchen types (Modular,
 * L-Shape, …) and, for a wardrobe customer, "Wardrobe" too, once.
 */
export function suggestedKitchenNames(
  kitchenTypes: string | null | undefined,
  projectTypes: ReadonlyArray<string> | null | undefined,
): string[] {
  const names = (kitchenTypes ?? '')
    .split(',')
    .map((t) => t.trim())
    .filter(Boolean);
  if (normalizeProjectTypes(projectTypes).includes('WARDROBE') && !names.some((n) => n.toLowerCase() === 'wardrobe')) {
    names.push('Wardrobe');
  }
  return names;
}
