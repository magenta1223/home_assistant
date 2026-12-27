<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { queryOptions, useMutation, useQuery, useQueryClient } from '@tanstack/vue-query';
import {
  IonButton, IonFab, IonFabButton, IonIcon, IonItem, IonLabel, IonList, IonListHeader, IonNote, IonSearchbar,
  IonSegment, IonSegmentButton, IonSpinner,
} from '@ionic/vue';
import { add, chevronBack } from 'ionicons/icons';
import ListSkeleton from '../../layout/ListSkeleton.vue';
import ActionFailure from '../../layout/ActionFailure.vue';
import LoadFailure from '../../layout/LoadFailure.vue';
import PageLayout from '../../layout/PageLayout.vue';
import TodoBoard from './TodoBoard.vue';
import TodoTree from './TodoTree.vue';
import TodoFilterButton from './TodoFilterButton.vue';
import QuickAddModal from './QuickAddModal.vue';
import TodoDetailModal, { type TodoForm } from './TodoDetailModal.vue';
import { failureMessage } from '../../format';
import { confirmDestructive, notify } from '../../prompts';
import { membersQuery } from '../../queries';
import { useViewActive } from '../../viewActive';
import { isOutsideHousehold } from '../../api/household';
import { askNotificationPermission, isPushEnabled, resendPushSubscription, subscribeToPush } from '../../api/push';
import {
  changeTodo, deleteTodo, findTodoTree, listTodos, type Todo, type TodoAccess, type TodoChange, type TodoSearch,
} from '../../api/todos';
import { accessOf, createTopLevelTodo, MISPLACED_ASSIGNEE, type TodoDraft } from './todoAccess';
import { showInLists, TODOS_KEY } from './todoEdit';
import { childrenByParent, groupByDue, groupByStatus } from './todoGroups';
import { recurrenceOf, sameRecurrence } from './todoRepeat';
import { useTodoView, VIEWS } from './todoView';
import { BOARD_STATUSES, OPEN_STATUSES, STATUSES } from './todoOptions';

const pushQuery = queryOptions({ queryKey: ['pushEnabled'], queryFn: isPushEnabled });
const TODO_PATH = '/todo';

const route = useRoute();
const router = useRouter();
const queryClient = useQueryClient();
const active = useViewActive();
const chosenView = useTodoView();
/** The member whose todos are shown, 'me' for the user; '' for everyone's. */
const assignee = ref('');
const title = ref('');
const includeClosed = ref(false);
/**
 * The todo shown alone with its subtasks, from ?id= in the address; null shows the whole list. Ionic keeps this page while
 * another tab is open, so it stays as it was until the address is this page's again.
 */
const focusedId = computed<string | null>((previous) => {
  if (route.path !== TODO_PATH) return previous ?? null;
  return typeof route.query.id === 'string' ? route.query.id : null;
});
/** The view on screen: the chosen one, except that a focused todo shows as a list. */
const view = computed(() => focusedId.value ? 'list' : chosenView.value);
/** The step turning on notifications waits on, shown on its row so a stuck step can be told apart. */
const PUSH_STEPS = {
  asking: '알림 허용을 기다리는 중… 창이 뜨지 않으면 브라우저 설정의 사이트 알림에서 이 사이트를 허용하세요.',
  subscribing: '알림 받을 준비를 하는 중…',
};
const pushStep = ref<keyof typeof PUSH_STEPS | null>(null);
const pushFailure = ref('');
const quickAdding = ref(false);
/** The new top-level todo the detail sheet goes on with, or null while it holds none. */
const draft = ref<TodoDraft | null>(null);
/** The todos opened on the detail sheet, each from the subtasks of the one before; the sheet shows the last. */
const openedTodos = ref<Todo[]>([]);

watch([assignee, includeClosed], () => {
  if (focusedId.value) showAll();
});

const { data: members, error: membersError, refetch: reloadMembers } = useQuery({ ...membersQuery, enabled: active });
const { data: receivesPush } = useQuery({ ...pushQuery, enabled: active });
onMounted(resendPushSubscription);

/** Only the list offers closed todos: the due view is about open ones, and the board has a column of finished ones. */
const offersClosed = computed(() => view.value === 'list');
const showsClosed = computed(() => offersClosed.value && includeClosed.value);
const filtering = computed(() => assignee.value !== '' || showsClosed.value);

const search = computed<TodoSearch>(() => ({
  statuses: statusesShown(),
  assignee: assignee.value,
  title: title.value.trim(),
  topLevelOnly: view.value === 'board',
}));

