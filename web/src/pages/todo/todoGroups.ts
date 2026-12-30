import type { Todo } from '../../api/todos';
import { dayFromToday } from '../../days';
import { STATUSES } from './todoOptions';

/** Todos listed under one heading. */
export interface TodoGroup {
  name: string;
  todos: Todo[];
}

/** [todos] in a group for each status that has any. */
export function groupByStatus(todos: Todo[]): TodoGroup[] {
  return groupBy(todos, STATUSES.map((option) => option.name), (todo) =>
    STATUSES.find((option) => option.value === todo.status)!.name);
}

/** [todos] in a group for how soon they are due, for each that has any; a week ends on Sunday. */
export function groupByDue(todos: Todo[]): TodoGroup[] {
  const today = dayFromToday(0);
  const sunday = dayFromToday((7 - new Date().getDay()) % 7);
  return groupBy(todos, ['지남', '오늘', '이번 주', '나중', '날짜 없음'], ({ due }) => {
    if (!due) return '날짜 없음';
    if (due < today) return '지남';
    if (due === today) return '오늘';
    return due <= sunday ? '이번 주' : '나중';
  });
}

function groupBy(todos: Todo[], names: string[], nameOf: (todo: Todo) => string): TodoGroup[] {
  return names
    .map((name) => ({ name, todos: todos.filter((todo) => nameOf(todo) === name) }))
    .filter((group) => group.todos.length > 0);
}

/** The subtasks among [todos] by the id of the todo each is directly under. */
export function childrenByParent(todos: Todo[]): Map<string, Todo[]> {
  const children = new Map<string, Todo[]>();
  for (const todo of todos) {
    if (todo.parentId) children.set(todo.parentId, [...(children.get(todo.parentId) ?? []), todo]);
  }
  return children;
}
