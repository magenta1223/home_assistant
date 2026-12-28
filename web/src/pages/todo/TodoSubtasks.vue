<script setup lang="ts">
import { computed, ref } from 'vue';
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query';
import { IonButton, IonItem, IonLabel, IonList, IonListHeader } from '@ionic/vue';
import ListSkeleton from '../../layout/ListSkeleton.vue';
import LoadFailure from '../../layout/LoadFailure.vue';
import TodoTitleField from './TodoTitleField.vue';
import TodoTree from './TodoTree.vue';
import type { HouseholdMember } from '../../api/household';
import { createTodo, findTodoTree, type Todo } from '../../api/todos';
import { failureMessage } from '../../format';
import { notify } from '../../prompts';
import { TODOS_KEY } from './todoEdit';
import { childrenByParent } from './todoGroups';

/** The subtasks under [todo], checked and opened as in the todo list, with a line that adds one after another by title. */
const props = defineProps<{ todo: Todo; members: HouseholdMember[] }>();

const emit = defineEmits<{ open: [todo: Todo] }>();

const queryClient = useQueryClient();
const title = ref('');

const { data: tree, error, refetch } = useQuery({
  queryKey: [...TODOS_KEY, 'tree', () => props.todo.id],
  queryFn: ({ signal }) => findTodoTree(props.todo.id, signal),
});
const childrenOf = computed(() => childrenByParent(tree.value ?? []));

const { mutate: add } = useMutation({
  mutationFn: (typed: string) => createTodo({ title: typed }, { parentId: props.todo.id }),
  onError: (failure, typed) => {
    // The next title may already be typed when a failure arrives; it is kept.
    title.value ||= typed;
    notify(failureMessage(failure), 'danger');
  },
  onSettled: () => queryClient.invalidateQueries({ queryKey: TODOS_KEY }),
});

/** Adds the typed subtask and clears the title at once, ready for the next one. */
function submit() {
  if (title.value.trim() === '') return;
  add(title.value);
  title.value = '';
}
</script>

<template>
  <ion-list inset>
    <ion-list-header><ion-label>하위 할 일</ion-label></ion-list-header>
    <load-failure v-if="error" :message="failureMessage(error)" @retry="refetch" />
    <list-skeleton v-else-if="!tree" :rows="2" />
    <todo-tree
      v-else
      :todos="childrenOf.get(todo.id) ?? []"
      :children-of="childrenOf"
      :members="members"
      :depth="1"
      @open="emit('open', $event)"
      @focus="(id) => emit('open', tree!.find((subtask) => subtask.id === id)!)"
    />
    <form @submit.prevent="submit">
      <ion-item lines="none">
        <todo-title-field v-model="title" aria-label="하위 할 일 제목" placeholder="하위 할 일 추가" enterkeyhint="done" />
        <ion-button slot="end" type="submit" fill="clear" :disabled="title.trim() === ''">추가</ion-button>
      </ion-item>
    </form>
  </ion-list>
</template>
