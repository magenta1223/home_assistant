<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query';
import { IonButton, IonIcon, IonLabel, IonList, IonListHeader, IonSearchbar } from '@ionic/vue';
import { chevronBack } from 'ionicons/icons';
import LoadFailure from '../../layout/LoadFailure.vue';
import TodoBoard from './TodoBoard.vue';
import TodoBoardSkeleton from './TodoBoardSkeleton.vue';
import TodoListSkeleton from './TodoListSkeleton.vue';
import TodoTree from './TodoTree.vue';
import TodoViewButton from './TodoViewButton.vue';
import TodoDetailModal from './TodoDetailModal.vue';
import { failureMessage } from '../../format';
import { todoNotificationPath, useMarkOpenItemsRead } from '../../notifications/markOpenItemsRead';
import { confirmDestructive, notify } from '../../prompts';
import { membersQuery } from '../../queries';
import type { Access } from '../../api/access';
import { isOutsideHousehold } from '../../api/household';
import { isNotFound } from '../../api/http';
import {
  changeTodo, deleteTodo, findTodoTree, listTodos, nudgeTodo, type Todo, type TodoChange, type TodoSearch,
} from '../../api/todos';
import MemberFilterButton from '../schedule/MemberFilterButton.vue';
import NotificationOffer from '../schedule/NotificationOffer.vue';
import { accessOf } from '../schedule/accessChoice';
import { pathOf } from '../schedule/scheduleSide';
import { MISPLACED_ASSIGNEE } from './todoAccess';
import { showInLists, TODOS_KEY } from './todoEdit';
import type { TodoForm } from './todoForm';
import { childrenByParent, groupByDue, groupByStatus } from './todoGroups';
import { recurrenceOf, sameRecurrence } from './todoRepeat';
import { useTodoView } from './todoView';
import { BOARD_STATUSES, OPEN_STATUSES } from './todoOptions';

/**
 * 가족의 할 일을 보드나 마감일별로 보여 주거나, 그중 하나만 보여 준다. [active]일 때만 불러온다.
 */
const props = defineProps<{ active: boolean }>();

const TODO_PATH = pathOf('todos');

const route = useRoute();
const router = useRouter();
const queryClient = useQueryClient();
const chosenView = useTodoView();
/** 할 일을 보여 줄 담당자. 'me'는 사용자 자신, ''는 모두다. */
const assignee = ref('');
const title = ref('');
/**
 * The todo shown alone with its subtasks, from ?id= in the address; null shows the chosen view. It stays as it was
 * while the calendar or another tab is open.
 */
const focusedId = computed<string | null>((previous) => {
  if (route.path !== TODO_PATH) return previous ?? null;
  return typeof route.query.id === 'string' ? route.query.id : null;
});
/** What is on screen: the chosen view, or the focused todo in its place. */
const view = computed(() => focusedId.value ? 'focused' : chosenView.value);
/** The todos opened on the detail sheet, each from the subtasks of the one before; the sheet shows the last. */
const openedTodos = ref<Todo[]>([]);

const { data: members, error: membersError, refetch: reloadMembers } = useQuery({ ...membersQuery, enabled: () => props.active });

const search = computed<TodoSearch>(() => ({
  statuses: view.value === 'board' ? BOARD_STATUSES : OPEN_STATUSES,
  assignee: assignee.value,
  title: title.value.trim(),
  topLevelOnly: view.value === 'board',
}));

/**
 * The focused todo with its subtasks, or the todos the view and the filters ask for. What is shown stays, dimmed, until
 * they arrive, unless it was loaded for another view.
 */
const { data: shown, error, isPlaceholderData: outdated, refetch } = useQuery({
  queryKey: [...TODOS_KEY, view, focusedId, search] as const,
  queryFn: ({ signal }) => focusedId.value
    ? findTodoTree(focusedId.value, signal)
    : listTodos(search.value, signal),
  placeholderData: (previous, previousQuery) => previousQuery?.queryKey[TODOS_KEY.length] === view.value ? previous : undefined,
  enabled: () => props.active,
});

// A caller in no household is sent to join one.
watch(error, (failure) => {
  if (isOutsideHousehold(failure)) router.replace('/family');
});

/** Shows [id] alone with its subtasks; going back returns to where it was opened from. */
function focus(id: string) {
  router.push({ path: TODO_PATH, query: { id } });
}

/** Shows the chosen view in place of the focused todo, so going back does not open that todo again. */
function showAll() {
  router.replace(TODO_PATH);
}

/** The todos shown without the one they are under: the focused todo alone, when there is one. */
const roots = computed(() => {
  const ids = new Set(shown.value?.map((todo) => todo.id));
  return (shown.value ?? []).filter((todo) => !todo.parentId || !ids.has(todo.parentId));
});

