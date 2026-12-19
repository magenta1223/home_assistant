<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import {
  IonButton, IonFab, IonFabButton, IonIcon, IonItem, IonLabel, IonList, IonListHeader, IonNote, IonSpinner, alertController,
  onIonViewWillEnter,
} from '@ionic/vue';
import { add, chevronBack } from 'ionicons/icons';
import PageLayout from '../../layout/PageLayout.vue';
import PageStatus from '../../layout/PageStatus.vue';
import TodoTree from './TodoTree.vue';
import TodoFilterButton from './TodoFilterButton.vue';
import TodoDetailModal, { type TodoForm } from './TodoDetailModal.vue';
import { failureMessage } from '../../format';
import { isOutsideHousehold, listMembers, type HouseholdMember } from '../../api/household';
import { askNotificationPermission, isPushEnabled, subscribeToPush } from '../../api/push';
import {
  changeTodo, changeTodoAccess, createTodo, deleteTodo, findTodoTree, listTodos, type Todo, type TodoAccess, type TodoChange, type TodoVisibility,
} from '../../api/todos';
import { OPEN_STATUSES, STATUSES } from './todoOptions';

/** What the detail sheet saves: an existing todo, or a new one under a parent or at the top (parentId null). */
type Editing = { todo: Todo } | { parentId: string | null };

const MISPLACED_ASSIGNEE = '담당자는 이 할 일을 볼 수 있는 구성원이어야 하고, 선택한 구성원에는 나를 포함해야 합니다.';

const route = useRoute();
const router = useRouter();
const members = ref<HouseholdMember[]>([]);
const whose = ref<'all' | 'mine'>('all');
const includeClosed = ref(false);
/** The todo a notification opened the page at, shown alone with its subtasks; from ?id= in the address. */
const focusedId = ref<string | null>(null);
const tops = ref<Todo[]>([]);
const all = ref<Todo[]>([]);
const loaded = ref(false);
const pushOffered = ref(false);
/** The step turning on notifications waits on, shown on its row so a stuck step can be told apart. */
const PUSH_STEPS = {
  asking: '알림 허용을 기다리는 중… 창이 뜨지 않으면 주소창 옆 사이트 설정에서 알림을 허용하세요.',
  subscribing: '알림 받을 준비를 하는 중…',
};
const pushStep = ref<keyof typeof PUSH_STEPS | null>(null);
const editing = ref<Editing | null>(null);
const saving = ref(false);
const status = ref<{ message: string; tone?: 'error' | 'success' }>({ message: '' });

onIonViewWillEnter(async () => {
  focusedId.value = typeof route.query.id === 'string' ? route.query.id : null;
  try {
    members.value = await listMembers();
    await loadTodos();
    pushOffered.value = !await isPushEnabled();
  } catch (error) {
    showFailure(error);
  }
});
watch([whose, includeClosed], () => {
  focusedId.value = null;
  loadTodos();
});

/**
 * Loads the focused todo with its subtasks, or the todos the filters ask for. A todo whose parent is not listed shows at
 * the top, so a filtered-out parent hides none of its subtasks. A caller in no household is sent to join one.
 */
async function loadTodos() {
  try {
    if (focusedId.value) {
      const tree = await findTodoTree(focusedId.value);
      tops.value = tree.slice(0, 1);
      all.value = tree;
    } else {
      const mineOnly = whose.value === 'mine';
      const todos = await listTodos(includeClosed.value ? STATUSES.map((option) => option.value) : OPEN_STATUSES, mineOnly);
      const ids = new Set(todos.map((todo) => todo.id));
      tops.value = mineOnly ? todos : todos.filter((todo) => !todo.parentId || !ids.has(todo.parentId));
      all.value = mineOnly ? [] : todos;
    }
    loaded.value = true;
  } catch (error) {
    if (isOutsideHousehold(error)) await router.replace('/family');
    else showFailure(error, { 404: '이 할 일을 볼 수 없습니다.' });
  }
}

