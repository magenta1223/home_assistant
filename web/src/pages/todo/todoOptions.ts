import type { TodoPriority, TodoStatus } from '../../api/todos';

/** The statuses in the order the list groups them, with their names. */
export const STATUSES: { value: TodoStatus; name: string }[] = [
  { value: 'TODO', name: '할 일' },
  { value: 'IN_PROGRESS', name: '진행 중' },
  { value: 'DONE', name: '완료' },
  { value: 'CANCELED', name: '취소' },
];

/** The priorities with their names and the mark the list shows. */
export const PRIORITIES: { value: TodoPriority; name: string; mark: string }[] = [
  { value: 'NONE', name: '없음', mark: '' },
  { value: 'URGENT', name: '긴급', mark: '!!' },
  { value: 'HIGH', name: '높음', mark: '↑' },
  { value: 'MEDIUM', name: '보통', mark: '–' },
  { value: 'LOW', name: '낮음', mark: '↓' },
];

/** The statuses still open, which the list shows unless closed ones are asked for. */
export const OPEN_STATUSES: TodoStatus[] = ['TODO', 'IN_PROGRESS'];

/** The statuses the board has a column for, in the order of its columns. */
export const BOARD_STATUSES: TodoStatus[] = ['TODO', 'IN_PROGRESS', 'DONE'];

export function statusName(status: TodoStatus): string {
  return STATUSES.find((option) => option.value === status)!.name;
}

export function priorityOf(priority: TodoPriority) {
  return PRIORITIES.find((option) => option.value === priority)!;
}