/** The subtasks shown under each todo; the due view shows every todo on its own, by its own due day. */
const childrenOf = computed(() => childrenByParent(view.value === 'due' ? [] : shown.value ?? []));

const groups = computed(() => view.value === 'due' ? groupByDue(shown.value ?? []) : groupByStatus(roots.value));

/** The todo on the detail sheet, or null while it is closed. */
const editedTodo = computed(() => openedTodos.value.at(-1) ?? null);

/** Whether the focused todo is shown, or the notice that it can no longer be seen. */
const focusedAnswered = computed(() => (shown.value !== undefined && !outdated.value) || isNotFound(error.value));

/** The todos opened by themselves; a subtask listed under one of them is not. */
const openTodoIds = computed(() => [
  ...(focusedId.value && focusedAnswered.value ? [focusedId.value] : []),
  ...(editedTodo.value ? [editedTodo.value.id] : []),
]);
useMarkOpenItemsRead(() => props.active ? openTodoIds.value.map(todoNotificationPath) : []);

/** Only a top-level todo sets who may see it; a subtask follows its top-level todo. */
const topLevel = computed(() => !editedTodo.value?.parentId);

const heading = computed(() => topLevel.value ? '할 일' : '하위 할 일');

/** Leaves the todo on the sheet: back to the one it was opened from, or closing the sheet when there is none. */
function leaveTodo() {
  openedTodos.value.pop();
}

function closeSheet() {
  openedTodos.value = [];
}

/** Saves what the sheet holds, then leaves it. */
const { mutate: save, isPending: saving } = useMutation({
  mutationFn: (form: TodoForm) => saveChanges(editedTodo.value!, form),
  onSuccess: (changed) => {
    if (changed) showInLists(queryClient, changed);
    notify('저장했습니다.', 'success');
    leaveTodo();
  },
  onError: (failure) => notify(failureMessage(failure, {
    400: MISPLACED_ASSIGNEE,
    403: '공개 범위는 만든 사람이나 관리자만 바꿀 수 있습니다.',
    412: '다른 사람이 먼저 고쳤습니다. 다시 열어 확인하세요.',
  }), 'danger'),
  onSettled: reloadTodos,
});

function reloadTodos() {
  queryClient.invalidateQueries({ queryKey: TODOS_KEY });
}

/** The todo as saved, or nothing when the form changes nothing. */
async function saveChanges(todo: Todo, form: TodoForm): Promise<Todo | void> {
  const changes = changesOf(todo, form);
  if (changes.length > 0) return changeTodo(todo, changes);
}

/** The changes the form makes to [todo], in the order they are applied. */
function changesOf(todo: Todo, form: TodoForm): TodoChange[] {
  const changes: TodoChange[] = [];
  if (form.title !== todo.title) changes.push({ type: 'rename', title: form.title });
  if (form.description !== todo.description) changes.push({ type: 'describe', description: form.description });
  if (form.status !== todo.status) changes.push({ type: 'status', status: form.status });
  if (form.priority !== todo.priority) changes.push({ type: 'priority', priority: form.priority });
  if (form.assigneeId !== (todo.assigneeId ?? '')) {
    changes.push(form.assigneeId ? { type: 'assign', assigneeId: form.assigneeId } : { type: 'unassign' });
  }
  if (form.due !== (todo.due ?? '')) changes.push(form.due ? { type: 'reschedule', due: form.due } : { type: 'clear-due' });
  const recurrence = recurrenceOf(form.repeat, form.due);
  if (!sameRecurrence(todo.recurrence, recurrence)) {
    changes.push(recurrence ? { type: 'repeat', recurrence } : { type: 'stop-repeating' });
  }
  if (todo.access && !sameAccess(todo.access, accessOf(form))) changes.push({ type: 'access', access: accessOf(form) });
  return changes;
}

function sameAccess(before: Access, after: Access): boolean {
  return before.visibility === after.visibility &&
    [...before.allowedUserIds].sort().join() === [...after.allowedUserIds].sort().join();
}

/** Deletes a todo with every subtask under it, then leaves it. */
const { mutate: remove, isPending: removing } = useMutation({
  mutationFn: deleteTodo,
  onSuccess: (_, id) => {
    notify('삭제했습니다.', 'success');
    leaveTodo();
    if (focusedId.value === id) showAll();
  },
  onError: (failure) => notify(failureMessage(failure, { 403: '만든 사람이나 관리자만 삭제할 수 있습니다.' }), 'danger'),
  onSettled: reloadTodos,
});

