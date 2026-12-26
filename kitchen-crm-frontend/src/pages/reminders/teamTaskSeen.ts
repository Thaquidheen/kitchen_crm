/**
 * Team Tasks (admin): which group a task is listed in, and what "Seen" clears on it.
 */
import type { EmployeeTask } from '@/features/task-management/types';

type SeenFields = Pick<EmployeeTask, 'id' | 'completed' | 'completionSeenAt' | 'unreadForAssigner'>;
type GroupFields = SeenFields & Pick<EmployeeTask, 'taskDate'>;

export type GroupKey = 'replies' | 'review' | 'overdue' | 'today' | 'upcoming' | 'done';

const unread = (t: SeenFields) => t.unreadForAssigner ?? 0;

/** Where a task belongs by itself: new staff replies first, then by state and due date. */
export const naturalGroup = (t: GroupFields, today: string): GroupKey => {
  if (unread(t) > 0) {
    return 'replies';
  }
  if (t.completed) {
    return t.completionSeenAt ? 'done' : 'review';
  }
  if (t.taskDate < today) {
    return 'overdue';
  }
  return t.taskDate === today ? 'today' : 'upcoming';
};

/**
 * Where a task is listed. A task whose thread is open stays in the group it was opened in:
 * opening a thread marks its replies read, and a reply can arrive while it is open, and either
 * would otherwise move the task (and the thread being read) to another group.
 */
export const groupOf = (
  t: GroupFields,
  today: string,
  pinned: ReadonlyMap<number, GroupKey>,
  open: ReadonlySet<number>
): GroupKey => (open.has(t.id) && pinned.get(t.id)) || naturalGroup(t, today);

/** What "Seen" clears: the finished task waiting for review, and any new staff reply. */
export const seenSteps = (t: SeenFields) => ({
  completion: !!t.completed && !t.completionSeenAt,
  replies: unread(t) > 0,
});

/** "Seen" is offered when there is something on the row to clear. */
export const offersSeen = (t: SeenFields): boolean => {
  const s = seenSteps(t);
  return s.completion || s.replies;
};
