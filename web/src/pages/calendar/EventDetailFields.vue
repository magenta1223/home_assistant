<script setup lang="ts">
import { computed } from 'vue';
import { IonInput, IonItem, IonSelect, IonSelectOption, IonTextarea } from '@ionic/vue';
import type { HouseholdMember } from '../../api/household';
import RepeatFields from '../schedule/RepeatFields.vue';
import { frequencyOf } from '../schedule/repeatChoice';
import type { EventForm } from './eventForm';

/** The rows that set where an event is, who takes part, how it repeats and what else to know of it. */
const props = defineProps<{ members: HouseholdMember[] }>();
const form = defineModel<EventForm>({ required: true });

/** Those who take part but left the household, listed so they can be taken out. */
const departedIds = computed(() => form.value.participantIds
  .filter((id) => !props.members.some((member) => member.userId === id)));

function change(changed: Partial<EventForm>) {
  form.value = { ...form.value, ...changed };
}
</script>

<template>
  <ion-item>
    <ion-input :value="form.place" label="장소" placeholder="없음" class="ion-text-end" :maxlength="200" @ion-input="change({ place: $event.detail.value ?? '' })" />
  </ion-item>
  <ion-item>
    <ion-select
      :value="form.participantIds"
      label="참석자"
      placeholder="없음"
      multiple
      interface="popover"
      @ion-change="change({ participantIds: $event.detail.value })"
    >
      <ion-select-option v-for="member in members" :key="member.userId" :value="member.userId">{{ member.name }}</ion-select-option>
      <ion-select-option v-for="id in departedIds" :key="id" :value="id">나간 구성원</ion-select-option>
    </ion-select>
  </ion-item>
  <repeat-fields :model-value="form.repeat" :day="form.startDay" @update:model-value="change({ repeat: $event })" />
  <ion-item v-if="frequencyOf(form.repeat, form.startDay)">
    <ion-input :value="form.until" label="반복 종료일 (선택)" type="date" :min="form.startDay" @ion-input="change({ until: $event.detail.value ?? '' })" />
  </ion-item>
  <ion-item>
    <ion-textarea :value="form.memo" label="메모" label-placement="stacked" :maxlength="4000" auto-grow @ion-input="change({ memo: $event.detail.value ?? '' })" />
  </ion-item>
</template>
