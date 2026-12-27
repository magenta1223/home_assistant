<script setup lang="ts">
import { ref } from 'vue';
import {
  IonButton, IonCheckbox, IonIcon, IonItem, IonItemDivider, IonLabel, IonList, IonPopover, IonRadio, IonRadioGroup,
} from '@ionic/vue';
import { filterCircle, filterCircleOutline } from 'ionicons/icons';
import type { HouseholdMember } from '../../api/household';

/**
 * The filter menu of the todos: whose they are, and closed todos shown too where [offersClosed]. The icon fills while
 * [filtering].
 */
defineProps<{ members: HouseholdMember[]; offersClosed: boolean; filtering: boolean }>();
/** The member whose todos are shown, 'me' for the user; '' for everyone's. */
const assignee = defineModel<string>('assignee', { required: true });
const includeClosed = defineModel<boolean>('includeClosed', { required: true });

const openedBy = ref<Event | null>(null);

function chooseAssignee(chosen: string) {
  assignee.value = chosen;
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
      <ion-item-divider><ion-label>담당자</ion-label></ion-item-divider>
      <ion-radio-group :value="assignee" @ion-change="chooseAssignee($event.detail.value)">
        <ion-item><ion-radio value="">전체</ion-radio></ion-item>
        <ion-item><ion-radio value="me">나</ion-radio></ion-item>
        <ion-item v-for="member in members" :key="member.userId">
          <ion-radio :value="member.userId">{{ member.name }}</ion-radio>
        </ion-item>
      </ion-radio-group>
      <template v-if="offersClosed">
        <ion-item-divider><ion-label>상태</ion-label></ion-item-divider>
        <ion-item>
          <ion-checkbox :checked="includeClosed" justify="space-between" @ion-change="toggleClosed">완료·취소 표시</ion-checkbox>
        </ion-item>
      </template>
    </ion-list>
  </ion-popover>
</template>
