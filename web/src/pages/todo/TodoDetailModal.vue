<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import {
  IonButton, IonButtons, IonCheckbox, IonContent, IonHeader, IonInput, IonItem, IonLabel, IonList, IonListHeader, IonModal,
  IonNote, IonSelect, IonSelectOption, IonTextarea, IonTitle, IonToolbar,
} from '@ionic/vue';
import type { Todo, TodoPriority, TodoStatus, TodoVisibility } from '../../api/todos';
import type { HouseholdMember } from '../../api/household';
import { confirmDestructive } from '../../prompts';
import { PRIORITIES, STATUSES } from './todoOptions';

/** What the form holds: '' for no assignee, no due date or no visibility chosen yet. */
export interface TodoForm {
  title: string;
  description: string;
  status: TodoStatus;
  priority: TodoPriority;
  assigneeId: string;
  due: string;
  visibility: TodoVisibility | '';
  allowedUserIds: string[];
}

/**
 * The detail sheet of one todo. [todo] is the one being changed, or null for a new one; [topLevel] says whether the
 * todo sets who may see it, which only a top-level todo does. Emits the filled form on save.
 */
const props = defineProps<{
  open: boolean;
  heading: string;
  todo: Todo | null;
  topLevel: boolean;
  members: HouseholdMember[];
  /** A save or a delete is running. */
  busy: boolean;
}>();

const emit = defineEmits<{ save: [form: TodoForm]; delete: []; addSubtask: []; close: [] }>();

const modal = ref<InstanceType<typeof IonModal> | null>(null);
const form = reactive<TodoForm>(emptyForm());

watch(() => [props.open, props.todo] as const, ([open]) => {
  if (open) Object.assign(form, openedForm());
});

/** The form as it opened: what is stored of the todo, or an empty form for a new one. */
function openedForm(): TodoForm {
  return props.todo ? formOf(props.todo) : emptyForm();
}

async function mayDiscard(): Promise<boolean> {
  const edited = JSON.stringify(form) !== JSON.stringify(openedForm());
  return !edited || await confirmDestructive('저장하지 않은 내용을 버릴까요?', '버리기');
}

/**
 * The user closing the sheet, by its button or the backdrop, is refused while a save or a delete runs, and asked first when
 * there are unsaved edits; the page closing it after a save has no role.
 */
async function canDismiss(_: unknown, role?: string): Promise<boolean> {
  return role === undefined || (!props.busy && await mayDiscard());
}

async function addSubtask() {
  if (await mayDiscard()) emit('addSubtask');
}

/** Saving needs a title and, for a top-level todo, who may see it, with at least one member when it is restricted. */
const saveable = computed(() =>
  form.title.trim() !== '' &&
  (!props.topLevel || (form.visibility !== '' && (form.visibility === 'HOUSEHOLD' || form.allowedUserIds.length > 0))));

function emptyForm(): TodoForm {
  return { title: '', description: '', status: 'TODO', priority: 'NONE', assigneeId: '', due: '', visibility: '', allowedUserIds: [] };
}

function formOf(todo: Todo): TodoForm {
  return {
    title: todo.title,
    description: todo.description,
    status: todo.status,
    priority: todo.priority,
    assigneeId: todo.assigneeId ?? '',
    due: todo.due ?? '',
    visibility: todo.access?.visibility ?? '',
    allowedUserIds: [...(todo.access?.allowedUserIds ?? [])].sort(),
  };
}

function toggleAllowed(userId: string, allowed: boolean) {
  form.allowedUserIds = allowed ? [...form.allowedUserIds, userId].sort() : form.allowedUserIds.filter((id) => id !== userId);
}
</script>

<template>
  <ion-modal ref="modal" :is-open="open" :can-dismiss="canDismiss" @did-dismiss="emit('close')">
    <ion-header>
      <ion-toolbar>
        <ion-buttons slot="start">
          <ion-button @click="modal?.$el.dismiss(undefined, 'cancel')">닫기</ion-button>
        </ion-buttons>
        <ion-title>{{ heading }}</ion-title>
        <ion-buttons slot="end">
          <ion-button strong :disabled="!saveable || busy" @click="emit('save', { ...form, allowedUserIds: [...form.allowedUserIds] })">저장</ion-button>
        </ion-buttons>
      </ion-toolbar>
    </ion-header>
    <ion-content class="ion-padding-vertical">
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
      </ion-list>

      <ion-list v-if="topLevel" inset>
        <ion-list-header><ion-label>공개 (필수)</ion-label></ion-list-header>
        <ion-item>
          <ion-select v-model="form.visibility" label="볼 수 있는 사람" placeholder="선택하세요" interface="popover">
            <ion-select-option value="HOUSEHOLD">가족 전체</ion-select-option>
            <ion-select-option value="RESTRICTED">선택한 구성원</ion-select-option>
          </ion-select>
        </ion-item>
        <template v-if="form.visibility === 'RESTRICTED'">
          <ion-item v-for="member in members" :key="member.userId">
            <ion-checkbox
              :checked="form.allowedUserIds.includes(member.userId)"
              @ion-change="toggleAllowed(member.userId, $event.detail.checked)"
            >{{ member.name }}</ion-checkbox>
          </ion-item>
        </template>
      </ion-list>
      <ion-note v-else-if="todo" class="hint">하위 할 일은 최상위 할 일의 공개 범위를 따릅니다.</ion-note>

      <ion-list v-if="todo" inset>
        <ion-item button :disabled="busy" @click="addSubtask">
          <ion-label color="primary">하위 할 일 추가</ion-label>
        </ion-item>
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
