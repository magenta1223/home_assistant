import { ref, watch } from 'vue';

const LAST_VIEW = 'todo-last-view';

/** The ways the todo page shows todos, in the order the user switches between them. */
export const VIEWS = [
  { value: 'list', name: '상태 목록' },
  { value: 'due', name: '마감' },
  { value: 'board', name: '보드' },
] as const;

export type TodoView = (typeof VIEWS)[number]['value'];

/** The view chosen on the todo page, starting from the last one chosen on this device. */
export function useTodoView() {
  const view = ref<TodoView>(localStorage.getItem(LAST_VIEW) as TodoView | null ?? 'list');
  watch(view, (chosen) => localStorage.setItem(LAST_VIEW, chosen));
  return view;
}
