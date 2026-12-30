<script setup lang="ts">
import { IonItem, IonNote, IonSelect, IonSelectOption } from '@ionic/vue';
import RepeatFields from '../schedule/RepeatFields.vue';
import type { TodoRepeatChoice } from './todoRepeat';

/** The rows that set how a todo due on [due] repeats, on set days or counted from the day it is completed; without a due day it cannot. */
defineProps<{ due: string }>();
const choice = defineModel<TodoRepeatChoice>({ required: true });
</script>

<template>
  <repeat-fields
    :model-value="choice"
    :day="due"
    :counted="choice.basis === 'COMPLETION'"
    @update:model-value="choice = { ...choice, ...$event }"
  >
    <template #basis>
      <ion-item>
        <ion-select :value="choice.basis" label="다음 날짜" interface="popover" @ion-change="choice = { ...choice, basis: $event.detail.value }">
          <ion-select-option value="SCHEDULE">원래 일정 기준</ion-select-option>
          <ion-select-option value="COMPLETION">완료한 날 기준</ion-select-option>
        </ion-select>
      </ion-item>
    </template>
  </repeat-fields>
  <ion-item v-if="!due" lines="none">
    <ion-note class="explanation">마감일을 정하면 반복할 수 있습니다.</ion-note>
  </ion-item>
</template>

<style scoped>
.explanation { padding: 0 0 12px; font-size: 13px; }
</style>
