<script setup lang="ts">
import { IonLabel, IonSegment, IonSegmentButton, useIonRouter, type SegmentCustomEvent } from '@ionic/vue';
import { pathOf, rememberSide, SIDES, type ScheduleSide } from './scheduleSide';

/** Switches between the calendar and the todos; [side] is the one this page shows. */
defineProps<{ side: ScheduleSide }>();

const router = useIonRouter();

/** Opens the chosen side in place of this one, so that tapping the tab again, which goes back to its first page, stays here. */
function open({ detail }: SegmentCustomEvent) {
  const chosen = detail.value as ScheduleSide;
  rememberSide(chosen);
  router.navigate(pathOf(chosen), 'none', 'replace');
}
</script>

<template>
  <ion-segment :value="side" class="sides" aria-label="일정 화면" @ion-change="open">
    <ion-segment-button v-for="option in SIDES" :key="option.value" :value="option.value">
      <ion-label>{{ option.name }}</ion-label>
    </ion-segment-button>
  </ion-segment>
</template>

<style scoped>
.sides { width: auto; margin: 0 16px 8px; }
</style>
