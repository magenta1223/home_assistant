<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { keepPreviousData, useQuery } from '@tanstack/vue-query';
import { IonIcon, IonItem, IonLabel, IonList, IonListHeader, IonNote } from '@ionic/vue';
import { chevronDown, chevronUp } from 'ionicons/icons';
import LoadFailure from '../../layout/LoadFailure.vue';
import { findEvent, listOccurrences, type Occurrence } from '../../api/calendar';
import { isOutsideHousehold } from '../../api/household';
import { isNotFound } from '../../api/http';
import { listTodos, type Todo, type TodoStatus } from '../../api/todos';
import { dateOf } from '../../days';
import { failureMessage } from '../../format';
import { eventNotificationPath, useMarkOpenItemsRead } from '../../notifications/markOpenItemsRead';
import { notify } from '../../prompts';
import { CALENDAR_EVENTS_KEY, membersQuery } from '../../queries';
import NotificationOffer from '../schedule/NotificationOffer.vue';
import { pathOf } from '../schedule/scheduleSide';
import TodoRow from '../todo/TodoRow.vue';
import { TODOS_KEY } from '../todo/todoEdit';
import { OPEN_STATUSES, STATUSES } from '../todo/todoOptions';
import CalendarMonth from './CalendarMonth.vue';
import EventDetailModal, { type OpenedEvent } from './EventDetailModal.vue';
import OccurrenceRow from './OccurrenceRow.vue';
import { daysAfter, entryOfOccurrence, entryOfTodo, isOn, weeksOfMonth } from './calendarMonth';

/**
 * The events and the due todos of the household in one month, and those of the selected day below it; [member] is whose,
 * 'me' for the user and '' for everyone's. It loads them only while [active]. A notification opens it with the event it
 * tells of, and the day that is on, as ?event= and &day= in the address.
 */
const props = defineProps<{ active: boolean; today: string; member: string }>();
/** The day listed under the month, which is the month it is in. */
const selected = defineModel<string>({ required: true });

const route = useRoute();
const router = useRouter();
const showsOverdue = ref(false);
/** The event on the detail sheet, or null while that is closed. */
const opened = ref<OpenedEvent | null>(null);

const weeks = computed(() => weeksOfMonth(selected.value));
const period = computed(() => ({ from: weeks.value[0]![0]!, to: weeks.value.at(-1)![6]! }));
const isToday = computed(() => selected.value === props.today);

const { data: members, error: membersError, refetch: reloadMembers } = useQuery({ ...membersQuery, enabled: () => props.active });

const {
  data: occurrences, error: occurrencesError, isPlaceholderData: occurrencesOutdated, refetch: reloadOccurrences,
} = useQuery({
  queryKey: [...CALENDAR_EVENTS_KEY, period, () => props.member] as const,
  queryFn: ({ signal }) => listOccurrences({ ...period.value, participant: props.member }, signal),
  placeholderData: keepPreviousData,
  enabled: () => props.active,
});

const { data: dueTodos, error: todosError, isPlaceholderData: todosOutdated, refetch: reloadTodos } = useQuery({
  queryKey: [...TODOS_KEY, 'calendar', period, () => props.member] as const,
  queryFn: ({ signal }) => listDueTodos(STATUSES.map(({ value }) => value), { dueFrom: period.value.from, dueBy: period.value.to }, signal),
  placeholderData: keepPreviousData,
  enabled: () => props.active,
});

const { data: overdueTodos, error: overdueError, refetch: reloadOverdue } = useQuery({
  queryKey: [...TODOS_KEY, 'overdue', () => props.today, () => props.member] as const,
  queryFn: ({ signal }) => listDueTodos(OPEN_STATUSES, { dueBy: daysAfter(props.today, -1) }, signal),
  enabled: () => props.active && isToday.value,
});

function listDueTodos(statuses: TodoStatus[], due: { dueFrom?: string; dueBy: string }, signal: AbortSignal) {
  return listTodos({ statuses, assignee: props.member, title: '', topLevelOnly: false, ...due }, signal);
}

const error = computed(() => membersError.value ?? occurrencesError.value ?? todosError.value ?? overdueError.value);
const loading = computed(() => !occurrences.value || !dueTodos.value || occurrencesOutdated.value || todosOutdated.value);

// A caller in no household is sent to join one.
watch(error, (failure) => {
  if (isOutsideHousehold(failure)) router.replace('/family');
});

function reload() {
  reloadMembers();
  reloadOccurrences();
  reloadTodos();
  if (isToday.value) reloadOverdue();
}

