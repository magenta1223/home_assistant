<script setup lang="ts">
import { IonInput, IonItem, IonSelect, IonSelectOption } from '@ionic/vue';
import type { HouseholdMember } from '../../api/household';
import { PRIORITIES } from './todoOptions';
import type { TodoForm } from './todoForm';

/** The rows that set how much a todo matters, who does it and by when. */
defineProps<{ members: HouseholdMember[] }>();
const priority = defineModel<TodoForm['priority']>('priority', { required: true });
const assigneeId = defineModel<string>('assigneeId', { required: true });
const due = defineModel<string>('due', { required: true });
</script>

<template>
  <ion-item>
    <ion-select v-model="priority" label="우선순위" interface="popover">
      <ion-select-option v-for="option in PRIORITIES" :key="option.value" :value="option.value">{{ option.name }}</ion-select-option>
    </ion-select>
  </ion-item>
  <ion-item>
    <ion-select v-model="assigneeId" label="담당자" interface="popover">
      <ion-select-option value="">없음</ion-select-option>
      <ion-select-option v-for="member in members" :key="member.userId" :value="member.userId">{{ member.name }}</ion-select-option>
    </ion-select>
  </ion-item>
  <ion-item>
    <ion-input v-model="due" label="마감일" type="date" />
  </ion-item>
</template>
