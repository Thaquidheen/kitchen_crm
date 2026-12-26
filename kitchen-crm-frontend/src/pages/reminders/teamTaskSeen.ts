/**
 * Team Tasks (admin): when a task counts as "New replies" and what "Seen" clears on it.
 */
import type { EmployeeTask } from '@/features/task-management/types';

type SeenFields = Pick<EmployeeTask, 'id' | 'completed' | 'completionSeenAt' | 'unreadForAssigner'>;

const unread = (t: SeenFields) => t.unreadForAssigner ?? 0;

/**
 * Listed under "New replies": a staff reply not read yet, or a task opened with new replies whose
 * thread is still open. Opening a thread marks it read, and without the second part the task
 * would jump to another group while it is being read.
 */
export const inNewReplies = (t: SeenFields, keptOpen: ReadonlySet<number>, open: ReadonlySet<number>): boolean =>
  unread(t) > 0 || (keptOpen.has(t.id) && open.has(t.id));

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
