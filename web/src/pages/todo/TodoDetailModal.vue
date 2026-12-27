<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import {
  IonButton, IonButtons, IonContent, IonHeader, IonIcon, IonInput, IonItem, IonLabel, IonList, IonModal, IonNote, IonSelect,
  IonSelectOption, IonTextarea, IonTitle, IonToolbar,
} from '@ionic/vue';
import { chevronBack } from 'ionicons/icons';
import TodoAccessFields from './TodoAccessFields.vue';
import TodoRepeatFields from './TodoRepeatFields.vue';
import TodoSubtasks from './TodoSubtasks.vue';
import type { Todo, TodoPriority, TodoStatus } from '../../api/todos';
import type { HouseholdMember } from '../../api/household';
import { confirmDiscard } from '../../prompts';
import { isAccessChosen, type AccessChoice, type TodoDraft } from './todoAccess';
import { PRIORITIES, STATUSES } from './todoOptions';
import { isValidRecurrence, NOT_REPEATING, recurrenceOf, repeatChoiceOf, type RepeatChoice } from './todoRepeat';

/** What the form holds: '' for no assignee or no due date. */
export interface TodoForm extends AccessChoice {
  title: string;
  description: string;
  status: TodoStatus;
  priority: TodoPriority;
  assigneeId: string;
  due: string;
  repeat: RepeatChoice;
}

/**
 * The detail sheet of one todo. [todo] is the one being changed, or null for a new one, which starts from [draft] when
 * there is one; [topLevel] says whether the todo sets who may see it and how it repeats, which only a top-level todo does. It
 * lists the todo's subtasks, each opened in its place with openSubtask; [openedFromParent] offers the way back. Emits the filled form
 * on save.
 */
const props = defineProps<{
  open: boolean;
  heading: string;
  todo: Todo | null;
  draft: TodoDraft | null;
  topLevel: boolean;
  openedFromParent: boolean;
  members: HouseholdMember[];
  /** A save or a delete is running. */
  busy: boolean;
}>();

const emit = defineEmits<{ save: [form: TodoForm]; delete: []; openSubtask: [todo: Todo]; back: []; close: [] }>();

const modal = ref<InstanceType<typeof IonModal> | null>(null);
const content = ref<InstanceType<typeof IonContent> | null>(null);
const form = reactive<TodoForm>(emptyForm());

watch(() => [props.open, props.todo] as const, ([open]) => {
  if (!open) return;
  Object.assign(form, untouchedForm());
  // A title carried over from quick add is the user's own typing, so closing the sheet asks before dropping it.
  if (props.draft) form.title = props.draft.title;
  content.value?.$el.scrollToTop();
});

/** The form before the user typed anything: what is stored of the todo, or empty but for the access a draft came with. */
function untouchedForm(): TodoForm {
  return props.todo ? formOf(props.todo) : { ...emptyForm(), ...props.draft, title: '' };
}

async function mayDiscard(): Promise<boolean> {
  const edited = JSON.stringify(form) !== JSON.stringify(untouchedForm());
  return !edited || await confirmDiscard();
}

/**
 * The user closing the sheet, by its button or the backdrop, is refused while a save or a delete runs, and asked first when
 * there are unsaved edits; the page closing it after a save has no role.
 */
async function canDismiss(_: unknown, role?: string): Promise<boolean> {
  return role === undefined || (!props.busy && await mayDiscard());
}

async function openSubtask(subtask: Todo) {
  if (await mayDiscard()) emit('openSubtask', subtask);
}

async function goBack() {
  if (await mayDiscard()) emit('back');
}

/**
 * Saving needs a title and, for a top-level todo, who may see it, with at least one member when it is restricted. How it
 * repeats must be complete.
 */
const saveable = computed(() => {
  const recurrence = recurrenceOf(form.repeat, form.due);
  return form.title.trim() !== '' && (!props.topLevel || isAccessChosen(form)) && (!recurrence || isValidRecurrence(recurrence));
});

