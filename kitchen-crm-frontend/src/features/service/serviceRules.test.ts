import { describe, expect, it } from 'vitest';
import { entryText, mainStep, matches, needsSomething, telOf } from './serviceRules';

const row = { id: 12, customerName: 'Dr Vivek', customerPhone: '+91 70344 29290', customerPlace: 'Kanhangad', title: 'Drawer channel broken' };

describe('matches', () => {
  it('finds by name, place and what is wrong, any case', () => {
    expect(matches(row, 'vivek')).toBe(true);
    expect(matches(row, 'KANHANGAD')).toBe(true);
    expect(matches(row, 'channel')).toBe(true);
    expect(matches(row, 'hinge')).toBe(false);
  });
  it('finds by phone digits whatever the spacing', () => {
    expect(matches(row, '70344')).toBe(true);
    expect(matches(row, '7034429290')).toBe(true);
    expect(matches(row, '12')).toBe(true); // the complaint number
    expect(matches(row, '99999')).toBe(false);
  });
  it('shows everything for an empty search', () => {
    expect(matches(row, '  ')).toBe(true);
  });
});

describe('steps', () => {
  it('makes the waited-for step stand out', () => {
    expect(mainStep(['START', 'RESOLVE', 'NOTE'])).toBe('START');
    expect(mainStep(['RESOLVE', 'NOTE'])).toBe('RESOLVE');
    expect(mainStep(['REOPEN', 'NOTE'])).toBe('REOPEN');
    expect(mainStep(['NOTE'])).toBe(null);
  });
  it('asks for something said only on a note or a reopen', () => {
    expect(needsSomething('NOTE')).toBe(true);
    expect(needsSomething('REOPEN')).toBe(true);
    expect(needsSomething('RESOLVE')).toBe(false);
  });
  it('words the timeline', () => {
    expect(entryText({ action: 'REGISTERED' })).toBe('registered the complaint');
    expect(entryText({ action: 'RESOLVE' })).toBe('marked it resolved');
  });
});

describe('telOf', () => {
  it('makes a callable number, or none', () => {
    expect(telOf('+91 70344 29290')).toBe('+917034429290');
    expect(telOf('call office')).toBe(null);
    expect(telOf(null)).toBe(null);
  });
  it('calls the first of two numbers', () => {
    expect(telOf('98470 12345 / 94470 54321')).toBe('9847012345');
    expect(telOf('98470 12345, 94470 54321')).toBe('9847012345');
    expect(telOf('98470 12345 or 94470 54321')).toBe('9847012345');
  });
});
