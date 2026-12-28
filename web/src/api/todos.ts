import { jsonRequest, request } from './http';

export type TodoStatus = 'TODO' | 'IN_PROGRESS' | 'DONE' | 'CANCELED';
export type TodoPriority = 'NONE' | 'URGENT' | 'HIGH' | 'MEDIUM' | 'LOW';
export type TodoVisibility = 'HOUSEHOLD' | 'RESTRICTED';

export interface TodoAccess {
  visibility: TodoVisibility;
  allowedUserIds: string[];
}

export type RecurrenceFrequency = 'DAILY' | 'WEEKLY' | 'MONTHLY' | 'YEARLY';
export type DayOfWeek = 'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY';

/** How a todo comes back once it is finished or canceled: on set days, or some time after the day that was. */
export type Recurrence =
  | { type: 'daily'; interval: number }
  | { type: 'weekly'; interval: number; daysOfWeek: DayOfWeek[] }
  | { type: 'monthly'; interval: number; dayOfMonth: number }
  | { type: 'yearly'; interval: number; month: number; dayOfMonth: number }
  | { type: 'after-completion'; frequency: RecurrenceFrequency; interval: number };

/** A todo; what it lacks is left out. Access is set only on a top-level todo, since a subtask follows its top-level todo's access. */
export interface Todo {
  id: string;
  parentId?: string;
  parentTitle?: string;
  title: string;
  description: string;
  status: TodoStatus;
  priority: TodoPriority;
  assigneeId?: string;
  /** Who is to do it: its assignee, or else its creator. */
  responsibleId: string;
  due?: string;
  recurrence?: Recurrence;
  access?: TodoAccess;
  /** Whether the caller may nudge whoever is responsible to do it. */
  nudgeable: boolean;
  /** Which save of the todo this is; a change names the one it was decided on. */
  version: number;
  /** How many of its direct subtasks are done, out of those not canceled, counted by the server. */
  subtasks: { done: number; total: number };
}

/** What a new todo starts with; what is left out is empty. */
export interface TodoFields {
  title: string;
  description?: string;
  priority?: TodoPriority;
  assigneeId?: string | null;
  due?: string | null;
  recurrence?: Recurrence;
}

/** Where a new todo goes: under a parent, or at the top with who may see it. */
export type TodoPlacement = { parentId: string } | { access: TodoAccess };

export type TodoChange =
  | { type: 'rename'; title: string }
  | { type: 'describe'; description: string }
  | { type: 'status'; status: TodoStatus }
  | { type: 'priority'; priority: TodoPriority }
  | { type: 'assign'; assigneeId: string }
  | { type: 'unassign' }
  | { type: 'reschedule'; due: string }
  | { type: 'clear-due' }
  | { type: 'access'; access: TodoAccess }
  | { type: 'repeat'; recurrence: Recurrence }
  | { type: 'stop-repeating' };

/** Which todos to list. */
export interface TodoSearch {
  statuses: TodoStatus[];
  /** Only those assigned to this member, 'me' for the caller; '' for all. */
  assignee: string;
  /** Only those whose title contains this; '' for all. */
  title: string;
  /** Leaves out subtasks. */
  topLevelOnly: boolean;
}

/** The todos of [search], the soonest due first and undated last; answers 403 to a caller in no household. */
export async function listTodos({ statuses, assignee, title, topLevelOnly }: TodoSearch, signal?: AbortSignal): Promise<Todo[]> {
  const query = new URLSearchParams({ status: statuses.join(','), top: String(topLevelOnly) });
  if (assignee) query.set('assignee', assignee);
  if (title) query.set('q', title);
  return (await request<{ todos: Todo[] }>(`/api/todos?${query}`, { signal })).todos;
}

/** A todo first, followed by every subtask under it; answers 404 when the caller may not see it. */
export async function findTodoTree(id: string, signal?: AbortSignal): Promise<Todo[]> {
  return (await request<{ todos: Todo[] }>(`/api/todos/${encodeURIComponent(id)}`, { signal })).todos;
}

/** Creates a todo; answers 400 when the assignee may not see it or the chosen members leave out the caller. */
export async function createTodo(fields: TodoFields, placement: TodoPlacement): Promise<void> {
  await request('/api/todos', jsonRequest('POST', { ...fields, ...placement }));
}

/**
 * Applies [changes] in order, all or none, to the todo as it was read; answers 412 when someone changed it since, and 403
 * when they change who may see it and the caller neither made it nor is an admin. Returns the todo as saved.
 */
export function changeTodo({ id, version }: Todo, changes: TodoChange[]): Promise<Todo> {
  return request(`/api/todos/${encodeURIComponent(id)}`, jsonRequest('PATCH', { changes }, { 'If-Match': `"${version}"` }));
}

/**
 * Notifies whoever is responsible for a todo that the caller presses them to do it; answers 404 when the caller may not
 * see it, 409 when it may not be nudged any more, 422 when they receive no notifications, and 429 within five seconds of
 * the last nudge.
 */
export async function nudgeTodo(id: string): Promise<void> {
  await request(`/api/todos/${encodeURIComponent(id)}/nudges`, { method: 'POST' });
}

/** Deletes a todo with every subtask under it; answers 403 unless the caller made it or is an admin. */
export async function deleteTodo(id: string): Promise<void> {
  await request(`/api/todos/${encodeURIComponent(id)}`, { method: 'DELETE' });
}
