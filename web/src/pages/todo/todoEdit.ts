import { useMutation, useMutationState, useQueryClient, type QueryClient } from '@tanstack/vue-query';
import { changeTodo, type Todo, type TodoChange, type TodoStatus } from '../../api/todos';
import { failureMessage } from '../../format';
import { notify } from '../../prompts';

/** What the key of every todo list starts with; each list is cached as the todos the server answered. */
export const TODOS_KEY = ['todos'];
const EDIT_KEY = ['editTodo'];

/** What one tap in a list changes of a todo. */
export type TodoEdit = { status: TodoStatus } | { due?: string };

const STATUS_MESSAGES: Record<TodoStatus, string> = {
  TODO: '할 일로 바꿨습니다.',
  IN_PROGRESS: '진행 중으로 바꿨습니다.',
  DONE: '완료했습니다.',
  CANCELED: '취소로 바꿨습니다.',
};

/**
 * Changes a todo from a list with one tap. The lists show the change at once and go back when it is not saved; the toast
 * of a saved one offers to undo it. [isEditing] tells whether a change to a todo is still being saved.
 */
export function useTodoEdit() {
  const queryClient = useQueryClient();

  const { mutate } = useMutation({
    mutationKey: EDIT_KEY,
    mutationFn: ({ todo, edit }: { todo: Todo; edit: TodoEdit }) => changeTodo(todo, [changeOf(edit)]),
    onMutate: async ({ todo, edit }) => {
      await queryClient.cancelQueries({ queryKey: TODOS_KEY });
      showInLists(queryClient, { ...todo, ...edit });
    },
    onSuccess: (saved, { todo, edit }) => {
      showInLists(queryClient, saved);
      notify(messageOf(edit), 'success', () => mutate({ todo: saved, edit: undoOf(todo, edit) }));
    },
    onError: (failure, { todo }) => {
      showInLists(queryClient, todo);
      notify(failureMessage(failure, { 412: '다른 사람이 먼저 고쳤습니다. 바뀐 내용을 확인하고 다시 시도하세요.' }), 'danger');
    },
    onSettled: () => {
      // Lists loaded while another change is being saved would show its todo as it was, so the last change reloads them.
      if (queryClient.isMutating({ mutationKey: EDIT_KEY }) === 1) queryClient.invalidateQueries({ queryKey: TODOS_KEY });
    },
  });

  const editedIds = useMutationState({
    filters: { mutationKey: EDIT_KEY, status: 'pending' },
    select: (mutation) => (mutation.state.variables as { todo: Todo }).todo.id,
  });

  return {
    editTodo: (todo: Todo, edit: TodoEdit) => mutate({ todo, edit }),
    isEditing: (todo: Todo) => editedIds.value.includes(todo.id),
  };
}

/**
 * Reads the todo lists again after someone changed a todo. While an edit is being saved they are left alone, since they
 * would show it undone; the edit reads them again once it is saved.
 */
export function reloadTodos(queryClient: QueryClient) {
  if (queryClient.isMutating({ mutationKey: EDIT_KEY }) === 0) queryClient.invalidateQueries({ queryKey: TODOS_KEY });
}

/** Puts [changed] in every list that holds the todo, so opening it again before they reload edits its latest version. */
export function showInLists(queryClient: QueryClient, changed: Todo) {
  queryClient.setQueriesData<Todo[]>(
    { queryKey: TODOS_KEY },
    (todos) => todos?.map((todo) => todo.id === changed.id ? changed : todo),
  );
}

function changeOf(edit: TodoEdit): TodoChange {
  if ('status' in edit) return { type: 'status', status: edit.status };
  return edit.due ? { type: 'reschedule', due: edit.due } : { type: 'clear-due' };
}

function undoOf(before: Todo, edit: TodoEdit): TodoEdit {
  return 'status' in edit ? { status: before.status } : { due: before.due };
}

function messageOf(edit: TodoEdit): string {
  if ('status' in edit) return STATUS_MESSAGES[edit.status];
  return edit.due ? `마감일을 바꿨습니다: ${edit.due}` : '마감일을 지웠습니다.';
}
