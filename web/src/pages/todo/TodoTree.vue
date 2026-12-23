<script setup lang="ts">
import type { Todo } from '../../api/todos';
import type { HouseholdMember } from '../../api/household';
import { OPEN_STATUSES, priorityOf, statusName } from './todoOptions';

/** Levels of subtasks shown under a todo in the list; deeper ones open with the todo they are under. */
const SHOWN_DEPTH = 3;

/** [todos] each with its subtasks from [childrenOf] nested under it, down to SHOWN_DEPTH levels below the top. */
const props = defineProps<{
  todos: Todo[];
  childrenOf: Map<string, Todo[]>;
  members: HouseholdMember[];
  depth: number;
}>();

const emit = defineEmits<{ open: [todo: Todo]; focus: [id: string] }>();

function childrenOf(todo: Todo): Todo[] {
  return props.childrenOf.get(todo.id) ?? [];
}

function meta(todo: Todo): string {
  const children = childrenOf(todo);
  const parts = [];
  if (todo.assigneeId) parts.push(props.members.find((member) => member.userId === todo.assigneeId)?.name ?? todo.assigneeId);
  if (children.length > 0) parts.push(`하위 ${children.filter((child) => child.status === 'DONE').length}/${children.length} 완료`);
  return parts.join(' · ');
}

function isOverdue(todo: Todo): boolean {
  const today = new Date();
  const local = new Date(today.getTime() - today.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
  return OPEN_STATUSES.includes(todo.status) && todo.due !== null && todo.due < local;
}
</script>

<template>
  <transition-group tag="ul" name="todo-row" class="todos" :class="{ nested: depth > 0 }">
    <li v-for="todo in todos" :key="todo.id">
      <button type="button" class="todo" :data-status="todo.status" @click="emit('open', todo)">
        <span class="priority" :data-priority="todo.priority" role="img" :aria-label="`우선순위 ${priorityOf(todo.priority).name}`">
          {{ priorityOf(todo.priority).mark }}
        </span>
        <span class="title">{{ todo.title }}</span>
        <span class="pill">{{ statusName(todo.status) }}</span>
        <span class="meta">
          {{ meta(todo) }}
          <span v-if="todo.due" :class="{ overdue: isOverdue(todo) }">{{ meta(todo) ? ' · ' : '' }}마감 {{ todo.due }}</span>
        </span>
      </button>
      <todo-tree
        v-if="childrenOf(todo).length > 0 && depth < SHOWN_DEPTH"
        :todos="childrenOf(todo)"
        :children-of="props.childrenOf"
        :members="members"
        :depth="depth + 1"
        @open="emit('open', $event)"
        @focus="emit('focus', $event)"
      />
      <button v-else-if="childrenOf(todo).length > 0" type="button" class="more" @click="emit('focus', todo.id)">
        하위 {{ childrenOf(todo).length }}개 더 보기
      </button>
    </li>
  </transition-group>
</template>

<style scoped>
.todos { position: relative; margin: 0; padding: 0; list-style: none; }
.todos.nested { margin-left: 22px; border-left: 2px solid var(--ion-border-color, #c6c6c8); }
/* A todo row slides in and fades out as a filter shows or hides it; one that leaves gives up its room at once. */
.todo-row-move, .todo-row-enter-active, .todo-row-leave-active { transition: opacity .2s ease, transform .2s ease; }
.todo-row-enter-from, .todo-row-leave-to { opacity: 0; transform: translateX(-12px); }
.todo-row-leave-active { position: absolute; left: 0; right: 0; }
.todos > li + li { border-top: .5px solid var(--ion-border-color, #c6c6c8); }
.todo {
  display: grid;
  grid-template-columns: 22px 1fr auto;
  gap: 2px 8px;
  align-items: center;
  width: 100%;
  padding: 12px 16px 12px 10px;
  border: 0;
  background: transparent;
  color: inherit;
  font: inherit;
  text-align: left;
  cursor: pointer;
  transition: background .15s;
}
.todo:active { background: var(--ion-color-step-100, #e9e9eb); }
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
.meta { grid-column: 2 / -1; color: var(--ion-color-medium); font-size: 12px; }
.meta:empty { display: none; }
.overdue { color: var(--ion-color-danger); font-weight: 600; }
.priority { font-weight: 800; text-align: center; }
.priority[data-priority="URGENT"] { color: var(--ion-color-danger); }
.priority[data-priority="HIGH"] { color: var(--ion-color-warning); }
.priority[data-priority="MEDIUM"] { color: var(--ion-color-primary); }
.priority[data-priority="LOW"] { color: var(--ion-color-medium); }
.more {
  margin: 0 0 10px 32px;
  padding: 4px 0;
  border: 0;
  background: transparent;
  color: var(--ion-color-primary);
  font: inherit;
  font-size: 13px;
  cursor: pointer;
}
</style>