function emptyForm(): TodoForm {
  return {
    title: '',
    description: '',
    status: 'TODO',
    priority: 'NONE',
    assigneeId: '',
    due: '',
    repeat: NOT_REPEATING,
    visibility: '',
    allowedUserIds: [],
  };
}

function formOf(todo: Todo): TodoForm {
  return {
    title: todo.title,
    description: todo.description,
    status: todo.status,
    priority: todo.priority,
    assigneeId: todo.assigneeId ?? '',
    due: todo.due ?? '',
    repeat: todo.recurrence ? repeatChoiceOf(todo.recurrence) : NOT_REPEATING,
    visibility: todo.access?.visibility ?? '',
    allowedUserIds: [...(todo.access?.allowedUserIds ?? [])].sort(),
  };
}
</script>

<template>
  <ion-modal ref="modal" :is-open="open" :can-dismiss="canDismiss" @did-dismiss="emit('close')">
    <ion-header>
      <ion-toolbar>
        <ion-buttons slot="start">
          <ion-button v-if="openedFromParent" :disabled="busy" @click="goBack"><ion-icon slot="start" :icon="chevronBack" />상위</ion-button>
          <ion-button v-else @click="modal?.$el.dismiss(undefined, 'cancel')">닫기</ion-button>
        </ion-buttons>
        <ion-title>{{ heading }}</ion-title>
        <ion-buttons slot="end">
          <ion-button strong :disabled="!saveable || busy" @click="emit('save', { ...form, allowedUserIds: [...form.allowedUserIds] })">저장</ion-button>
        </ion-buttons>
      </ion-toolbar>
    </ion-header>
    <ion-content ref="content" class="ion-padding-vertical">
      <ion-list inset>
        <ion-item>
          <ion-input v-model="form.title" label="제목 (필수)" label-placement="stacked" :maxlength="200" />
        </ion-item>
        <ion-item>
          <ion-textarea v-model="form.description" label="설명" label-placement="stacked" :maxlength="4000" auto-grow />
        </ion-item>
      </ion-list>

      <ion-list inset>
        <ion-item v-if="todo">
          <ion-select v-model="form.status" label="상태" interface="popover">
            <ion-select-option v-for="option in STATUSES" :key="option.value" :value="option.value">{{ option.name }}</ion-select-option>
          </ion-select>
        </ion-item>
        <ion-item>
          <ion-select v-model="form.priority" label="우선순위" interface="popover">
            <ion-select-option v-for="option in PRIORITIES" :key="option.value" :value="option.value">{{ option.name }}</ion-select-option>
          </ion-select>
        </ion-item>
        <ion-item>
          <ion-select v-model="form.assigneeId" label="담당자" interface="popover">
            <ion-select-option value="">없음</ion-select-option>
            <ion-select-option v-for="member in members" :key="member.userId" :value="member.userId">{{ member.name }}</ion-select-option>
          </ion-select>
        </ion-item>
        <ion-item>
          <ion-input v-model="form.due" label="마감일" type="date" />
        </ion-item>
        <todo-repeat-fields v-if="topLevel" v-model="form.repeat" :due="form.due" />
      </ion-list>

      <todo-access-fields
        v-if="topLevel"
        v-model:visibility="form.visibility"
        v-model:allowed-user-ids="form.allowedUserIds"
        :members="members"
      />
      <ion-note v-else-if="todo" class="hint">하위 할 일은 최상위 할 일의 공개 범위를 따릅니다.</ion-note>

      <todo-subtasks v-if="todo" :todo="todo" :members="members" @open="openSubtask" />

      <ion-list v-if="todo" inset>
        <ion-item button :disabled="busy" @click="emit('delete')">
          <ion-label color="danger">삭제</ion-label>
        </ion-item>
      </ion-list>
    </ion-content>
  </ion-modal>
</template>

<style scoped>
.hint {
  display: block;
  margin: 0 20px 16px;
  font-size: 13px;
}
</style>