/** Only todos due in the period were asked for, so each has a due day; the filter tells the type so. */
const shownTodos = computed(() => (dueTodos.value ?? []).filter((todo): todo is Todo & { due: string } => !!todo.due));
/** Closed todos come last, so they do not take the room in a day from those still to do. */
const entries = computed(() => [
  ...(occurrences.value ?? []).map(entryOfOccurrence),
  ...shownTodos.value.map(entryOfTodo).sort((one, other) => Number(one.closed) - Number(other.closed)),
]);

/** Those that last all day first, the others by when they start, as they are read. */
const occurrencesOfDay = computed(() => (occurrences.value ?? [])
  .filter((occurrence) => isOn(entryOfOccurrence(occurrence), selected.value))
  .sort((one, other) => Number(other.time.type === 'all-day') - Number(one.time.type === 'all-day')));
const todosOfDay = computed(() => shownTodos.value.filter((todo) => todo.due === selected.value));
/** One that was just completed stays in the answer until it is read again, but is no longer overdue. */
const overdue = computed(() => isToday.value ? (overdueTodos.value ?? []).filter((todo) => OPEN_STATUSES.includes(todo.status)) : []);
const isDayEmpty = computed(() => occurrencesOfDay.value.length + todosOfDay.value.length + overdue.value.length === 0);

const dayHeading = computed(() => {
  const day = dateOf(selected.value).toLocaleDateString('ko-KR', { month: 'long', day: 'numeric', weekday: 'long' });
  return isToday.value ? `${day} · 오늘` : day;
});

function openOccurrence(occurrence: Occurrence) {
  opened.value = { event: occurrence.event, day: entryOfOccurrence(occurrence).firstDay };
}

/** The event a notification asked for that can no longer be seen, and its day; null once another is asked for. */
const gone = ref<{ id: string; day: string } | null>(null);

useMarkOpenItemsRead(() => {
  if (!props.active) return [];
  return [
    ...(opened.value ? [eventNotificationPath(opened.value.event.id, opened.value.day)] : []),
    ...(gone.value ? [eventNotificationPath(gone.value.id, gone.value.day)] : []),
  ];
});

watch(() => route.path === pathOf('calendar') && route.query.event, async (id) => {
  const { day } = route.query;
  if (typeof id !== 'string' || typeof day !== 'string') return;
  selected.value = day;
  gone.value = null;
  // The address is the calendar's own again, so coming back to the page does not open the event once more.
  router.replace(pathOf('calendar'));
  try {
    opened.value = { event: await findEvent(id), day };
  } catch (failure) {
    if (isNotFound(failure)) gone.value = { id, day };
    notify(failureMessage(failure, { 404: '이 일정을 볼 수 없습니다. 삭제됐을 수 있습니다.' }), 'danger');
  }
}, { immediate: true });

function openTodo({ id }: Todo) {
  router.push({ path: pathOf('todos'), query: { id } });
}
</script>

<template>
  <div>
    <load-failure v-if="error && !isOutsideHousehold(error)" :message="failureMessage(error)" @retry="reload" />
    <calendar-month v-model="selected" :today="today" :weeks="weeks" :entries="entries" />

    <div class="lists">
      <ion-list inset>
        <ion-list-header><ion-label>{{ dayHeading }}</ion-label></ion-list-header>
        <occurrence-row
          v-for="occurrence in occurrencesOfDay"
          :key="entryOfOccurrence(occurrence).key"
          :occurrence="occurrence"
          :day="selected"
          :members="members ?? []"
          @open="openOccurrence(occurrence)"
        />
        <todo-row
          v-for="todo in todosOfDay"
          :key="todo.id"
          :todo="todo"
          :members="members ?? []"
          :parent-title="todo.parentTitle"
          @open="openTodo(todo)"
        />
        <template v-if="overdue.length > 0">
          <ion-item button lines="none" :detail="false" :aria-label="`지난 할 일 ${overdue.length}개 ${showsOverdue ? '접기' : '펼치기'}`" @click="showsOverdue = !showsOverdue">
            <ion-label color="danger">지난 할 일 {{ overdue.length }}개</ion-label>
            <ion-icon slot="end" :icon="showsOverdue ? chevronUp : chevronDown" aria-hidden="true" />
          </ion-item>
          <template v-if="showsOverdue">
            <todo-row
              v-for="todo in overdue"
              :key="todo.id"
              :todo="todo"
              :members="members ?? []"
              :parent-title="todo.parentTitle"
              @open="openTodo(todo)"
            />
          </template>
        </template>
        <ion-item v-if="isDayEmpty && !error" lines="none">
          <ion-note>{{ loading ? '불러오는 중…' : '일정과 할 일이 없습니다.' }}</ion-note>
        </ion-item>
      </ion-list>
      <notification-offer :active="active" />
    </div>

    <event-detail-modal :opened="opened" :members="members ?? []" @close="opened = null" />
  </div>
</template>

<style scoped>
/* The lists scroll clear of the floating add button. */
.lists { margin: 16px 0 88px; }
</style>
