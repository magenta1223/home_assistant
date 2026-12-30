<script setup lang="ts">
import { IonCheckbox, IonItem, IonItemDivider, IonLabel } from '@ionic/vue';
import type { HouseholdMember } from '../../api/household';
import MemberFilterButton from '../schedule/MemberFilterButton.vue';

/**
 * The filter menu of the todos: whose they are, and closed todos shown too where [offersClosed]. The icon fills while
 * [filtering].
 */
defineProps<{ members: HouseholdMember[]; offersClosed: boolean; filtering: boolean }>();
/** The member whose todos are shown, 'me' for the user; '' for everyone's. */
const assignee = defineModel<string>('assignee', { required: true });
const includeClosed = defineModel<boolean>('includeClosed', { required: true });

function toggleClosed(closeMenu: () => void) {
  includeClosed.value = !includeClosed.value;
  closeMenu();
}
</script>

<template>
  <member-filter-button v-slot="{ close }" v-model="assignee" heading="담당자" :members="members" :filtering="filtering">
    <template v-if="offersClosed">
      <ion-item-divider><ion-label>상태</ion-label></ion-item-divider>
      <ion-item>
        <ion-checkbox :checked="includeClosed" justify="space-between" @ion-change="toggleClosed(close)">완료·취소 표시</ion-checkbox>
      </ion-item>
    </template>
  </member-filter-button>
</template>
