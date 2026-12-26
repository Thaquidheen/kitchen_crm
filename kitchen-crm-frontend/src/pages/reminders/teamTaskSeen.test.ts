import { describe, expect, it } from 'vitest';
import { groupOf, naturalGroup, offersSeen, seenSteps, type GroupKey } from './teamTaskSeen';

const TODAY = '2026-12-26';
const task = (
  over: Partial<{ id: number; completed: boolean; completionSeenAt: string | null; unreadForAssigner: number; taskDate: string }> = {}
) => ({
  id: 7,
  completed: false,
  completionSeenAt: null,
  unreadForAssigner: 0,
  taskDate: TODAY,
  ...over,
});
const none = new Set<number>();
const noPins = new Map<number, GroupKey>();

describe('naturalGroup', () => {
  it('puts new staff replies first, whatever the state', () => {
    expect(naturalGroup(task({ unreadForAssigner: 1, completed: true }), TODAY)).toBe('replies');
  });
  it('sorts the rest by state and due date', () => {
    expect(naturalGroup(task({ completed: true }), TODAY)).toBe('review');
    expect(naturalGroup(task({ completed: true, completionSeenAt: '2026-12-26T10:00:00' }), TODAY)).toBe('done');
    expect(naturalGroup(task({ taskDate: '2026-12-20' }), TODAY)).toBe('overdue');
    expect(naturalGroup(task(), TODAY)).toBe('today');
    expect(naturalGroup(task({ taskDate: '2026-12-30' }), TODAY)).toBe('upcoming');
  });
});

describe('groupOf', () => {
  const open = new Set([7]);
  it('keeps a task opened under New replies there after its thread marked it read', () => {
    expect(groupOf(task(), TODAY, new Map([[7, 'replies']]), open)).toBe('replies');
  });
  it('does not move an open thread to New replies when a reply arrives while it is read', () => {
    expect(groupOf(task({ taskDate: '2026-12-20', unreadForAssigner: 1 }), TODAY, new Map([[7, 'overdue']]), open)).toBe('overdue');
  });
  it('lets the task go to its own group once the thread is closed', () => {
    expect(groupOf(task(), TODAY, new Map([[7, 'replies']]), none)).toBe('today');
  });
  it('places unpinned tasks by themselves', () => {
    expect(groupOf(task({ unreadForAssigner: 1 }), TODAY, noPins, none)).toBe('replies');
  });
});

describe('seenSteps', () => {
  it('clears both the completion and the new reply on a finished task with a reply', () => {
    // The case in the bug report: "Seen" used to clear only the completion, so it stayed under New replies.
    expect(seenSteps(task({ completed: true, unreadForAssigner: 1 }))).toEqual({ completion: true, replies: true });
  });
  it('clears only the reply on an open task', () => {
    expect(seenSteps(task({ unreadForAssigner: 2 }))).toEqual({ completion: false, replies: true });
  });
  it('does not mark a completion seen twice', () => {
    expect(seenSteps(task({ completed: true, completionSeenAt: '2026-12-26T10:00:00' })).completion).toBe(false);
  });
});

describe('offersSeen', () => {
  it('is offered when there is something to clear, and not otherwise', () => {
    expect(offersSeen(task({ completed: true }))).toBe(true);
    expect(offersSeen(task({ unreadForAssigner: 1 }))).toBe(true);
    expect(offersSeen(task())).toBe(false);
    expect(offersSeen(task({ completed: true, completionSeenAt: '2026-12-26T10:00:00' }))).toBe(false);
  });
});
