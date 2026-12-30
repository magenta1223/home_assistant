<script setup lang="ts">
import { IonCheckbox, IonItem, IonLabel, IonList, IonListHeader, IonSelect, IonSelectOption } from '@ionic/vue';
import type { HouseholdMember } from '../../api/household';
import type { AccessChoice } from './accessChoice';

/** Who may see what the form holds: the whole household, or the ticked members. */
defineProps<{ members: HouseholdMember[] }>();
const visibility = defineModel<AccessChoice['visibility']>('visibility', { required: true });
const allowedUserIds = defineModel<string[]>('allowedUserIds', { required: true });

function toggleAllowed(userId: string, allowed: boolean) {
  allowedUserIds.value = allowed ? [...allowedUserIds.value, userId].sort() : allowedUserIds.value.filter((id) => id !== userId);
}
</script>

<template>
  <ion-list inset>
    <ion-list-header><ion-label>공개 (필수)</ion-label></ion-list-header>
    <ion-item>
      <ion-select v-model="visibility" label="볼 수 있는 사람" placeholder="선택하세요" interface="popover">
        <ion-select-option value="HOUSEHOLD">가족 전체</ion-select-option>
        <ion-select-option value="RESTRICTED">선택한 구성원</ion-select-option>
      </ion-select>
    </ion-item>
    <template v-if="visibility === 'RESTRICTED'">
      <ion-item v-for="member in members" :key="member.userId">
        <ion-checkbox
          :checked="allowedUserIds.includes(member.userId)"
          @ion-change="toggleAllowed(member.userId, $event.detail.checked)"
        >{{ member.name }}</ion-checkbox>
      </ion-item>
    </template>
  </ion-list>
</template>
