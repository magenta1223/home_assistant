<script setup lang="ts">
import { computed, ref } from 'vue';
import { IonButton, IonIcon, IonItem, IonList, IonPopover } from '@ionic/vue';
import { checkmark, filterCircle, filterCircleOutline } from 'ionicons/icons';

/** The filter menu of the todo list: only the caller's todos, and closed todos shown too. The icon fills while any is on. */
const whose = defineModel<'all' | 'mine'>('whose', { required: true });
const includeClosed = defineModel<boolean>('includeClosed', { required: true });

const openedBy = ref<Event | null>(null);
const filtering = computed(() => whose.value === 'mine' || includeClosed.value);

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
      <ion-item button :detail="false" @click="toggleMine">
        <ion-icon slot="start" :icon="checkmark" :class="{ unchecked: whose !== 'mine' }" />내 할 일만
      </ion-item>
      <ion-item button :detail="false" @click="toggleClosed">
        <ion-icon slot="start" :icon="checkmark" :class="{ unchecked: !includeClosed }" />완료·취소 표시
      </ion-item>
    </ion-list>
  </ion-popover>
</template>

<style scoped>
/* An unchecked row keeps the checkmark's room, so the labels line up as in an iOS menu. */
.unchecked { visibility: hidden; }
</style>
