import { describe, expect, it } from 'vitest';
import { clock, entryText, feedText, filterRows, isOpen, textLength } from './ticketRules';
import { pickAudioType } from './media';
import type { TicketRow } from './types';

const row = (over: Partial<TicketRow>): TicketRow => ({
  id: 1,
  kind: 'BUG',
  title: 'Saving fails',
  priority: 'NORMAL',
  status: 'NEW',
  raisedById: 5,
  raisedByName: 'Asha',
  createdAt: '2026-12-24T10:00:00',
  lastActivityAt: '2026-12-24T10:00:00',
  notes: 0,
  unread: false,
  ...over,
});

describe('ticket list filters', () => {
  const rows = [
    row({ id: 1, status: 'NEW' }),
    row({ id: 2, status: 'TO_VERIFY', kind: 'FEATURE', title: 'WhatsApp the PDF' }),
    row({ id: 3, status: 'CLOSED', raisedByName: 'Ravi' }),
    row({ id: 4, status: 'REOPENED' }),
  ];
  const ids = (r: TicketRow[]) => r.map((x) => x.id);

  it('open means anything not closed', () => {
    expect(ids(filterRows(rows, 'OPEN', '', ''))).toEqual([1, 2, 4]);
    expect(isOpen('REOPENED')).toBe(true);
    expect(isOpen('CLOSED')).toBe(false);
  });
  it('to verify, closed and all', () => {
    expect(ids(filterRows(rows, 'TO_VERIFY', '', ''))).toEqual([2]);
    expect(ids(filterRows(rows, 'CLOSED', '', ''))).toEqual([3]);
    expect(ids(filterRows(rows, 'ALL', '', ''))).toEqual([1, 2, 3, 4]);
  });
  it('kind and search', () => {
    expect(ids(filterRows(rows, 'ALL', 'FEATURE', ''))).toEqual([2]);
    expect(ids(filterRows(rows, 'ALL', '', 'whatsapp'))).toEqual([2]);
    expect(ids(filterRows(rows, 'ALL', '', '#3'))).toEqual([3]);
    expect(ids(filterRows(rows, 'ALL', '', 'ravi'))).toEqual([3]);
    expect(ids(filterRows(rows, 'ALL', '', '  '))).toEqual([1, 2, 3, 4]);
  });
});

describe('ticket words', () => {
  it('says what each step did', () => {
    expect(entryText({ action: 'RAISED' })).toBe('raised the ticket');
    expect(entryText({ action: 'SEND_TO_VERIFY' })).toBe('sent it to be verified');
    expect(entryText({ action: 'REOPEN' })).toBe('reopened it');
  });
  it('the bell line names who did it', () => {
    expect(feedText('SEND_TO_VERIFY', 'Super Admin')).toBe('Super Admin asks you to verify the fix');
    expect(feedText('REOPEN', 'Asha')).toBe('Asha says it is not fixed');
    expect(feedText('RAISED', null)).toBe('Someone raised a new ticket');
    expect(feedText(null, 'Asha')).toBe('Asha added a note');
  });
  it('counts characters as a person sees them, ends trimmed', () => {
    expect(textLength('  hi \n')).toBe(2);
    expect(textLength('\u{1F600}\u{1F600}')).toBe(2);
  });
  it('shows a voice message length as a clock', () => {
    expect(clock(0)).toBe('0:00');
    expect(clock(65)).toBe('1:05');
    expect(clock(299.6)).toBe('5:00');
  });
});

describe('recording type', () => {
  it('takes the first the browser supports', () => {
    expect(pickAudioType((t) => t === 'audio/mp4')).toBe('audio/mp4');
    expect(pickAudioType((t) => t.startsWith('audio/webm'))).toBe('audio/webm;codecs=opus');
    expect(pickAudioType(() => false)).toBe('');
  });
});