function statusesShown() {
  if (view.value === 'board') return BOARD_STATUSES;
  return showsClosed.value ? STATUSES.map((option) => option.value) : OPEN_STATUSES;
}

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
  enabled: active,
});

// A caller in no household is sent to join one.
watch(error, (failure) => {
  if (isOutsideHousehold(failure)) router.replace('/family');
});

/** Shows [id] alone with its subtasks; going back returns to the list it was opened from. */
function focus(id: string) {
  router.push({ path: TODO_PATH, query: { id } });
}

/** Shows the whole list in place of the focused todo, so going back does not open that todo again. */
function showAll() {
  router.replace(TODO_PATH);
}

/** A todo whose parent is not listed shows at the top, so a filtered-out parent hides none of its subtasks. */
const tops = computed(() => {
  const ids = new Set(shown.value?.map((todo) => todo.id));
  return (shown.value ?? []).filter((todo) => !todo.parentId || !ids.has(todo.parentId));
});

/** The subtasks shown under each todo; the due view shows every todo on its own, by its own due day. */
const childrenOf = computed(() => childrenByParent(view.value === 'due' ? [] : shown.value ?? []));

const groups = computed(() => view.value === 'due' ? groupByDue(shown.value ?? []) : groupByStatus(tops.value));

/** The todo on the detail sheet, or null while it holds a new one. */
const editedTodo = computed(() => openedTodos.value.at(-1) ?? null);

/** Only a top-level todo sets who may see it; a subtask follows its top-level todo. */
const topLevel = computed(() => editedTodo.value === null || !!editedTodo.value.access);

const heading = computed(() => {
  if (!editedTodo.value) return '새 할 일';
  return topLevel.value ? '할 일' : '하위 할 일';
});

/** Goes on with what was typed in the quick-add sheet in the detail sheet, where the rest can be filled in. */
function continueInDetail(typed: TodoDraft) {
  quickAdding.value = false;
  draft.value = typed;
}

/** Leaves the todo on the sheet: back to the one it was opened from, or closing the sheet when there is none. */
function leaveTodo() {
  openedTodos.value.pop();
  draft.value = null;
}

function closeSheet() {
  openedTodos.value = [];
  draft.value = null;
}

/** Saves what the sheet holds, then leaves it. */
const { mutate: save, isPending: saving } = useMutation({
  mutationFn: submitForm,
  onSuccess: (changed) => {
    if (changed) showInLists(queryClient, changed);
    notify(editedTodo.value ? '저장했습니다.' : '추가했습니다.', 'success');
    leaveTodo();
  },
  onError: (failure) => notify(failureMessage(failure, {
    400: MISPLACED_ASSIGNEE,
    403: '공개 범위는 만든 사람이나 관리자만 바꿀 수 있습니다.',
    412: '다른 사람이 먼저 고쳤습니다. 다시 열어 확인하세요.',
  }), 'danger'),
  onSettled: reloadTodos,
});

/** The changed todo when the sheet edited one, or nothing when it added one or changed nothing. */
async function submitForm(form: TodoForm): Promise<Todo | void> {
  if (editedTodo.value) return saveChanges(editedTodo.value, form);
  await createTopLevelTodo(fieldsOf(form), form);
}

function reloadTodos() {
  queryClient.invalidateQueries({ queryKey: TODOS_KEY });
}

