<script setup lang="ts">
import { computed } from 'vue';
import { IonInput, IonItem, IonLabel, IonNote, IonSelect, IonSelectOption } from '@ionic/vue';
import type { DayOfWeek } from '../../api/recurrence';
import { DAYS_OF_WEEK, dayOfYearOf, FREQUENCIES, frequencyOf, LONGEST_INTERVAL, repeatingBy, type RepeatChoice } from './repeatChoice';

/**
 * The rows that set how something on [day] repeats, which it cannot without a day. When it is [counted] from
 * the time before rather than on set days, there are no days to choose. The basis slot sits after the interval.
 */
const props = defineProps<{ day: string; counted?: boolean }>();
const choice = defineModel<RepeatChoice>({ required: true });

const frequency = computed(() => frequencyOf(choice.value, props.day));
const period = computed(() => FREQUENCIES.find((option) => option.value === frequency.value)?.period);
const dayOfYear = computed(() => dayOfYearOf(choice.value, props.day));

function change(changed: Partial<RepeatChoice>) {
  choice.value = { ...choice.value, ...changed };
}

function toggleDay(day: DayOfWeek) {
  const before = choice.value.daysOfWeek;
  const chosen = before.includes(day) ? before.filter((other) => other !== day) : [...before, day];
  change({ daysOfWeek: DAYS_OF_WEEK.map((option) => option.value).filter((value) => chosen.includes(value)) });
}
</script>

<template>
  <ion-item>
    <ion-select
      :value="frequency"
      label="반복"
      interface="popover"
      :disabled="!day"
      @ion-change="choice = repeatingBy(choice, $event.detail.value, day)"
    >
      <ion-select-option value="">안 함</ion-select-option>
      <ion-select-option v-for="option in FREQUENCIES" :key="option.value" :value="option.value">{{ option.name }}</ion-select-option>
    </ion-select>
  </ion-item>
  <template v-if="frequency">
    <ion-item>
      <ion-input
        :value="choice.interval"
        :label="`간격 (${period})`"
        type="number"
        inputmode="numeric"
        min="1"
        :max="LONGEST_INTERVAL"
        @ion-input="change({ interval: $event.detail.value ?? '' })"
      />
    </ion-item>
    <slot name="basis" />
    <ion-item v-if="!counted && frequency === 'WEEKLY'">
      <ion-label>요일</ion-label>
      <div slot="end" class="days">
        <button
          v-for="weekday in DAYS_OF_WEEK"
          :key="weekday.value"
          type="button"
          :aria-label="`${weekday.name}요일`"
          :aria-pressed="choice.daysOfWeek.includes(weekday.value)"
          @click="toggleDay(weekday.value)"
        >{{ weekday.name }}</button>
      </div>
    </ion-item>
    <ion-item v-if="!counted && frequency === 'MONTHLY'">
      <ion-select :value="choice.dayOfMonth" label="날짜" interface="popover" @ion-change="change({ dayOfMonth: $event.detail.value })">
        <ion-select-option v-for="dayOfMonth in 31" :key="dayOfMonth" :value="dayOfMonth">{{ dayOfMonth }}일</ion-select-option>
      </ion-select>
    </ion-item>
    <ion-item v-if="!counted && frequency === 'MONTHLY' && choice.dayOfMonth > 28" lines="none">
      <ion-note class="explanation">{{ choice.dayOfMonth }}일이 없는 달에는 말일에 반복합니다.</ion-note>
    </ion-item>
    <ion-item v-if="!counted && frequency === 'YEARLY'" lines="none">
      <ion-note class="explanation">매년 {{ dayOfYear.month }}월 {{ dayOfYear.dayOfMonth }}일에 맞춥니다.</ion-note>
    </ion-item>
  </template>
</template>

<style scoped>
.explanation { padding: 0 0 12px; font-size: 13px; }
.days { display: flex; gap: 4px; margin-inline-start: 8px; }
.days button {
  width: 32px;
  height: 32px;
  padding: 0;
  border: 0;
  border-radius: 50%;
  background: var(--ion-background-color-step-100, #e9e9eb);
  color: inherit;
  font: inherit;
  font-size: 13px;
  cursor: pointer;
}
.days button[aria-pressed="true"] { background: var(--ion-color-primary); color: var(--ion-color-primary-contrast); }
</style>
