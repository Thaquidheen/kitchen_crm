import { describe, expect, it } from 'vitest';
import {
  customerDesignTypes,
  designTypeOf,
  designsByType,
  inTypeSwitch,
  libraryDesignRows,
  parseTypeSwitch,
  quotationGateAll,
} from './designTypes';

describe('a design per project type', () => {
  it('the designs a customer should have, kitchen first', () => {
    expect(customerDesignTypes(['WARDROBE', 'KITCHEN'])).toEqual(['KITCHEN', 'WARDROBE']);
    expect(customerDesignTypes(['WARDROBE'])).toEqual(['WARDROBE']);
    expect(customerDesignTypes([])).toEqual(['KITCHEN']);
    expect(customerDesignTypes(null)).toEqual(['KITCHEN']);
  });

  it('which design a job is (an older server leaves it out)', () => {
    expect(designTypeOf({ projectType: 'WARDROBE', customerProjectTypes: ['KITCHEN', 'WARDROBE'] })).toBe('WARDROBE');
    expect(designTypeOf({ projectType: null, customerProjectTypes: ['WARDROBE'] })).toBe('WARDROBE');
    expect(designTypeOf({ customerProjectTypes: ['KITCHEN', 'WARDROBE'] })).toBe('KITCHEN');
  });

  it('the newest design of each type, a type with none shown empty', () => {
    const both = ['KITCHEN', 'WARDROBE'];
    const jobs = [
      { id: 3, projectType: 'KITCHEN' as const, customerProjectTypes: both },
      { id: 9, projectType: 'KITCHEN' as const, customerProjectTypes: both },
    ];
    const out = designsByType(jobs, both);
    expect(out.map((e) => [e.type, e.job?.id ?? null])).toEqual([
      ['KITCHEN', 9],
      ['WARDROBE', null],
    ]);
  });

  it('the Designs page switch', () => {
    expect(inTypeSwitch('WARDROBE', 'ALL')).toBe(true);
    expect(inTypeSwitch('WARDROBE', 'KITCHEN')).toBe(false);
    expect(inTypeSwitch(null, 'KITCHEN')).toBe(true);
    expect(parseTypeSwitch('wardrobe')).toBe('WARDROBE');
    expect(parseTypeSwitch('sofa')).toBe('ALL');
    expect(parseTypeSwitch(null)).toBe('ALL');
  });
});

describe('moving a customer with two designs to Quotation Stage', () => {
  const approved = { status: 'APPROVED_BY_ADMIN' as const, approvedInForce: true, designerName: 'A' };
  const open = { status: 'IN_PROGRESS' as const, approvedInForce: false, designerName: 'Bina' };

  it('ready only when both are approved', () => {
    expect(quotationGateAll([{ type: 'KITCHEN', job: approved }, { type: 'WARDROBE', job: approved }]).gate).toBe('READY');
  });
  it('names the design that holds it up', () => {
    expect(quotationGateAll([{ type: 'KITCHEN', job: approved }, { type: 'WARDROBE', job: open }])).toEqual({
      gate: 'WITH_DESIGNER',
      type: 'WARDROBE',
      designerName: 'Bina',
    });
    expect(quotationGateAll([{ type: 'KITCHEN', job: approved }, { type: 'WARDROBE', job: null }])).toMatchObject({
      gate: 'NEEDS_DESIGN',
      type: 'WARDROBE',
    });
  });
});

describe('the Customer designs table, one row per design', () => {
  const kitchen = { id: 1, projectType: 'KITCHEN' as const, customerProjectTypes: ['KITCHEN', 'WARDROBE'] };
  const rows = [
    { customerId: 5, customerName: 'A', customerProjectTypes: ['KITCHEN', 'WARDROBE'], customerStatus: 'QUOTE_GIVEN', design: null, designs: [kitchen] },
    { customerId: 6, customerName: 'B', customerProjectTypes: ['WARDROBE'], customerStatus: 'QUOTE_GIVEN', design: null, designs: [] },
  ] as never[];
  it('a customer with both has two rows; a missing design is shown missing', () => {
    const out = libraryDesignRows(rows, 'ALL');
    expect(out.map((r) => [r.customerId, r.projectType, r.design?.id ?? null, r.designCount])).toEqual([
      [5, 'KITCHEN', 1, 2],
      [5, 'WARDROBE', null, 2],
      [6, 'WARDROBE', null, 1],
    ]);
  });
  it('the switch keeps only that kind', () => {
    expect(libraryDesignRows(rows, 'WARDROBE').map((r) => r.customerId)).toEqual([5, 6]);
    expect(libraryDesignRows(rows, 'KITCHEN').map((r) => r.customerId)).toEqual([5]);
  });
});
