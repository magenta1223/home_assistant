<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import { useMutation, useQueryClient } from '@tanstack/vue-query';
import { IonButton, IonButtons, IonInput, IonItem, IonList, IonModal, IonNote, IonTitle, IonToolbar } from '@ionic/vue';
import ActionFailure from '../../layout/ActionFailure.vue';
import TodoAccessFields from './TodoAccessFields.vue';
import type { HouseholdMember } from '../../api/household';
import { failureMessage } from '../../format';
import { confirmDestructive } from '../../prompts';
import { createTopLevelTodo, isAccessChosen, lastAccessChoice, MISPLACED_ASSIGNEE, type TodoDraft } from './todoAccess';
import { TODOS_KEY } from './todoEdit';

/**
 * A small sheet that adds top-level todos by title alone, seen by whoever the last one was. It stays open after each, so
 * several can be added in a row. Emits detail with what was typed when the user wants to fill in the rest.
 */
const props = defineProps<{ open: boolean; members: HouseholdMember[] }>();

const emit = defineEmits<{ detail: [draft: TodoDraft]; close: [] }>();

const queryClient = useQueryClient();
const titleInput = ref<InstanceType<typeof IonInput> | null>(null);
const draft = reactive<TodoDraft>({ title: '', visibility: '', allowedUserIds: [] });

const addable = computed(() => draft.title.trim() !== '' && isAccessChosen(draft));

// A toast would cover the sheet, which is at the bottom too, so the sheet itself tells how adding went.
const { mutate: add, data: addedTitle, error, reset } = useMutation({
  mutationFn: async ({ title, ...choice }: TodoDraft) => {
    await createTopLevelTodo({ title }, choice);
    return title;
  },
  // The next title may already be typed when a failure arrives; it is kept.
  onError: (_, { title }) => { draft.title ||= title; },
  onSettled: () => queryClient.invalidateQueries({ queryKey: TODOS_KEY }),
});

watch(() => props.open, (open) => {
  if (!open) return;
  Object.assign(draft, { title: '', ...lastAccessChoice(props.members) });
  reset();
});

/** Adds the typed todo and clears the title at once, ready for the next one. */
function submit() {
  if (!addable.value) return;
  add({ ...draft });
  draft.title = '';
}

/** The user closing the sheet is asked first when a title is typed; the page closing it has no role. */
async function canDismiss(_: unknown, role?: string): Promise<boolean> {
  return role === undefined || draft.title.trim() === '' || await confirmDestructive('저장하지 않은 내용을 버릴까요?', '버리기');
}
</script>

<template>
  <ion-modal
    class="quick-add"
    :is-open="open"
    :breakpoints="[0, 1]"
    :initial-breakpoint="1"
    :can-dismiss="canDismiss"
    @did-present="titleInput?.$el.setFocus()"
    @did-dismiss="emit('close')"
  >
    <form @submit.prevent="submit">
      <ion-toolbar>
        <ion-title>새 할 일</ion-title>
        <ion-buttons slot="end">
          <ion-button @click="emit('detail', { ...draft })">자세히</ion-button>
        </ion-buttons>
      </ion-toolbar>
      <ion-list inset>
        <ion-item>
          <ion-input ref="titleInput" v-model="draft.title" aria-label="제목" placeholder="할 일 제목" :maxlength="200" enterkeyhint="done" />
          <ion-button slot="end" type="submit" fill="clear" :disabled="!addable">추가</ion-button>
        </ion-item>
      </ion-list>
      <ion-note v-if="addedTitle" class="added" role="status">“{{ addedTitle }}” 추가했습니다.</ion-note>
      <action-failure :message="error ? failureMessage(error, { 400: MISPLACED_ASSIGNEE }) : ''" />
      <todo-access-fields v-model:visibility="draft.visibility" v-model:allowed-user-ids="draft.allowedUserIds" :members="members" />
    </form>
  </ion-modal>
</template>

<style scoped>
.quick-add { --height: auto; }
form { padding-bottom: var(--ion-safe-area-bottom, 0px); }
.added { display: block; margin: 0 20px 8px; font-size: 13px; }
</style>
