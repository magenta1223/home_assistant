<script setup lang="ts">
import { ref } from 'vue';
import { IonButton, IonCheckbox, IonIcon, IonItem, IonList, IonPopover } from '@ionic/vue';
import { filterCircle, filterCircleOutline } from 'ionicons/icons';

/**
 * The filter menu of the todos: only the caller's todos, and closed todos shown too where [offersClosed]. The icon fills
 * while [filtering].
 */
defineProps<{ offersClosed: boolean; filtering: boolean }>();
const whose = defineModel<'all' | 'mine'>('whose', { required: true });
const includeClosed = defineModel<boolean>('includeClosed', { required: true });

const openedBy = ref<Event | null>(null);

function toggleMine() {
  whose.value = whose.value === 'mine' ? 'all' : 'mine';
  openedBy.value = null;
}

function toggleClosed() {
  includeClosed.value = !includeClosed.value;
  openedBy.value = null;
}
</script>

<template>
  <ion-button aria-label="필터" @click="openedBy = $event">
    <ion-icon slot="icon-only" :icon="filtering ? filterCircle : filterCircleOutline" />
  </ion-button>
  <ion-popover class="menu" :arrow="false" :is-open="openedBy !== null" :event="openedBy" @did-dismiss="openedBy = null">
    <ion-list lines="none">
      <ion-item>
        <ion-checkbox :checked="whose === 'mine'" justify="space-between" @ion-change="toggleMine">내 할 일만</ion-checkbox>
      </ion-item>
      <ion-item v-if="offersClosed">
        <ion-checkbox :checked="includeClosed" justify="space-between" @ion-change="toggleClosed">완료·취소 표시</ion-checkbox>
      </ion-item>
    </ion-list>
  </ion-popover>
</template>
