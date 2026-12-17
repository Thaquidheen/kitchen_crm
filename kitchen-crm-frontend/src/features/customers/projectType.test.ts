import { describe, expect, it } from 'vitest';
import {
  PROJECT_TYPE_FILTERS,
  PROJECT_TYPE_OPTIONS,
  matchesProjectType,
  normalizeProjectTypes,
  projectTypeLabel,
  projectTypesText,
  suggestedKitchenNames,
  toggleProjectType,
} from './projectType';

describe('project types', () => {
  it('offers Kitchen and Wardrobe, in that order', () => {
    expect(PROJECT_TYPE_OPTIONS.map((o) => o.value)).toEqual(['KITCHEN', 'WARDROBE']);
    expect(projectTypeLabel('WARDROBE')).toBe('Wardrobe');
    // A word from a newer server is shown as it came rather than hidden.
    expect(projectTypeLabel('PANTRY')).toBe('PANTRY');
  });

  it('shows the tags in one order whatever order they were ticked', () => {
    expect(normalizeProjectTypes(['WARDROBE', 'KITCHEN', 'WARDROBE'])).toEqual(['KITCHEN', 'WARDROBE']);
    expect(normalizeProjectTypes(['PANTRY'])).toEqual([]);
    expect(normalizeProjectTypes(undefined)).toEqual([]);
    expect(normalizeProjectTypes(null)).toEqual([]);
  });

  it('ticks and unticks', () => {
    expect(toggleProjectType([], 'WARDROBE')).toEqual(['WARDROBE']);
    expect(toggleProjectType(['WARDROBE'], 'KITCHEN')).toEqual(['KITCHEN', 'WARDROBE']);
    expect(toggleProjectType(['KITCHEN', 'WARDROBE'], 'KITCHEN')).toEqual(['WARDROBE']);
  });

  it('says the types in words', () => {
    expect(projectTypesText(['KITCHEN'])).toBe('Kitchen');
    expect(projectTypesText(['WARDROBE', 'KITCHEN'])).toBe('Kitchen + Wardrobe');
    expect(projectTypesText([])).toBe('');
  });

  it('filters the way the server does', () => {
    expect(PROJECT_TYPE_FILTERS.map((f) => f.value)).toEqual(['KITCHEN', 'WARDROBE', 'BOTH', 'NONE']);
    const both = ['KITCHEN', 'WARDROBE'];
    expect(matchesProjectType(both, 'KITCHEN')).toBe(true);
    expect(matchesProjectType(both, 'WARDROBE')).toBe(true);
    expect(matchesProjectType(both, 'BOTH')).toBe(true);
    expect(matchesProjectType(both, 'NONE')).toBe(false);
    expect(matchesProjectType(['KITCHEN'], 'WARDROBE')).toBe(false);
    expect(matchesProjectType(['KITCHEN'], 'BOTH')).toBe(false);
    expect(matchesProjectType([], 'NONE')).toBe(true);
    expect(matchesProjectType(undefined, 'NONE')).toBe(true);
    // No filter: everyone.
    expect(matchesProjectType([], undefined)).toBe(true);
    expect(matchesProjectType(['WARDROBE'], undefined)).toBe(true);
  });

  it('suggests a Wardrobe section in the quotation builder for a wardrobe customer', () => {
    expect(suggestedKitchenNames('Modular, L-Shape', ['KITCHEN'])).toEqual(['Modular', 'L-Shape']);
    expect(suggestedKitchenNames('Modular', ['KITCHEN', 'WARDROBE'])).toEqual(['Modular', 'Wardrobe']);
    // Older customers already have "Wardrobe" ticked among the kitchen types: not twice.
    expect(suggestedKitchenNames('Modular, Wardrobe', ['WARDROBE'])).toEqual(['Modular', 'Wardrobe']);
    expect(suggestedKitchenNames(undefined, ['WARDROBE'])).toEqual(['Wardrobe']);
    expect(suggestedKitchenNames('', [])).toEqual([]);
  });
});
