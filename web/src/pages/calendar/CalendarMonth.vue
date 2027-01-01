<script setup lang="ts">
import { computed } from 'vue';
import { IonButton, IonIcon } from '@ionic/vue';
import { chevronBack, chevronForward } from 'ionicons/icons';
import { dateOf } from '../../days';
import { DAYS_OF_WEEK } from '../schedule/repeatChoice';
import { firstOfMonth, isInMonthOf, isOn, LANES, layoutWeek, type CalendarEntry } from './calendarMonth';

/**
 * The month of the selected day in [weeks], with the titles of [entries] in its days. Tapping a day selects it, and with it
 * the month it is in.
 */
const props = defineProps<{ today: string; weeks: string[][]; entries: CalendarEntry[] }>();
const selected = defineModel<string>({ required: true });

const heading = computed(() => dateOf(selected.value).toLocaleDateString('ko-KR', { year: 'numeric', month: 'long' }));
const layouts = computed(() => props.weeks.map((days) => ({ days, ...layoutWeek(days, props.entries) })));

/** Selects today when it is in the month [months] away, or else the first day of that month. */
function turn(months: number) {
  const first = firstOfMonth(selected.value, months);
  selected.value = isInMonthOf(props.today, first) ? props.today : first;
}

/** What a screen reader says of a day, as the titles in it are left out. */
function labelOf(day: string): string {
  const name = dateOf(day).toLocaleDateString('ko-KR', { month: 'long', day: 'numeric', weekday: 'long' });
  const events = props.entries.filter((entry) => entry.kind === 'event' && isOn(entry, day)).length;
  const todos = props.entries.filter((entry) => entry.kind === 'todo' && isOn(entry, day)).length;
  return [name, events > 0 && `일정 ${events}개`, todos > 0 && `할 일 ${todos}개`].filter(Boolean).join(', ');
}
</script>

<template>
  <section class="month" :style="{ '--lanes': LANES }">
    <header>
      <ion-button fill="clear" aria-label="이전 달" @click="turn(-1)"><ion-icon slot="icon-only" :icon="chevronBack" /></ion-button>
      <h2 aria-live="polite">{{ heading }}</h2>
      <ion-button fill="clear" aria-label="다음 달" @click="turn(1)"><ion-icon slot="icon-only" :icon="chevronForward" /></ion-button>
    </header>
    <div class="weekdays" aria-hidden="true">
      <span v-for="weekday in DAYS_OF_WEEK" :key="weekday.value">{{ weekday.name }}</span>
    </div>
    <div v-for="{ days, placed, hiddenCounts } in layouts" :key="days[0]" class="week">
      <button
        v-for="(day, column) in days"
        :key="day"
        type="button"
        class="day"
        :class="{ today: day === today, outside: !isInMonthOf(day, selected) }"
        :style="{ gridColumn: column + 1 }"
        :aria-label="labelOf(day)"
        :aria-pressed="day === selected"
        :aria-current="day === today ? 'date' : undefined"
        @click="selected = day"
      ><span class="number">{{ dateOf(day).getDate() }}</span></button>
      <span
        v-for="{ entry, lane, column, span } in placed"
        :key="entry.key"
        class="entry"
        :class="[entry.kind, { closed: entry.closed, continued: entry.firstDay < days[0]!, continues: entry.lastDay > days[6]! }]"
        :style="{ gridColumn: `${column + 1} / span ${span}`, gridRow: lane + 2 }"
        aria-hidden="true"
      >{{ entry.title }}</span>
      <template v-for="(count, column) in hiddenCounts" :key="column">
        <span v-if="count > 0" class="more" :style="{ gridColumn: column + 1, gridRow: LANES + 1 }" aria-hidden="true">+{{ count }}</span>
      </template>
    </div>
    <p class="legend" aria-hidden="true">
      <span><i class="entry event" />일정</span>
      <span><i class="entry todo" />할 일 마감</span>
    </p>
  </section>
</template>

<style scoped>
.month { margin: 0 8px; }
header { display: flex; align-items: center; justify-content: space-between; }
h2 { margin: 0; font-size: 17px; font-weight: 600; }
.weekdays { display: grid; grid-template-columns: repeat(7, 1fr); color: var(--ion-color-medium); font-size: 11px; text-align: center; }
/* The day buttons lie under the entries of their week and take the taps on them. */
.week {
  display: grid;
  grid-template-rows: 24px repeat(var(--lanes), 16px);
  grid-template-columns: repeat(7, minmax(0, 1fr));
  row-gap: 2px;
  padding-bottom: 4px;
  border-top: 1px solid var(--ion-background-color-step-150, #dcdce0);
}
.day {
  display: flex;
  grid-row: 1 / -1;
  align-items: flex-start;
  justify-content: center;
  margin-bottom: -2px;
  padding: 3px 0 0;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: inherit;
  font: inherit;
  font-size: 13px;
  cursor: pointer;
}
.day[aria-pressed="true"] { background: var(--ion-item-background); box-shadow: inset 0 0 0 1.5px var(--ion-color-primary); }
.number { min-width: 20px; border-radius: 10px; line-height: 20px; }
.outside { color: var(--ion-color-medium); }
.today .number { background: var(--ion-color-primary); color: var(--ion-color-primary-contrast); font-weight: 600; }
.entry, .more { height: 16px; margin: 0 2px; font-size: 10px; line-height: 16px; pointer-events: none; }
.entry { padding: 0 3px; overflow: hidden; border-radius: 4px; white-space: nowrap; }
.event { background: rgba(var(--ion-color-primary-rgb), .2); }
.todo { box-shadow: inset 0 0 0 1px var(--ion-color-warning); }
.closed { color: var(--ion-color-medium); text-decoration: line-through; }
.continued { margin-left: 0; border-start-start-radius: 0; border-end-start-radius: 0; }
.continues { margin-right: 0; border-start-end-radius: 0; border-end-end-radius: 0; }
.more { color: var(--ion-color-medium); text-align: center; }
.legend { display: flex; gap: 14px; margin: 6px 8px 0; color: var(--ion-color-medium); font-size: 11px; }
.legend span { display: flex; align-items: center; gap: 5px; }
.legend .entry { width: 14px; height: 10px; margin: 0; }
</style>
