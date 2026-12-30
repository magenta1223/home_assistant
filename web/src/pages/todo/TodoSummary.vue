<script setup lang="ts">
import { computed } from 'vue';
import { IonIcon } from '@ionic/vue';
import { repeat } from 'ionicons/icons';
import type { Todo } from '../../api/todos';
import type { HouseholdMember } from '../../api/household';
import { dayFromToday } from '../../days';
import { OPEN_STATUSES, priorityOf } from './todoOptions';

/**
 * What a row or a card tells of a todo: its priority, title and whether it repeats, then the [parentTitle] it is under, who does it, its
 * subtasks and when it is due.
 */
const props = defineProps<{ todo: Todo; members: HouseholdMember[]; parentTitle?: string }>();

const closed = computed(() => !OPEN_STATUSES.includes(props.todo.status));
const overdue = computed(() => !closed.value && !!props.todo.due && props.todo.due < dayFromToday(0));

const meta = computed(() => {
  const { assigneeId, subtasks } = props.todo;
  const parts = [];
  if (props.parentTitle) parts.push(`상위: ${props.parentTitle}`);
  if (assigneeId) parts.push(props.members.find((member) => member.userId === assigneeId)?.name ?? assigneeId);
  if (subtasks.total > 0) parts.push(`하위 ${subtasks.done}/${subtasks.total} 완료`);
  return parts.join(' · ');
});
</script>

<template>
  <span class="title" :class="{ closed }">
    <span
      v-if="todo.priority !== 'NONE'"
      class="priority"
      :data-priority="todo.priority"
      role="img"
      :aria-label="`우선순위 ${priorityOf(todo.priority).name}`"
    >{{ priorityOf(todo.priority).mark }}</span>
    {{ todo.title }}
    <ion-icon v-if="todo.recurrence" class="repeats" :icon="repeat" role="img" aria-label="반복" />
  </span>
  <span class="meta">
    {{ meta }}
    <span v-if="todo.due" :class="{ overdue }">{{ meta ? ' · ' : '' }}마감 {{ todo.due }}</span>
  </span>
</template>

<style scoped>
.title, .meta { display: block; }
.title { overflow-wrap: anywhere; }
.title.closed { color: var(--ion-color-medium); text-decoration: line-through; }
.meta { margin-top: 2px; color: var(--ion-color-medium); font-size: 12px; }
.meta:empty { display: none; }
.overdue { color: var(--ion-color-danger); font-weight: 600; }
.repeats { color: var(--ion-color-medium); font-size: 14px; vertical-align: -2px; }
.priority { font-weight: 800; }
.priority[data-priority="URGENT"] { color: var(--ion-color-danger); }
.priority[data-priority="HIGH"] { color: var(--ion-color-warning); }
.priority[data-priority="MEDIUM"] { color: var(--ion-color-primary); }
.priority[data-priority="LOW"] { color: var(--ion-color-medium); }
</style>
