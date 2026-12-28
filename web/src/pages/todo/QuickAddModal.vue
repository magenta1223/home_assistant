<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { useMutation, useQueryClient } from '@tanstack/vue-query';
import {
  IonButton, IonButtons, IonContent, IonHeader, IonItem, IonList, IonModal, IonNote, IonTitle, IonToolbar,
} from '@ionic/vue';
import ActionFailure from '../../layout/ActionFailure.vue';
import TodoAccessFields from './TodoAccessFields.vue';
import TodoDescriptionField from './TodoDescriptionField.vue';
import TodoPlanFields from './TodoPlanFields.vue';
import TodoRepeatFields from './TodoRepeatFields.vue';
import TodoTitleField from './TodoTitleField.vue';
import type { HouseholdMember } from '../../api/household';
import { failureMessage } from '../../format';
import { confirmDiscard } from '../../prompts';
import { createTopLevelTodo, isAccessChosen, lastAccessChoice, MISPLACED_ASSIGNEE } from './todoAccess';
import { TODOS_KEY } from './todoEdit';
import { emptyForm, fieldsOf, hasValidFields, type TodoForm } from './todoForm';

/** How much of the screen the sheet opens to: enough for the title and who may see it above an on-screen keyboard. */
const OPENING_BREAKPOINT = 0.55;

/**
 * The sheet that adds top-level todos, seen by whoever the last one was. It opens partway, for adding by title alone, and
 * pulled up it shows the rest of the form. It stays open after each todo, so several can be added in a row.
 */
const props = defineProps<{ open: boolean; members: HouseholdMember[] }>();

const emit = defineEmits<{ close: [] }>();

const queryClient = useQueryClient();
const modal = ref<InstanceType<typeof IonModal> | null>(null);
const titleField = ref<InstanceType<typeof TodoTitleField> | null>(null);
const form = reactive<TodoForm>(emptyForm());
const expanded = ref(false);

// Ionic's Vue component does not pass this event on to a listener in the template.
onMounted(() => modal.value!.$el.addEventListener('ionBreakpointDidChange', (event: CustomEvent<{ breakpoint: number }>) => {
  expanded.value = event.detail.breakpoint === 1;
}));

const addable = computed(() => hasValidFields(form) && isAccessChosen(form));

// A toast would cover the sheet, which is at the bottom too, so the sheet itself tells how adding went.
const { mutate: add, data: addedTitle, error, reset } = useMutation({
  mutationFn: async (added: TodoForm) => {
    await createTopLevelTodo(fieldsOf(added), added);
    return added.title;
  },
  // The next todo may already be filled in when a failure arrives; it is kept.
  onError: (_, failed) => { if (!isFilledIn()) Object.assign(form, failed); },
  onSettled: () => queryClient.invalidateQueries({ queryKey: TODOS_KEY }),
});

watch(() => props.open, (open) => {
  if (!open) return;
  Object.assign(form, emptyForm(), lastAccessChoice(props.members));
  expanded.value = false;
  reset();
});

/**
 * Focuses the title as the sheet starts to rise, so the keyboard rises with it. Ionic keeps the sheet hidden, where nothing
 * can be focused, until just after it says the sheet will present.
 */
function focusTitle() {
  requestAnimationFrame(() => titleField.value?.$el.setFocus());
}

/** Whether the user filled in anything besides who may see the todo, which carries over from the last one. */
function isFilledIn(): boolean {
  const filled = fieldsOf({ ...form, title: form.title.trim() });
  return JSON.stringify(filled) !== JSON.stringify(fieldsOf(emptyForm()));
}

/** Adds the filled-in todo and clears the form at once, ready for the next one seen by the same members. */
function submit() {
  if (!addable.value) return;
  const { visibility, allowedUserIds } = form;
  add({ ...form });
  Object.assign(form, emptyForm(), { visibility, allowedUserIds });
}

/** The user closing the sheet is asked first when a todo is filled in; the page closing it has no role. */
async function canDismiss(_: unknown, role?: string): Promise<boolean> {
  return role === undefined || !isFilledIn() || await confirmDiscard();
}
</script>

<template>
  <ion-modal
    ref="modal"
    :is-open="open"
    :breakpoints="[0, OPENING_BREAKPOINT, 1]"
    :initial-breakpoint="OPENING_BREAKPOINT"
    :can-dismiss="canDismiss"
    @will-present="focusTitle"
    @did-dismiss="emit('close')"
  >
    <ion-header>
      <ion-toolbar>
        <ion-title>새 할 일</ion-title>
        <ion-buttons v-if="!expanded" slot="end">
          <ion-button @click="modal?.$el.setCurrentBreakpoint(1)">자세히</ion-button>
        </ion-buttons>
      </ion-toolbar>
    </ion-header>
    <ion-content>
      <form @submit.prevent="submit">
        <ion-list inset>
          <ion-item>
            <todo-title-field ref="titleField" v-model="form.title" aria-label="제목" placeholder="할 일 제목" enterkeyhint="done" />
            <ion-button slot="end" type="submit" fill="clear" :disabled="!addable">추가</ion-button>
          </ion-item>
        </ion-list>
        <ion-note v-if="addedTitle" class="added" role="status">“{{ addedTitle }}” 추가했습니다.</ion-note>
        <action-failure :message="error ? failureMessage(error, { 400: MISPLACED_ASSIGNEE }) : ''" />
        <todo-access-fields v-model:visibility="form.visibility" v-model:allowed-user-ids="form.allowedUserIds" :members="members" />
        <ion-list inset>
          <todo-description-field v-model="form.description" />
        </ion-list>
        <ion-list inset>
          <todo-plan-fields v-model:priority="form.priority" v-model:assignee-id="form.assigneeId" v-model:due="form.due" :members="members" />
          <todo-repeat-fields v-model="form.repeat" :due="form.due" />
        </ion-list>
      </form>
    </ion-content>
  </ion-modal>
</template>

<style scoped>
.added { display: block; margin: 0 20px 8px; font-size: 13px; }
</style>