async function saveChanges(todo: Todo, form: TodoForm) {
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

function fieldsOf(form: TodoForm) {
  return {
    title: form.title,
    description: form.description,
    priority: form.priority,
    assigneeId: form.assigneeId || null,
    due: form.due || null,
    recurrence: recurrenceOf(form.repeat, form.due),
  };
}

function sameAccess(before: TodoAccess, after: TodoAccess): boolean {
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

async function confirmRemoval() {
  const { id } = editedTodo.value!;
  if (await confirmDestructive('이 할 일과 그 아래 하위 할 일을 모두 삭제할까요?', '삭제')) remove(id);
}

async function turnOnPush() {
  pushFailure.value = '';
  try {
    pushStep.value = 'asking';
    await askNotificationPermission();
    pushStep.value = 'subscribing';
    await subscribeToPush();
    queryClient.setQueryData(pushQuery.queryKey, true);
    notify('이 기기에서 알림을 받습니다.', 'success');
  } catch (failure) {
    pushFailure.value = (failure as Error).message;
  } finally {
    pushStep.value = null;
  }
}
</script>

<template>
  <page-layout title="할 일">
    <template #actions>
      <todo-filter-button v-model:assignee="assignee" v-model:include-closed="includeClosed" :members="members ?? []" :offers-closed="offersClosed" :filtering="filtering" />
    </template>

    <div class="content" :class="{ filled: view === 'board' }">
      <ion-list v-if="receivesPush === false" inset>
        <ion-list-header><ion-label>알림</ion-label></ion-list-header>
        <ion-item lines="none">
          <ion-note class="ion-text-wrap">할 일이 맡겨지거나 완료됐을 때, 마감일과 그다음 날에 이 기기로 알려 줍니다. iPhone은 홈 화면에 추가한 앱에서, Android는 Chrome에서 켜세요.</ion-note>
        </ion-item>
        <ion-item button :disabled="pushStep !== null" @click="turnOnPush">
          <ion-label color="primary" class="ion-text-wrap">{{ pushStep ? PUSH_STEPS[pushStep] : '이 기기에서 알림 받기' }}</ion-label>
          <ion-spinner v-if="pushStep" slot="end" />
        </ion-item>
      </ion-list>
      <action-failure :message="pushFailure" />

      <ion-button v-if="focusedId" fill="clear" size="small" class="leave-focus" @click="showAll">
        <ion-icon slot="start" :icon="chevronBack" />전체로
      </ion-button>

      <template v-else>
        <ion-segment v-model="chosenView" class="views">
          <ion-segment-button v-for="option in VIEWS" :key="option.value" :value="option.value">
            <ion-label>{{ option.name }}</ion-label>
          </ion-segment-button>
        </ion-segment>
        <ion-searchbar v-model="title" class="title-search" :debounce="300" placeholder="제목 검색" :maxlength="200" />
      </template>

      <load-failure v-if="membersError" :message="failureMessage(membersError)" @retry="reloadMembers" />
      <load-failure v-else-if="error && !isOutsideHousehold(error)" :message="failureMessage(error, { 404: '이 할 일을 볼 수 없습니다.' })" @retry="refetch" />
      <list-skeleton v-else-if="!shown || !members" :rows="5" />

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
    </div>

    <ion-fab slot="fixed" vertical="bottom" horizontal="end">
      <ion-fab-button aria-label="새 할 일" :disabled="!members" @click="quickAdding = true">
        <ion-icon :icon="add" />
      </ion-fab-button>
    </ion-fab>

    <quick-add-modal
      :open="quickAdding"
      :members="members ?? []"
      @detail="continueInDetail"
      @close="quickAdding = false"
    />
    <todo-detail-modal
      :open="editedTodo !== null || draft !== null"
      :heading="heading"
      :todo="editedTodo"
      :draft="draft"
      :top-level="topLevel"
      :opened-from-parent="openedTodos.length > 1"
      :members="members ?? []"
      :busy="saving || removing"
      @save="save"
      @delete="confirmRemoval"
      @open-subtask="openedTodos.push($event)"
      @back="leaveTodo"
      @close="closeSheet"
    />
  </page-layout>
</template>

<style scoped>
/* The board takes the height left on the page, which scrolls only once its cards need more. */
.content.filled { display: flex; flex-direction: column; min-height: 100%; }
.content.filled > .board { flex: 1 0 auto; }
.leave-focus { margin: 0 8px; }
.views { width: auto; margin: 0 16px; }
.title-search { padding: 8px 16px 16px; }
/* The last list scrolls clear of the floating add button, so the button never covers a todo. */
.groups:not(:empty) { margin-bottom: 88px; }
/* A list that comes first, or after another list, starts without its own margin, which Ionic and PageLayout drop only from
   lists that are not nested. */
.content > .list-inset:first-child, .groups:first-child > :first-child, .list-inset + .groups > :first-child { margin-top: 0; }
.groups { position: relative; transition: opacity .18s ease; }
.outdated { opacity: .5; }
/* A status group fades in and out as a filter shows or hides all of its todos. One that leaves gives up its room at once,
   so the others glide to their places instead of jumping when it is gone. */
.todo-group-move, .todo-group-enter-active, .todo-group-leave-active { transition: opacity .2s ease, transform .2s ease; }
.todo-group-enter-from, .todo-group-leave-to { opacity: 0; transform: translateY(8px); }
.todo-group-leave-active { position: absolute; left: 0; right: 0; }
</style>
