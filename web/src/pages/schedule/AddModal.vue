<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import { useMutation, useQueryClient } from '@tanstack/vue-query';
import {
  IonButton, IonButtons, IonContent, IonHeader, IonItem, IonLabel, IonList, IonModal, IonNote, IonSegment, IonSegmentButton,
  IonTitle, IonToolbar,
} from '@ionic/vue';
import ActionFailure from '../../layout/ActionFailure.vue';
import type { HouseholdMember } from '../../api/household';
import { dayFromToday } from '../../days';
import { failureMessage } from '../../format';
import { confirmDiscard } from '../../prompts';
import { CALENDAR_EVENTS_KEY } from '../../queries';
import EventDetailFields from '../calendar/EventDetailFields.vue';
import EventTimeFields from '../calendar/EventTimeFields.vue';
import { createEventOf, emptyEventForm, isEventSaveable, MISPLACED_PARTICIPANT, startingAt, type EventForm } from '../calendar/eventForm';
import TodoPlanFields from '../todo/TodoPlanFields.vue';
import TodoRepeatFields from '../todo/TodoRepeatFields.vue';
import { createTopLevelTodo, MISPLACED_ASSIGNEE } from '../todo/todoAccess';
import { TODOS_KEY } from '../todo/todoEdit';
import { emptyForm, fieldsOf, hasValidFields, type TodoForm } from '../todo/todoForm';
import AccessFields from './AccessFields.vue';
import DescriptionField from './DescriptionField.vue';
import TitleField from './TitleField.vue';
import { isAccessChosen, lastAccessChoice, type AccessChoice } from './accessChoice';

/** How much of the screen the sheet opens to: enough for the title and the rows after it above an on-screen keyboard. */
const OPENING_BREAKPOINT = 0.55;

/** The fields an on-screen keyboard rises for; a date or a time has a picker of its own. */
const TYPED_FIELDS = 'textarea, input:not([type="date"], [type="time"])';

/** What the sheet adds, in the order the user switches between them. */
const KINDS = [
  { value: 'event', name: '일정', placeholder: '일정 제목', misplaced: MISPLACED_PARTICIPANT },
  { value: 'todo', name: '할 일', placeholder: '할 일 제목', misplaced: MISPLACED_ASSIGNEE },
] as const;

type Kind = (typeof KINDS)[number]['value'];

/**
 * The sheet that adds events and top-level todos, seen by whoever the last one was. It opens for a [kind] on [day], ''
 * for a todo without a due day, and keeps the title, the day and who may see it when the user switches to the other kind.
 * It opens partway, for adding by title alone, and shows the rest of the form once its handle is pulled up or tapped, or
 * the user taps a field to type in below the title. The 추가 button adds one and closes the sheet; Enter in the title keeps it
 * open, so several can be added in a row.
 */
const props = defineProps<{ open: boolean; kind: Kind; day: string; members: HouseholdMember[] }>();

const emit = defineEmits<{ close: [] }>();

/** What is filled in: both forms, of which only the one of the chosen kind is added. */
interface Draft {
  kind: Kind;
  event: EventForm;
  todo: TodoForm;
}

const queryClient = useQueryClient();
const modal = ref<InstanceType<typeof IonModal> | null>(null);
const titleField = ref<InstanceType<typeof TitleField> | null>(null);
const draft = reactive<Draft>(emptyDraft());

/** What the 추가 button adds is being saved. */
const saving = ref(false);

const shared = computed(() => draft.kind === 'event' ? draft.event : draft.todo);
const kindShown = computed(() => kindOf(draft));
const failure = computed(() => error.value && lastAdded.value
  ? failureMessage(error.value, { 400: kindOf(lastAdded.value).misplaced })
  : '');
const addable = computed(() => !saving.value && (draft.kind === 'event'
  ? isEventSaveable(draft.event)
  : hasValidFields(draft.todo) && isAccessChosen(draft.todo)));

// A toast would cover the sheet, which is at the bottom too, so the sheet itself tells how adding went.
const { mutate: add, data: addedTitle, variables: lastAdded, error, reset } = useMutation({
  mutationFn: async (added: Draft) => {
    if (added.kind === 'event') await createEventOf(added.event);
    else await createTopLevelTodo(fieldsOf(added.todo), added.todo);
    return titleOf(added);
  },
  // The next one may already be filled in when a failure arrives; it is kept.
  onError: (_, failed) => { if (!isFilledIn()) Object.assign(draft, failed); },
  onSettled: (_, __, { kind }) => queryClient.invalidateQueries({ queryKey: kind === 'event' ? CALENDAR_EVENTS_KEY : TODOS_KEY }),
});

watch(() => props.open, (open) => {
  if (!open) return;
  start({ ...emptyDraft(), kind: props.kind }, lastAccessChoice(props.members));
  reset();
});

function kindOf({ kind }: Draft) {
  return KINDS.find((option) => option.value === kind)!;
}

function emptyDraft(): Draft {
  return {
    kind: 'event',
    event: emptyEventForm(openingDay()),
    todo: { ...emptyForm(), due: props.day },
  };
}

/** The day an event is on until the user chooses another. */
function openingDay(): string {
  return props.day || dayFromToday(0);
}

/** Starts filling in [empty], seen by whoever [access] says. */
function start(empty: Draft, access: AccessChoice) {
  const { visibility, allowedUserIds } = access;
  Object.assign(empty.event, { visibility, allowedUserIds });
  Object.assign(empty.todo, { visibility, allowedUserIds });
  Object.assign(draft, empty);
}

/**
 * Shows the form of [kind] with the title, the day and who may see it as they are in the other: a todo is due on the day
 * the event starts, unless it had no due day and the user did not choose the day of the event.
 */
