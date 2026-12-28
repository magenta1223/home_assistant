<script setup lang="ts">
import { ref } from 'vue';
import { IonInput, IonItem, IonLabel, IonSelect, IonSelectOption } from '@ionic/vue';
import type { HouseholdMember } from '../../api/household';
import { PRIORITIES } from './todoOptions';
import type { TodoForm } from './todoForm';

/** The rows that set how much a todo matters, who does it and by when. The assignee-action slot sits in the assignee row. */
defineProps<{ members: HouseholdMember[] }>();
const priority = defineModel<TodoForm['priority']>('priority', { required: true });
const assigneeId = defineModel<string>('assigneeId', { required: true });
const due = defineModel<string>('due', { required: true });
const assigneeSelect = ref<InstanceType<typeof IonSelect> | null>(null);
</script>

<template>
  <ion-item>
    <ion-select v-model="priority" label="우선순위" interface="popover">
      <ion-select-option v-for="option in PRIORITIES" :key="option.value" :value="option.value">{{ option.name }}</ion-select-option>
    </ion-select>
  </ion-item>
  <ion-item>
    <ion-label @click="assigneeSelect?.$el.open($event)">담당자</ion-label>
    <slot name="assignee-action" />
    <ion-select ref="assigneeSelect" v-model="assigneeId" class="assignee" aria-label="담당자" interface="popover">
      <ion-select-option value="">없음</ion-select-option>
      <ion-select-option v-for="member in members" :key="member.userId" :value="member.userId">{{ member.name }}</ion-select-option>
    </ion-select>
  </ion-item>
  <ion-item>
    <ion-input v-model="due" label="마감일" type="date" />
  </ion-item>
</template>

<style scoped>
/* As wide as the assignee's name, which leaves the rest of the row to the label and the action. */
.assignee {
  flex: none;
  width: auto;
  max-width: 60%;
}
</style>
