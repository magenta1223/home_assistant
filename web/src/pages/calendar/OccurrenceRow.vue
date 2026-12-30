<script setup lang="ts">
import { computed } from 'vue';
import { IonIcon, IonItem, IonLabel } from '@ionic/vue';
import { repeat } from 'ionicons/icons';
import type { Occurrence } from '../../api/calendar';
import type { HouseholdMember } from '../../api/household';
import { whenOn } from './occurrenceTime';

/** One [occurrence] in the list of [day]: when it is that day, what it is, where and who takes part. A tap emits open. */
const props = defineProps<{ occurrence: Occurrence; day: string; members: HouseholdMember[] }>();
defineEmits<{ open: [] }>();

const details = computed(() => props.occurrence.event.details);
const when = computed(() => whenOn(props.occurrence.time, props.day));
const participants = computed(() => props.members
  .filter((member) => details.value.participantIds.includes(member.userId))
  .map((member) => member.name)
  .join(', '));
const meta = computed(() => [when.value.period, details.value.place, participants.value].filter(Boolean).join(' · '));
</script>

<template>
  <ion-item button lines="none" :detail="false" @click="$emit('open')">
    <span slot="start" class="when">{{ when.start }}</span>
    <ion-label class="ion-text-wrap">
      {{ details.title }}
      <ion-icon v-if="details.recurrence" class="repeats" :icon="repeat" role="img" aria-label="반복" />
      <p v-if="meta">{{ meta }}</p>
    </ion-label>
  </ion-item>
</template>

<style scoped>
.when {
  width: 48px;
  margin-inline-end: 12px;
  padding-inline-end: 8px;
  border-inline-end: 3px solid var(--ion-color-primary);
  color: var(--ion-color-medium);
  font-size: 13px;
}
.repeats { color: var(--ion-color-medium); font-size: 14px; vertical-align: -2px; }
</style>
