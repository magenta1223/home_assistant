<script setup lang="ts">
import { ref, shallowRef, watch } from 'vue';
import { VueDraggable, type SortableEvent } from 'vue-draggable-plus';
import { IonButton, IonIcon, IonItem, IonLabel, IonList, IonPopover } from '@ionic/vue';
import { ellipsisHorizontal } from 'ionicons/icons';
import type { Todo, TodoStatus } from '../../api/todos';
import type { HouseholdMember } from '../../api/household';
import TodoSummary from './TodoSummary.vue';
import { useTodoEdit } from './todoEdit';
import { BOARD_STATUSES, statusName } from './todoOptions';

/**
 * Top-level [todos] as cards in a column for each status. Dragging a card to another column, or choosing the column in the
 * card's menu, moves the todo there. A phone shows one column at a time and swipes to the next.
 */
const props = defineProps<{ todos: Todo[]; members: HouseholdMember[] }>();

const emit = defineEmits<{ open: [todo: Todo] }>();

const { editTodo, isEditing } = useTodoEdit();
const dragging = ref(false);
/** The todos on the board. While a card is dragged they stay as they are, since drawing the cards again would drop it. */
const shownTodos = shallowRef(props.todos);
watch([() => props.todos, dragging], () => {
  if (!dragging.value) shownTodos.value = props.todos;
});
const menu = ref<{ todo: Todo; openedBy: Event } | null>(null);

function todosIn(status: TodoStatus): Todo[] {
  return shownTodos.value.filter((todo) => todo.status === status);
}

/** Moves the dropped card's todo; the card follows once the lists hold the change, and stays put when it is not saved. */
function drop({ item }: SortableEvent, status: TodoStatus) {
  editTodo(shownTodos.value.find((todo) => todo.id === item.dataset.id)!, { status });
}

function moveFromMenu(status: TodoStatus) {
  editTodo(menu.value!.todo, { status });
  menu.value = null;
}
</script>

<template>
  <div class="board" :class="{ dragging }">
    <section v-for="status in BOARD_STATUSES" :key="status" class="column" :aria-label="statusName(status)">
      <h2>{{ statusName(status) }} {{ todosIn(status).length }}</h2>
      <!-- A press starts a drag only once held, so a touch can still scroll. The todos decide where cards are, not the drag. -->
      <vue-draggable
        class="cards"
        :model-value="todosIn(status)"
        group="todos"
        :sort="false"
        :delay="250"
        :delay-on-touch-only="true"
        :touch-start-threshold="5"
        :force-fallback="true"
        :fallback-on-body="true"
        :scroll-sensitivity="60"
        filter=".saving"
        @start="dragging = true"
        @end="dragging = false"
        @add="drop($event, status)"
      >
        <article
          v-for="todo in todosIn(status)"
          :key="todo.id"
          :data-id="todo.id"
          class="card"
          :class="{ saving: isEditing(todo) }"
        >
          <button type="button" class="open" @click="emit('open', todo)">
            <todo-summary :todo="todo" :members="members" />
          </button>
          <ion-button
            fill="clear"
            size="small"
            color="medium"
            :aria-label="`${todo.title} 옮기기`"
            :disabled="isEditing(todo)"
            @click="menu = { todo, openedBy: $event }"
          >
            <ion-icon slot="icon-only" :icon="ellipsisHorizontal" />
          </ion-button>
        </article>
      </vue-draggable>
    </section>
    <ion-popover class="menu" :arrow="false" :is-open="menu !== null" :event="menu?.openedBy" @did-dismiss="menu = null">
      <ion-list lines="none">
        <template v-for="status in BOARD_STATUSES" :key="status">
          <ion-item v-if="status !== menu?.todo.status" button :detail="false" @click="moveFromMenu(status)">
            <ion-label>{{ statusName(status) }} 열로 옮기기</ion-label>
          </ion-item>
        </template>
      </ion-list>
    </ion-popover>
  </div>
</template>

<style scoped>
.board {
  display: grid;
  grid-auto-flow: column;
  grid-auto-columns: calc(100% - 28px);
  gap: 12px;
  padding: 0 16px;
  overflow-x: auto;
  scroll-snap-type: x mandatory;
  scroll-padding: 0 16px;
}
/* A card dragged to the edge scrolls to the next column, which snapping would pull back. */
.board.dragging { scroll-snap-type: none; }
.column { display: flex; flex-direction: column; scroll-snap-align: start; scroll-snap-stop: always; }
.column h2 { margin: 0 4px 8px; font-size: 17px; font-weight: 700; }
/* The last card scrolls clear of the floating add button. */
.cards {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 8px;
  padding: 8px 8px 88px;
  border-radius: 12px;
  background: var(--ion-color-step-100, #e9e9eb);
}
.card {
  display: grid;
  grid-template-columns: 1fr auto;
  align-items: start;
  border-radius: 10px;
  background: var(--ion-item-background);
  /* Holding a card drags it instead of selecting its text. */
  user-select: none;
  -webkit-touch-callout: none;
}
.card.sortable-ghost { opacity: .4; }
.open { padding: 12px; border: 0; background: transparent; color: inherit; font: inherit; text-align: left; cursor: pointer; }
@media (min-width: 768px) {
  .board { grid-auto-columns: 1fr; overflow-x: visible; }
}
</style>
