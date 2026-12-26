import { describe, expect, it } from 'vitest';
import { inNewReplies, offersSeen, seenSteps } from './teamTaskSeen';

const task = (over: Partial<{ id: number; completed: boolean; completionSeenAt: string | null; unreadForAssigner: number }> = {}) => ({
  id: 7,
  completed: false,
  completionSeenAt: null,
  unreadForAssigner: 0,
  ...over,
});
const none = new Set<number>();

describe('inNewReplies', () => {
  it('lists a task with a reply not read yet', () => {
    expect(inNewReplies(task({ unreadForAssigner: 1 }), none, none)).toBe(true);
  });
  it('keeps a task opened with new replies there while its thread is open', () => {
    // Opening the thread marked it read: unread is 0 now, but it is still being read.
    expect(inNewReplies(task(), new Set([7]), new Set([7]))).toBe(true);
  });
  it('lets it go once the thread is closed', () => {
    expect(inNewReplies(task(), new Set([7]), none)).toBe(false);
  });
  it('does not hold a task that had no new replies when opened', () => {
    expect(inNewReplies(task(), none, new Set([7]))).toBe(false);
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