const childrenOf = computed(() => {
  const children = new Map<string, Todo[]>();
  for (const todo of all.value) {
    if (todo.parentId) children.set(todo.parentId, [...(children.get(todo.parentId) ?? []), todo]);
  }
  return children;
});

const groups = computed(() => STATUSES
  .map((option) => ({ ...option, todos: tops.value.filter((todo) => todo.status === option.value) }))
  .filter((group) => group.todos.length > 0));

function focus(id: string | null) {
  focusedId.value = id;
  loadTodos();
}

const editedTodo = computed(() => editing.value && 'todo' in editing.value ? editing.value.todo : null);

const heading = computed(() => {
  if (!editing.value) return '';
  if ('todo' in editing.value) return '할 일';
  return editing.value.parentId ? '하위 할 일 추가' : '새 할 일';
});

/** Only a top-level todo sets who may see it; a subtask follows its top-level todo. */
const topLevel = computed(() => editing.value !== null &&
  ('todo' in editing.value ? editing.value.todo.access !== null : editing.value.parentId === null));

async function save(form: TodoForm) {
  saving.value = true;
  try {
    const edited = editing.value!;
    if ('todo' in edited) await saveChanges(edited.todo, form);
    else await createTodo(fieldsOf(form), edited.parentId ? { parentId: edited.parentId } : { access: accessOf(form) });
    status.value = { message: 'todo' in edited ? '저장했습니다.' : '추가했습니다.', tone: 'success' };
    editing.value = null;
    await loadTodos();
  } catch (error) {
    showFailure(error, {
      400: MISPLACED_ASSIGNEE,
      403: '공개 범위는 만든 사람이나 관리자만 바꿀 수 있습니다.',
      409: '다른 사람이 먼저 고쳤습니다. 다시 열어 확인하세요.',
    });
  } finally {
    saving.value = false;
  }
}

async function saveChanges(todo: Todo, form: TodoForm) {
  const changes = changesOf(todo, form);
  if (changes.length > 0) await changeTodo(todo.id, changes);
  if (todo.access && !sameAccess(todo.access, accessOf(form))) await changeTodoAccess(todo.id, accessOf(form));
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
  return changes;
}

function fieldsOf(form: TodoForm) {
  return {
    title: form.title,
    description: form.description,
    priority: form.priority,
    assigneeId: form.assigneeId || null,
    due: form.due || null,
  };
}

/** Who may see a top-level todo; saving a top-level todo needs its visibility chosen, so it is set here. */
function accessOf(form: TodoForm): TodoAccess {
  const visibility = form.visibility as TodoVisibility;
  return { visibility, allowedUserIds: visibility === 'RESTRICTED' ? form.allowedUserIds : [] };
}

function sameAccess(before: TodoAccess, after: TodoAccess): boolean {
  return before.visibility === after.visibility &&
    [...before.allowedUserIds].sort().join() === [...after.allowedUserIds].sort().join();
}

/** Asks first, then deletes the todo being edited with every subtask under it. */
async function remove() {
  const todo = editedTodo.value!;
  const alert = await alertController.create({
    header: '이 할 일과 그 아래 하위 할 일을 모두 삭제할까요?',
    buttons: [{ text: '취소', role: 'cancel' }, { text: '삭제', role: 'destructive' }],
  });
  await alert.present();
  if ((await alert.onDidDismiss()).role !== 'destructive') return;
  try {
    await deleteTodo(todo.id);
    editing.value = null;
    if (focusedId.value === todo.id) focusedId.value = null;
    status.value = { message: '삭제했습니다.', tone: 'success' };
    await loadTodos();
  } catch (error) {
    showFailure(error, { 403: '만든 사람이나 관리자만 삭제할 수 있습니다.' });
  }
}

