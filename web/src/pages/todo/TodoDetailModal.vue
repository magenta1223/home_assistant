<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import {
  IonButton, IonButtons, IonContent, IonHeader, IonIcon, IonItem, IonLabel, IonList, IonModal, IonNote, IonSelect,
  IonSelectOption, IonTitle, IonToolbar,
} from '@ionic/vue';
import { chevronBack } from 'ionicons/icons';
import AccessFields from '../schedule/AccessFields.vue';
import DescriptionField from '../schedule/DescriptionField.vue';
import TitleField from '../schedule/TitleField.vue';
import TodoPlanFields from './TodoPlanFields.vue';
import TodoRepeatFields from './TodoRepeatFields.vue';
import TodoSubtasks from './TodoSubtasks.vue';
import type { Todo } from '../../api/todos';
import type { HouseholdMember } from '../../api/household';
import { confirmDiscard } from '../../prompts';
import { isAccessChosen } from '../schedule/accessChoice';
import { emptyForm, hasValidFields, type TodoForm } from './todoForm';
import { STATUSES } from './todoOptions';
import { repeatChoiceOf, TODO_NOT_REPEATING } from './todoRepeat';

/**
 * The detail sheet of [todo], closed while that is null. [topLevel] says whether the todo sets who may see it
 * and how it repeats, which only a top-level todo does. It lists the todo's subtasks, each opened in its place with
 * openSubtask; [openedFromParent] offers the way back. Emits the filled form on save, and nudge to press whoever is to do
 * the todo as it is stored.
 */
const props = defineProps<{
  heading: string;
  todo: Todo | null;
  topLevel: boolean;
  openedFromParent: boolean;
  members: HouseholdMember[];
  /** A save or a delete is running. */
  busy: boolean;
  /** A nudge is being sent. */
  nudging: boolean;
}>();

const emit = defineEmits<{ save: [form: TodoForm]; delete: []; nudge: []; openSubtask: [todo: Todo]; back: []; close: [] }>();

const modal = ref<InstanceType<typeof IonModal> | null>(null);
const content = ref<InstanceType<typeof IonContent> | null>(null);
const form = reactive<TodoForm>(emptyForm());

watch(() => props.todo, (todo) => {
  if (!todo) return;
  Object.assign(form, formOf(todo));
  content.value?.$el.scrollToTop();
});

async function mayDiscard(): Promise<boolean> {
  const edited = JSON.stringify(form) !== JSON.stringify(formOf(props.todo!));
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
const saveable = computed(() => hasValidFields(form) && (!props.topLevel || isAccessChosen(form)));

/** Who a nudge goes to, or nothing when the user may not nudge or they are no longer in the household. */
const nudgedMember = computed(() => {
  const { todo, members } = props;
  return todo?.nudgeable ? members.find((member) => member.userId === todo.responsibleId) : undefined;
});

function formOf(todo: Todo): TodoForm {
  return {
    title: todo.title,
    description: todo.description,
    status: todo.status,
    priority: todo.priority,
    assigneeId: todo.assigneeId ?? '',
    due: todo.due ?? '',
    repeat: todo.recurrence ? repeatChoiceOf(todo.recurrence) : TODO_NOT_REPEATING,
    visibility: todo.access?.visibility ?? '',
    allowedUserIds: [...(todo.access?.allowedUserIds ?? [])].sort(),
  };
}
</script>

<template>
  <ion-modal ref="modal" :is-open="todo !== null" :can-dismiss="canDismiss" @did-dismiss="emit('close')">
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
          <title-field v-model="form.title" label="제목 (필수)" label-placement="stacked" />
        </ion-item>
        <description-field v-model="form.description" label="설명" />
      </ion-list>

      <ion-list inset>
        <ion-item v-if="todo">
          <ion-select v-model="form.status" label="상태" interface="popover">
            <ion-select-option v-for="option in STATUSES" :key="option.value" :value="option.value">{{ option.name }}</ion-select-option>
          </ion-select>
        </ion-item>
        <todo-plan-fields v-model:priority="form.priority" v-model:assignee-id="form.assigneeId" v-model:due="form.due" :members="members">
          <template v-if="nudgedMember" #assignee-action>
            <ion-button class="nudge" size="small" fill="outline" shape="round" :disabled="busy || nudging" @click="emit('nudge')">
              {{ form.assigneeId === nudgedMember.userId ? '재촉' : `${nudgedMember.name}님 재촉` }}
            </ion-button>
          </template>
        </todo-plan-fields>
        <todo-repeat-fields v-if="topLevel" v-model="form.repeat" :due="form.due" />
      </ion-list>

      <access-fields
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
.nudge {
  --padding-start: 12px;
  --padding-end: 12px;
  margin-inline-end: 8px;
}

.hint {
  display: block;
  margin: 0 20px 16px;
  font-size: 13px;
}
</style>