function switchTo(kind: Kind) {
  const { title, visibility, allowedUserIds } = shared.value;
  const { event, todo } = draft;
  if (kind === 'todo') {
    const isDayChosen = todo.due !== '' || event.startDay !== openingDay();
    const due = isDayChosen ? event.startDay : '';
    draft.todo = { ...todo, title, visibility, allowedUserIds, due };
  } else {
    draft.event = { ...startingAt(event, todo.due || event.startDay, event.startTime), title, visibility, allowedUserIds };
  }
  draft.kind = kind;
}

function titleOf({ kind, event, todo }: Draft): string {
  return kind === 'event' ? event.title : todo.title;
}

/**
 * Focuses the title as the sheet starts to rise, so the keyboard rises with it. Ionic keeps the sheet hidden, where nothing
 * can be focused, until just after it says the sheet will present.
 */
function focusTitle() {
  requestAnimationFrame(() => titleField.value?.$el.setFocus());
}

/**
 * Pulls the sheet all the way up when a typed field below the title gets the focus. Partway up, the lower part of the form
 * lies below the screen, where the browser cannot scroll it above the keyboard.
 */
function raiseForKeyboard({ target }: FocusEvent) {
  const field = target as HTMLElement;
  if (field.matches(TYPED_FIELDS) && !titleField.value?.$el.contains(field)) modal.value?.$el.setCurrentBreakpoint(1);
}

/** Whether the user filled in anything, in either form, besides who may see it, which carries over from the last one. */
function isFilledIn(): boolean {
  return contentOf(draft) !== contentOf(emptyDraft());
}

/** What the user fills in, without the time an event starts and when it ends, which start from the hour it is. */
function contentOf(filled: Draft): string {
  const { allDay, startDay, place, memo, participantIds, repeat, until } = filled.event;
  const event = { allDay, startDay, place, memo, participantIds, repeat, until };
  return JSON.stringify([titleOf(filled).trim(), event, fieldsOf({ ...filled.todo, title: '' })]);
}

/** Adds what is filled in and closes the sheet once it is saved. What could not be saved stays filled in. */
function addAndClose() {
  if (!addable.value) return;
  saving.value = true;
  add({ ...draft }, { onSuccess: () => emit('close'), onSettled: () => { saving.value = false; } });
}

/** Adds what is filled in and clears the form at once, ready for the next one of its kind seen by the same members. */
function addAndContinue() {
  if (!addable.value) return;
  add({ ...draft });
  start({ ...emptyDraft(), kind: draft.kind }, shared.value);
}

/**
 * The user closing the sheet is refused while what the 추가 button adds is being saved, and asked first when something is
 * filled in; the page closing it has no role.
 */
async function canDismiss(_: unknown, role?: string): Promise<boolean> {
  return role === undefined || (!saving.value && (!isFilledIn() || await confirmDiscard()));
}
</script>

<template>
  <ion-modal
    ref="modal"
    :is-open="open"
    :breakpoints="[0, OPENING_BREAKPOINT, 1]"
    :initial-breakpoint="OPENING_BREAKPOINT"
    handle-behavior="cycle"
    :can-dismiss="canDismiss"
    @will-present="focusTitle"
    @did-dismiss="emit('close')"
  >
    <ion-header>
      <ion-toolbar>
        <ion-buttons slot="start">
          <ion-button @click="modal?.$el.dismiss(undefined, 'cancel')">취소</ion-button>
        </ion-buttons>
        <ion-title>새로 추가</ion-title>
        <ion-buttons slot="end">
          <ion-button strong :disabled="!addable" @click="addAndClose">추가</ion-button>
        </ion-buttons>
      </ion-toolbar>
    </ion-header>
    <ion-content>
      <form @submit.prevent="addAndContinue" @focusin="raiseForKeyboard">
        <ion-segment :value="draft.kind" class="kinds" aria-label="추가할 것" @ion-change="switchTo($event.detail.value as Kind)">
          <ion-segment-button v-for="option in KINDS" :key="option.value" :value="option.value">
            <ion-label>{{ option.name }}</ion-label>
          </ion-segment-button>
        </ion-segment>
        <ion-list inset>
          <ion-item>
            <title-field ref="titleField" v-model="shared.title" aria-label="제목" :placeholder="kindShown.placeholder" enterkeyhint="done" />
          </ion-item>
          <event-time-fields v-if="draft.kind === 'event'" v-model="draft.event" />
        </ion-list>
        <ion-note v-if="addedTitle" class="added" role="status">“{{ addedTitle }}” 추가했습니다.</ion-note>
        <action-failure :message="failure" />
        <access-fields v-model:visibility="shared.visibility" v-model:allowed-user-ids="shared.allowedUserIds" :members="members" />
        <ion-list v-if="draft.kind === 'event'" inset>
          <event-detail-fields v-model="draft.event" :members="members" />
        </ion-list>
        <template v-else>
          <ion-list inset>
            <description-field v-model="draft.todo.description" label="설명" />
          </ion-list>
          <ion-list inset>
            <todo-plan-fields
              v-model:priority="draft.todo.priority"
              v-model:assignee-id="draft.todo.assigneeId"
              v-model:due="draft.todo.due"
              :members="members"
            />
            <todo-repeat-fields v-model="draft.todo.repeat" :due="draft.todo.due" />
          </ion-list>
        </template>
      </form>
    </ion-content>
  </ion-modal>
</template>

<style scoped>
.kinds { width: auto; margin: 8px 16px 16px; }
.added { display: block; margin: 0 20px 8px; font-size: 13px; }
</style>
