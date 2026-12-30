<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { useQuery } from '@tanstack/vue-query';
import { IonButton } from '@ionic/vue';
import PageLayout from '../../layout/PageLayout.vue';
import { resendPushSubscription } from '../../api/push';
import { membersQuery } from '../../queries';
import { useToday } from '../../today';
import { useViewActive } from '../../viewActive';
import CalendarSide from '../calendar/CalendarSide.vue';
import TodoSide from '../todo/TodoSide.vue';
import AddButton from './AddButton.vue';
import MemberFilterButton from './MemberFilterButton.vue';
import ScheduleSwitch from './ScheduleSwitch.vue';
import { lastSide, SIDES, type ScheduleSide } from './scheduleSide';

/**
 * The schedule tab: the calendar and the todos, one shown at a time as the address tells. Both stay on the page, so
 * switching keeps what each has loaded, its filter and the day selected.
 */
const route = useRoute();
const active = useViewActive();
const today = useToday();
/** The side on screen, which stays as it was while another tab is open. */
const side = computed<ScheduleSide>((previous) =>
  SIDES.find((option) => option.path === route.path)?.value ?? previous ?? lastSide());
/** The day listed under the month of the calendar, which is the month it is in. */
const selectedDay = ref(today.value);
/** The member whose events and todos the calendar shows, 'me' for the user; '' for everyone's. */
const calendarMember = ref('');
/** The member whose todos the todo side shows, 'me' for the user; '' for everyone's. */
const todoMember = ref('');
const layout = ref<InstanceType<typeof PageLayout> | null>(null);

const { data: members } = useQuery({ ...membersQuery, enabled: active });

watch(side, () => layout.value?.scrollToTop());

onMounted(resendPushSubscription);
</script>

<template>
  <page-layout ref="layout" title="일정">
    <template #actions>
      <template v-if="side === 'calendar'">
        <ion-button :disabled="selectedDay === today" @click="selectedDay = today">오늘</ion-button>
        <member-filter-button v-model="calendarMember" heading="구성원" :members="members ?? []" />
      </template>
      <member-filter-button v-else v-model="todoMember" heading="담당자" :members="members ?? []" />
    </template>

    <div class="schedule">
      <schedule-switch :side="side" />
      <div class="shown-sides">
        <transition name="left-side">
          <calendar-side v-show="side === 'calendar'" v-model="selectedDay" :active="active && side === 'calendar'" :today="today" :member="calendarMember" />
        </transition>
        <transition name="right-side">
          <todo-side v-show="side === 'todos'" :active="active && side === 'todos'" :assignee="todoMember" />
        </transition>
      </div>
    </div>

    <add-button v-if="side === 'calendar'" kind="event" :day="selectedDay" :members="members" />
    <add-button v-else kind="todo" day="" :members="members" />
  </page-layout>
</template>

<style scoped>
/* Both sides take the height left on the page, which the board fills. */
.schedule { display: flex; flex-direction: column; min-height: 100%; }
/* The sides lie in one cell, so that one slides out as the other slides in, the way the switch above them moves. */
.shown-sides { flex: 1 0 auto; display: grid; grid-template-columns: 100%; }
.shown-sides > * { grid-area: 1 / 1; }
.left-side-enter-active, .left-side-leave-active, .right-side-enter-active, .right-side-leave-active { transition: transform .3s ease; }
.left-side-enter-from, .left-side-leave-to { transform: translateX(-100%); }
.right-side-enter-from, .right-side-leave-to { transform: translateX(100%); }
</style>
