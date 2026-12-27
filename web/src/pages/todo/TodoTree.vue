<script setup lang="ts">
import type { Todo } from '../../api/todos';
import type { HouseholdMember } from '../../api/household';
import TodoRow from './TodoRow.vue';

/** Levels of subtasks shown under a todo in the list; deeper ones open with the todo they are under. */
const SHOWN_DEPTH = 3;

/**
 * [todos] each with its subtasks from [childrenOf] nested under it, down to SHOWN_DEPTH levels below the top. A subtask at
 * the top tells which todo it is under.
 */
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
</script>

<template>
  <transition-group tag="ul" name="todo-row" class="todos" :class="{ nested: depth > 0 }">
    <li v-for="todo in todos" :key="todo.id">
      <todo-row :todo="todo" :members="members" :parent-title="depth === 0 ? todo.parentTitle : undefined" @open="emit('open', todo)" />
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
.todos.nested { margin-left: 21px; border-left: 2px solid var(--ion-border-color, #c6c6c8); }
/* A todo row slides in and fades out as a filter shows or hides it; one that leaves gives up its room at once. */
.todo-row-move, .todo-row-enter-active, .todo-row-leave-active { transition: opacity .2s ease, transform .2s ease; }
.todo-row-enter-from, .todo-row-leave-to { opacity: 0; transform: translateX(-12px); }
.todo-row-leave-active { position: absolute; left: 0; right: 0; }
.todos > li + li { border-top: .5px solid var(--ion-border-color, #c6c6c8); }
.more {
  margin: 0 0 10px 44px;
  padding: 4px 0;
  border: 0;
  background: transparent;
  color: var(--ion-color-primary);
  font: inherit;
  font-size: 13px;
  cursor: pointer;
}
</style>