/** Presses whoever is responsible for a todo to do it, leaving the sheet open. */
const { mutate: nudge, isPending: nudging } = useMutation({
  mutationFn: nudgeTodo,
  onSuccess: () => notify('재촉했습니다.', 'success'),
  onError: (failure) => {
    notify(failureMessage(failure, {
      404: '이 할 일을 볼 수 없습니다.',
      409: '지금은 재촉할 수 없는 할 일입니다. 다시 열어 확인하세요.',
      422: '상대가 알림을 켠 기기가 없어 보내지 못했습니다.',
      429: '방금 재촉했습니다. 5초 뒤에 다시 할 수 있습니다.',
    }), 'danger');
    reloadTodos();
  },
});

async function confirmRemoval() {
  const { id } = editedTodo.value!;
  if (await confirmDestructive('이 할 일과 그 아래 하위 할 일을 모두 삭제할까요?', '삭제')) remove(id);
}
</script>

<template>
  <div class="content" :class="{ filled: view === 'board' }">
    <notification-offer :active="active" />

    <ion-button v-if="focusedId" fill="clear" size="small" class="leave-focus" @click="showAll">
      <ion-icon slot="start" :icon="chevronBack" />전체로
    </ion-button>

    <div v-else class="list-controls">
      <ion-searchbar v-model="title" class="title-search" :debounce="300" placeholder="제목 검색" :maxlength="200" />
      <todo-view-button v-model="chosenView" />
      <member-filter-button v-model="assignee" heading="담당자" :members="members ?? []" />
    </div>

    <load-failure v-if="membersError" :message="failureMessage(membersError)" @retry="reloadMembers" />
    <load-failure v-else-if="error && !isOutsideHousehold(error)" :message="failureMessage(error, { 404: '이 할 일을 볼 수 없습니다.' })" @retry="refetch" />
    <template v-else-if="!shown || !members">
      <todo-board-skeleton v-if="view === 'board'" />
      <todo-list-skeleton v-else />
    </template>

    <todo-board
      v-if="view === 'board' && shown && members"
      :todos="shown"
      :members="members"
      :class="{ outdated }"
      @open="openedTodos = [$event]"
    />
    <transition-group v-else-if="shown && members" tag="div" name="todo-group" class="groups" :class="{ outdated }">
      <ion-list v-for="group in groups" :key="group.name" inset>
        <ion-list-header><ion-label>{{ group.name }} {{ group.todos.length }}</ion-label></ion-list-header>
        <todo-tree
          :todos="group.todos"
          :children-of="childrenOf"
          :members="members"
          :depth="0"
          @open="openedTodos = [$event]"
          @focus="focus"
        />
      </ion-list>
    </transition-group>
    <p v-if="view !== 'board' && shown && members && groups.length === 0" class="notice">할 일이 없습니다.</p>

    <todo-detail-modal
      :heading="heading"
      :todo="editedTodo"
      :top-level="topLevel"
      :opened-from-parent="openedTodos.length > 1"
      :members="members ?? []"
      :busy="saving || removing"
      :nudging="nudging"
      @save="save"
      @delete="confirmRemoval"
      @nudge="nudge(editedTodo!.id)"
      @open-subtask="openedTodos.push($event)"
      @back="leaveTodo"
      @close="closeSheet"
    />
  </div>
</template>

<style scoped>
/* The board takes the height left on the page, which scrolls only once its cards need more. */
.content.filled { display: flex; flex-direction: column; }
.content.filled > .board { flex: 1 0 auto; }
.leave-focus { margin: 0 8px; }
.list-controls { display: flex; align-items: center; gap: 8px; padding: 8px 16px 12px; }
.title-search { --background: var(--ion-item-background); --border-radius: 18px; flex: 1; min-width: 0; min-height: 36px; padding: 0; }
/* The icon and the text keep clear of the round end, further in than Ionic puts them in a box with small corners. */
.title-search :deep(.searchbar-search-icon) { inset-inline-start: 12px; }
.list-controls .title-search.searchbar-left-aligned :deep(.searchbar-input) { padding-inline-start: 38px; }
/* The last list scrolls clear of the floating add button, so the button never covers a todo. */
.groups:not(:empty) { margin-bottom: 88px; }
/* A list that comes first, or after another list, starts without its own margin, which Ionic and PageLayout drop only from
   lists that are not nested. */
.groups:first-child > :first-child, .list-inset + .groups > :first-child { margin-top: 0; }
.groups { position: relative; transition: opacity .18s ease; }
.outdated { opacity: .5; }
/* A group fades in and out as a filter shows or hides all of its todos. One that leaves gives up its room at once,
   so the others glide to their places instead of jumping when it is gone. */
.todo-group-move, .todo-group-enter-active, .todo-group-leave-active { transition: opacity .2s ease, transform .2s ease; }
.todo-group-enter-from, .todo-group-leave-to { opacity: 0; transform: translateY(8px); }
.todo-group-leave-active { position: absolute; left: 0; right: 0; }
</style>
