<script setup lang="ts">
import { computed, ref } from 'vue';
import { IonIcon, IonItem, IonItemOption, IonItemOptions, IonItemSliding } from '@ionic/vue';
import { checkmarkCircle, ellipseOutline } from 'ionicons/icons';
import type { Todo } from '../../api/todos';
import type { HouseholdMember } from '../../api/household';
import { dayFromToday } from './dueDay';
import { useTodoEdit, type TodoEdit } from './todoEdit';
import { OPEN_STATUSES, priorityOf, statusName } from './todoOptions';

/**
 * One todo in a list: its circle checks it done, sliding it left offers more changes, and tapping the rest emits open.
 */
const props = defineProps<{ todo: Todo; members: HouseholdMember[] }>();

const emit = defineEmits<{ open: [] }>();

const { editTodo, isEditing } = useTodoEdit();
const sliding = ref<InstanceType<typeof IonItemSliding> | null>(null);

const done = computed(() => props.todo.status === 'DONE');
const overdue = computed(() =>
  OPEN_STATUSES.includes(props.todo.status) && props.todo.due !== null && props.todo.due < dayFromToday(0));

const meta = computed(() => {
  const { assigneeId, subtasks } = props.todo;
  const parts = [];
  if (assigneeId) parts.push(props.members.find((member) => member.userId === assigneeId)?.name ?? assigneeId);
  if (subtasks.total > 0) parts.push(`하위 ${subtasks.done}/${subtasks.total} 완료`);
  return parts.join(' · ');
});

function editFromOptions(edit: TodoEdit) {
  sliding.value?.$el.close();
  editTodo(props.todo, edit);
}
</script>

<template>
  <ion-item-sliding ref="sliding">
    <ion-item lines="none">
      <div class="todo" :data-status="todo.status">
        <button
          type="button"
          class="check"
          role="checkbox"
          :aria-checked="done"
          :aria-label="`${todo.title} 완료`"
          :disabled="isEditing(todo)"
          @click="editTodo(todo, { status: done ? 'TODO' : 'DONE' })"
        >
          <ion-icon :icon="done ? checkmarkCircle : ellipseOutline" aria-hidden="true" />
        </button>
        <button type="button" class="content" @click="emit('open')">
          <span class="title">
            <span
              v-if="todo.priority !== 'NONE'"
              class="priority"
              :data-priority="todo.priority"
              role="img"
              :aria-label="`우선순위 ${priorityOf(todo.priority).name}`"
            >{{ priorityOf(todo.priority).mark }}</span>
            {{ todo.title }}
          </span>
          <span class="pill">{{ statusName(todo.status) }}</span>
          <span class="meta">
            {{ meta }}
            <span v-if="todo.due" :class="{ overdue }">{{ meta ? ' · ' : '' }}마감 {{ todo.due }}</span>
          </span>
        </button>
      </div>
    </ion-item>
    <ion-item-options side="end">
      <ion-item-option v-if="todo.status !== 'IN_PROGRESS'" @click="editFromOptions({ status: 'IN_PROGRESS' })">진행 중</ion-item-option>
      <ion-item-option color="medium" @click="editFromOptions({ due: dayFromToday(0) })">오늘 마감</ion-item-option>
      <ion-item-option color="dark" @click="editFromOptions({ due: dayFromToday(1) })">내일 마감</ion-item-option>
    </ion-item-options>
  </ion-item-sliding>
</template>

<style scoped>
ion-item { --padding-start: 0; --inner-padding-end: 0; --min-height: 0; }
.todo { display: grid; grid-template-columns: 44px 1fr; width: 100%; }
.check, .content { border: 0; background: transparent; color: inherit; font: inherit; cursor: pointer; }
.check { display: grid; place-items: center; min-height: 44px; padding: 0; color: var(--ion-color-medium); font-size: 24px; }
.check[aria-checked="true"] { color: var(--ion-color-primary); }
.content {
  display: grid;
  grid-template-columns: 1fr auto;
  gap: 2px 8px;
  align-items: center;
  padding: 12px 16px 12px 0;
  text-align: left;
  transition: background .15s;
}
.content:active { background: var(--ion-color-step-100, #e9e9eb); }
.title { overflow-wrap: anywhere; }
.todo[data-status="DONE"] .title, .todo[data-status="CANCELED"] .title { color: var(--ion-color-medium); text-decoration: line-through; }
.pill {
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--ion-color-step-100, #e9e9eb);
  color: var(--ion-color-medium);
  font-size: 11px;
  font-weight: 600;
}
.meta { grid-column: 1 / -1; color: var(--ion-color-medium); font-size: 12px; }
.meta:empty { display: none; }
.overdue { color: var(--ion-color-danger); font-weight: 600; }
.priority { font-weight: 800; }
.priority[data-priority="URGENT"] { color: var(--ion-color-danger); }
.priority[data-priority="HIGH"] { color: var(--ion-color-warning); }
.priority[data-priority="MEDIUM"] { color: var(--ion-color-primary); }
.priority[data-priority="LOW"] { color: var(--ion-color-medium); }
</style>
