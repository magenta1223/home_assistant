<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { keepPreviousData, useQuery } from '@tanstack/vue-query';
import { IonButton, IonIcon, IonItem, IonLabel, IonList, IonListHeader, IonNote } from '@ionic/vue';
import { chevronDown, chevronUp } from 'ionicons/icons';
import LoadFailure from '../../layout/LoadFailure.vue';
import PageLayout from '../../layout/PageLayout.vue';
import { findEvent, listOccurrences, type Occurrence } from '../../api/calendar';
import { isOutsideHousehold } from '../../api/household';
import { listTodos, type Todo } from '../../api/todos';
import { dateOf } from '../../days';
import { failureMessage } from '../../format';
import { notify } from '../../prompts';
import { CALENDAR_EVENTS_KEY, membersQuery } from '../../queries';
import { useToday } from '../../today';
import { useViewActive } from '../../viewActive';
import AddButton from '../schedule/AddButton.vue';
import MemberFilterButton from '../schedule/MemberFilterButton.vue';
import NotificationOffer from '../schedule/NotificationOffer.vue';
import ScheduleSwitch from '../schedule/ScheduleSwitch.vue';
import { pathOf } from '../schedule/scheduleSide';
import TodoRow from '../todo/TodoRow.vue';
import { TODOS_KEY } from '../todo/todoEdit';
import { OPEN_STATUSES } from '../todo/todoOptions';
import CalendarMonth from './CalendarMonth.vue';
import EventDetailModal, { type OpenedEvent } from './EventDetailModal.vue';
import OccurrenceRow from './OccurrenceRow.vue';
import { daysAfter, entryOfOccurrence, entryOfTodo, isOn, weeksOfMonth } from './calendarMonth';

/**
 * The events and the due todos of the household in one month, and those of the selected day below it. A notification opens
 * it with the event it tells of, and the day that is on, as ?event= and &day= in the address.
 */
const route = useRoute();
const router = useRouter();
const active = useViewActive();
const today = useToday();
/** The day listed under the month, which is the month it is in. */
const selected = ref(today.value);
/** The member whose events and todos are shown, 'me' for the user; '' for everyone's. */
const member = ref('');
const showsOverdue = ref(false);
/** The event on the detail sheet, or null while that is closed. */
const opened = ref<OpenedEvent | null>(null);

const weeks = computed(() => weeksOfMonth(selected.value));
const period = computed(() => ({ from: weeks.value[0]![0]!, to: weeks.value.at(-1)![6]! }));
const isToday = computed(() => selected.value === today.value);

const { data: members, error: membersError, refetch: reloadMembers } = useQuery({ ...membersQuery, enabled: active });

const {
  data: occurrences, error: occurrencesError, isPlaceholderData: occurrencesOutdated, refetch: reloadOccurrences,
} = useQuery({
  queryKey: [...CALENDAR_EVENTS_KEY, period, member] as const,
  queryFn: ({ signal }) => listOccurrences({ ...period.value, participant: member.value }, signal),
  placeholderData: keepPreviousData,
  enabled: active,
});

const { data: dueTodos, error: todosError, isPlaceholderData: todosOutdated, refetch: reloadTodos } = useQuery({
  queryKey: [...TODOS_KEY, 'calendar', period, member] as const,
  queryFn: ({ signal }) => listOpenTodos({ dueFrom: period.value.from, dueBy: period.value.to }, signal),
  placeholderData: keepPreviousData,
  enabled: active,
});

const { data: overdueTodos, error: overdueError, refetch: reloadOverdue } = useQuery({
  queryKey: [...TODOS_KEY, 'overdue', today, member] as const,
  queryFn: ({ signal }) => listOpenTodos({ dueBy: daysAfter(today.value, -1) }, signal),
  enabled: () => active.value && isToday.value,
});

function listOpenTodos(due: { dueFrom?: string; dueBy: string }, signal: AbortSignal) {
  return listTodos({ statuses: OPEN_STATUSES, assignee: member.value, title: '', topLevelOnly: false, ...due }, signal);
}

/** One that was just completed stays in the answer until it is read again, but not on the calendar. */
function stillOpen(todos: Todo[] | undefined): Todo[] {
  return (todos ?? []).filter((todo) => OPEN_STATUSES.includes(todo.status));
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
const shownTodos = computed(() => stillOpen(dueTodos.value).filter((todo): todo is Todo & { due: string } => !!todo.due));
const entries = computed(() => [
  ...(occurrences.value ?? []).map(entryOfOccurrence),
  ...shownTodos.value.map(entryOfTodo),
]);

/** Those that last all day first, the others by when they start, as they are read. */
const occurrencesOfDay = computed(() => (occurrences.value ?? [])
  .filter((occurrence) => isOn(entryOfOccurrence(occurrence), selected.value))
  .sort((one, other) => Number(other.time.type === 'all-day') - Number(one.time.type === 'all-day')));
const todosOfDay = computed(() => shownTodos.value.filter((todo) => todo.due === selected.value));
const overdue = computed(() => isToday.value ? stillOpen(overdueTodos.value) : []);
const isDayEmpty = computed(() => occurrencesOfDay.value.length + todosOfDay.value.length + overdue.value.length === 0);

const dayHeading = computed(() => {
  const day = dateOf(selected.value).toLocaleDateString('ko-KR', { month: 'long', day: 'numeric', weekday: 'long' });
  return isToday.value ? `${day} · 오늘` : day;
});

function openOccurrence(occurrence: Occurrence) {
  opened.value = { event: occurrence.event, day: entryOfOccurrence(occurrence).firstDay };
}

watch(() => route.path === pathOf('calendar') && route.query.event, async (id) => {
  const { day } = route.query;
  if (typeof id !== 'string' || typeof day !== 'string') return;
  selected.value = day;
  // The address is the calendar's own again, so coming back to the page does not open the event once more.
  router.replace(pathOf('calendar'));
  try {
    opened.value = { event: await findEvent(id), day };
  } catch (failure) {
    notify(failureMessage(failure, { 404: '이 일정을 볼 수 없습니다. 삭제됐을 수 있습니다.' }), 'danger');
  }
}, { immediate: true });

function openTodo({ id }: Todo) {
  router.push({ path: pathOf('todos'), query: { id } });
}
</script>

<template>
  <page-layout title="일정">
    <template #actions>
      <ion-button :disabled="isToday" @click="selected = today">오늘</ion-button>
      <member-filter-button v-model="member" heading="구성원" :members="members ?? []" :filtering="member !== ''" />
    </template>

    <schedule-switch side="calendar" />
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

    <add-button kind="event" :day="selected" :members="members" />
    <event-detail-modal :opened="opened" :members="members ?? []" @close="opened = null" />
  </page-layout>
</template>

<style scoped>
/* The lists scroll clear of the floating add button. */
.lists { margin: 16px 0 88px; }
</style>
