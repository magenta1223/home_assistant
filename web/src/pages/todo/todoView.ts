import { ref, watch } from 'vue';

const LAST_VIEW = 'todo-last-view';

/** The ways the todo page shows todos, in the order the user switches between them. */
export const VIEWS = [
  { value: 'board', name: '보드' },
  { value: 'due', name: '마감' },
] as const;

export type TodoView = (typeof VIEWS)[number]['value'];

/** The view chosen on the todo page, starting from the last one chosen on this device, or the board. */
export function useTodoView() {
  const last = VIEWS.find((option) => option.value === localStorage.getItem(LAST_VIEW));
  const view = ref<TodoView>(last?.value ?? 'board');
  watch(view, (chosen) => localStorage.setItem(LAST_VIEW, chosen));
  return view;
}
