<script setup lang="ts">
import { ref } from 'vue';
import { IonButton, IonIcon, IonItem, IonItemDivider, IonLabel, IonList, IonPopover, IonRadio, IonRadioGroup } from '@ionic/vue';
import { filterCircle, filterCircleOutline } from 'ionicons/icons';
import type { HouseholdMember } from '../../api/household';

/**
 * A filter menu that chooses one member under [heading], with more filters in the default slot, which can close the menu.
 * The icon fills while [filtering].
 */
defineProps<{ heading: string; members: HouseholdMember[]; filtering: boolean }>();
/** The chosen member, 'me' for the user; '' for everyone. */
const member = defineModel<string>({ required: true });

const openedBy = ref<Event | null>(null);

function choose(chosen: string) {
  member.value = chosen;
  close();
}

function close() {
  openedBy.value = null;
}
</script>

<template>
  <ion-button aria-label="필터" @click="openedBy = $event">
    <ion-icon slot="icon-only" :icon="filtering ? filterCircle : filterCircleOutline" />
  </ion-button>
  <ion-popover class="menu" :arrow="false" :is-open="openedBy !== null" :event="openedBy" @did-dismiss="close">
    <ion-list lines="none">
      <ion-item-divider><ion-label>{{ heading }}</ion-label></ion-item-divider>
      <ion-radio-group :value="member" @ion-change="choose($event.detail.value)">
        <ion-item><ion-radio value="">전체</ion-radio></ion-item>
        <ion-item><ion-radio value="me">나</ion-radio></ion-item>
        <ion-item v-for="option in members" :key="option.userId">
          <ion-radio :value="option.userId">{{ option.name }}</ion-radio>
        </ion-item>
      </ion-radio-group>
      <slot :close="close" />
    </ion-list>
  </ion-popover>
</template>