async function reportPushDiagnostic(stage: string) {
  const state = await navigator.permissions?.query({ name: 'notifications' }).then((s) => s.state, (e) => `err:${e}`);
  const values = new URLSearchParams({
    stage,
    permission: 'Notification' in window ? Notification.permission : 'none',
    state: String(state),
    standalone: String(matchMedia('(display-mode: standalone)').matches),
    activation: String(navigator.userActivation?.isActive),
    visible: document.visibilityState,
    top: String(window.top === window),
    ua: navigator.userAgent,
  });
  fetch(`/api/push/diagnostic/${encodeURIComponent(values.toString())}`).catch(() => undefined);
}

async function turnOnPush() {
  try {
    pushStep.value = 'asking';
    reportPushDiagnostic('tap');
    setTimeout(() => reportPushDiagnostic('after5s'), 5000);
    await askNotificationPermission();
    pushStep.value = 'subscribing';
    await subscribeToPush();
    pushOffered.value = false;
    status.value = { message: '이 기기에서 알림을 받습니다.', tone: 'success' };
  } catch (error) {
    status.value = { message: (error as Error).message, tone: 'error' };
  } finally {
    pushStep.value = null;
  }
}

function showFailure(error: unknown, byStatus: Record<number, string> = {}) {
  status.value = { message: failureMessage(error, byStatus), tone: 'error' };
}
</script>

<template>
  <page-layout title="할 일">
    <template #actions>
      <todo-filter-button v-model:whose="whose" v-model:include-closed="includeClosed" />
    </template>
    <page-status :message="status.message" :tone="status.tone" />

    <ion-list v-if="pushOffered" inset>
      <ion-list-header><ion-label>알림</ion-label></ion-list-header>
      <ion-item lines="none">
        <ion-note class="ion-text-wrap">할 일이 맡겨지거나 마감일이 되면 이 기기로 알려 줍니다. iPhone은 홈 화면에 추가한 앱에서 켜세요.</ion-note>
      </ion-item>
      <ion-item button :disabled="pushStep !== null" @click="turnOnPush">
        <ion-label color="primary" class="ion-text-wrap">{{ pushStep ? PUSH_STEPS[pushStep] : '이 기기에서 알림 받기' }}</ion-label>
        <ion-spinner v-if="pushStep" slot="end" />
      </ion-item>
    </ion-list>

    <ion-button v-if="focusedId" fill="clear" size="small" class="leave-focus" @click="focus(null)">
      <ion-icon slot="start" :icon="chevronBack" />전체로
    </ion-button>

    <transition-group name="todo-group">
      <ion-list v-for="group in groups" :key="group.value" inset>
        <ion-list-header><ion-label>{{ group.name }} {{ group.todos.length }}</ion-label></ion-list-header>
        <todo-tree
          :todos="group.todos"
          :children-of="childrenOf"
          :members="members"
          :depth="0"
          @open="editing = { todo: $event }"
          @focus="focus"
        />
      </ion-list>
    </transition-group>
    <p v-if="loaded && groups.length === 0" class="empty">할 일이 없습니다.</p>

    <ion-fab slot="fixed" vertical="bottom" horizontal="end">
      <ion-fab-button aria-label="새 할 일" @click="editing = { parentId: null }">
        <ion-icon :icon="add" />
      </ion-fab-button>
    </ion-fab>

    <todo-detail-modal
      :open="editing !== null"
      :heading="heading"
      :todo="editedTodo"
      :top-level="topLevel"
      :members="members"
      :saving="saving"
      @save="save"
      @delete="remove"
      @add-subtask="editing = { parentId: editedTodo!.id }"
      @close="editing = null"
    />
  </page-layout>
</template>

<style scoped>
.leave-focus { margin: 0 8px; }
/* The last list scrolls clear of the floating add button, so the button never covers a todo. */
ion-list:last-of-type { margin-bottom: 88px; }
/* A status group fades in and out as a filter shows or hides all of its todos. */
.todo-group-enter-active, .todo-group-leave-active { transition: opacity .2s ease, transform .2s ease; }
.todo-group-enter-from, .todo-group-leave-to { opacity: 0; transform: translateY(8px); }
.empty {
  margin: 24px 20px;
  color: var(--ion-color-medium);
  text-align: center;
}
</style>
