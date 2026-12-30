<script setup lang="ts">
import { computed } from 'vue';
import { IonInput, IonItem, IonNote, IonToggle } from '@ionic/vue';
import { lastingAllDay, startingAt, timeProblemOf, type EventForm } from './eventForm';

/** The rows that set when an event is, and tell why it cannot be then. Moving the start moves the end with it. */
const form = defineModel<EventForm>({ required: true });

const problem = computed(() => timeProblemOf(form.value));

function change(changed: Partial<EventForm>) {
  form.value = { ...form.value, ...changed };
}
</script>

<template>
  <ion-item>
    <ion-toggle :checked="form.allDay" @ion-change="form = lastingAllDay(form, $event.detail.checked)">종일</ion-toggle>
  </ion-item>
  <ion-item>
    <ion-input :value="form.startDay" label="시작" type="date" @ion-input="form = startingAt(form, $event.detail.value ?? '', form.startTime)" />
    <ion-input
      v-if="!form.allDay"
      :value="form.startTime"
      class="time"
      aria-label="시작 시각"
      type="time"
      @ion-input="form = startingAt(form, form.startDay, $event.detail.value ?? '')"
    />
  </ion-item>
  <ion-item>
    <ion-input :value="form.endDay" label="종료" type="date" :min="form.startDay" @ion-input="change({ endDay: $event.detail.value ?? '' })" />
    <ion-input
      v-if="!form.allDay"
      :value="form.endTime"
      class="time"
      aria-label="종료 시각"
      type="time"
      @ion-input="change({ endTime: $event.detail.value ?? '' })"
    />
  </ion-item>
  <ion-item v-if="problem" lines="none">
    <ion-note color="danger" class="problem" role="status">{{ problem }}</ion-note>
  </ion-item>
</template>

<style scoped>
.time { flex: none; width: auto; margin-inline-start: 8px; }
.problem { padding: 0 0 12px; font-size: 13px; }
</style>
