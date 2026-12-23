import { jsonRequest, request } from './http';

export type TodoStatus = 'TODO' | 'IN_PROGRESS' | 'DONE' | 'CANCELED';
export type TodoPriority = 'NONE' | 'URGENT' | 'HIGH' | 'MEDIUM' | 'LOW';
export type TodoVisibility = 'HOUSEHOLD' | 'RESTRICTED';

export interface TodoAccess {
  visibility: TodoVisibility;
  allowedUserIds: string[];
}

/** A todo; access is set only on a top-level todo, since a subtask follows its top-level todo's access. */
export interface Todo {
  id: string;
  parentId: string | null;
  title: string;
  description: string;
  status: TodoStatus;
  priority: TodoPriority;
  assigneeId: string | null;
  due: string | null;
  access: TodoAccess | null;
}

export interface TodoFields {
  title: string;
  description: string;
  priority: TodoPriority;
  assigneeId: string | null;
  due: string | null;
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
  | { type: 'clear-due' };

/** The todos in [statuses], only those assigned to the caller when [mineOnly]; answers 403 to a caller in no household. */
export async function listTodos(statuses: TodoStatus[], mineOnly: boolean, signal?: AbortSignal): Promise<Todo[]> {
  const query = `?status=${statuses.join(',')}${mineOnly ? '&assignee=me' : ''}`;
  return (await request<{ todos: Todo[] }>(`/api/todos${query}`, { signal })).todos;
}

/** A todo first, followed by every subtask under it; answers 404 when the caller may not see it. */
export async function findTodoTree(id: string, signal?: AbortSignal): Promise<Todo[]> {
  return (await request<{ todos: Todo[] }>(`/api/todos/${encodeURIComponent(id)}`, { signal })).todos;
}

/** Creates a todo; answers 400 when the assignee may not see it or the chosen members leave out the caller. */
export async function createTodo(fields: TodoFields, placement: TodoPlacement): Promise<void> {
  await request('/api/todos', jsonRequest('POST', { ...fields, ...placement }));
}

/** Applies [changes] in order; answers 409 when someone else changed the todo first. */
export async function changeTodo(id: string, changes: TodoChange[]): Promise<void> {
  await request(`/api/todos/${encodeURIComponent(id)}`, jsonRequest('PATCH', { changes }));
}

/** Changes who may see a top-level todo; answers 403 unless the caller made it or is an admin. */
export async function changeTodoAccess(id: string, access: TodoAccess): Promise<void> {
  await request(`/api/todos/${encodeURIComponent(id)}/access`, jsonRequest('PUT', access));
}

/** Deletes a todo with every subtask under it; answers 403 unless the caller made it or is an admin. */
export async function deleteTodo(id: string): Promise<void> {
  await request(`/api/todos/${encodeURIComponent(id)}`, { method: 'DELETE' });
}
