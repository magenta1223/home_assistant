<script setup lang="ts">
import { computed } from 'vue';
import { IonInput, IonItem, IonLabel, IonNote, IonSelect, IonSelectOption } from '@ionic/vue';
import type { DayOfWeek } from '../../api/todos';
import { DAYS_OF_WEEK, dayOfYearOf, FREQUENCIES, frequencyOf, LONGEST_INTERVAL, repeatingBy, type RepeatChoice } from './todoRepeat';

/** The rows that set how a todo due on [due] repeats; one without a due day cannot, and is told why. */
const props = defineProps<{ due: string }>();
const choice = defineModel<RepeatChoice>({ required: true });

const frequency = computed(() => frequencyOf(choice.value, props.due));
const period = computed(() => FREQUENCIES.find((option) => option.value === frequency.value)?.period);
const dayOfYear = computed(() => dayOfYearOf(choice.value, props.due));
const onSchedule = computed(() => choice.value.basis === 'SCHEDULE');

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
      :disabled="!due"
      @ion-change="choice = repeatingBy(choice, $event.detail.value, due)"
    >
      <ion-select-option value="">안 함</ion-select-option>
      <ion-select-option v-for="option in FREQUENCIES" :key="option.value" :value="option.value">{{ option.name }}</ion-select-option>
    </ion-select>
  </ion-item>
  <ion-item v-if="!due" lines="none">
    <ion-note class="explanation">마감일을 정하면 반복할 수 있습니다.</ion-note>
  </ion-item>
  <template v-else-if="frequency">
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
    <ion-item>
      <ion-select :value="choice.basis" label="다음 날짜" interface="popover" @ion-change="change({ basis: $event.detail.value })">
        <ion-select-option value="SCHEDULE">원래 일정 기준</ion-select-option>
        <ion-select-option value="COMPLETION">완료한 날 기준</ion-select-option>
      </ion-select>
    </ion-item>
    <ion-item v-if="onSchedule && frequency === 'WEEKLY'">
      <ion-label>요일</ion-label>
      <div slot="end" class="days">
        <button
          v-for="day in DAYS_OF_WEEK"
          :key="day.value"
          type="button"
          :aria-label="`${day.name}요일`"
          :aria-pressed="choice.daysOfWeek.includes(day.value)"
          @click="toggleDay(day.value)"
        >{{ day.name }}</button>
      </div>
    </ion-item>
    <ion-item v-if="onSchedule && frequency === 'MONTHLY'">
      <ion-select :value="choice.dayOfMonth" label="날짜" interface="popover" @ion-change="change({ dayOfMonth: $event.detail.value })">
        <ion-select-option v-for="day in 31" :key="day" :value="day">{{ day }}일</ion-select-option>
      </ion-select>
    </ion-item>
    <ion-item v-if="onSchedule && frequency === 'MONTHLY' && choice.dayOfMonth > 28" lines="none">
      <ion-note class="explanation">{{ choice.dayOfMonth }}일이 없는 달에는 말일에 반복합니다.</ion-note>
    </ion-item>
    <ion-item v-if="onSchedule && frequency === 'YEARLY'" lines="none">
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
  background: var(--ion-color-step-100, #e9e9eb);
  color: inherit;
  font: inherit;
  font-size: 13px;
  cursor: pointer;
}
.days button[aria-pressed="true"] { background: var(--ion-color-primary); color: var(--ion-color-primary-contrast); }
</style>
