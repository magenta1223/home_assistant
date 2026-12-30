<script setup lang="ts">
import { ref } from 'vue';
import { IonFab, IonFabButton, IonIcon } from '@ionic/vue';
import { add } from 'ionicons/icons';
import type { HouseholdMember } from '../../api/household';
import AddModal from './AddModal.vue';

/** The floating button that opens the sheet to add an event or a todo, starting with a [kind] on [day]. */
defineProps<{ kind: 'event' | 'todo'; day: string; members: HouseholdMember[] | undefined }>();

const adding = ref(false);
</script>

<template>
  <ion-fab slot="fixed" vertical="bottom" horizontal="end">
    <ion-fab-button aria-label="새로 추가" :disabled="!members" @click="adding = true">
      <ion-icon :icon="add" />
    </ion-fab-button>
  </ion-fab>
  <add-modal :open="adding" :kind="kind" :day="day" :members="members ?? []" @close="adding = false" />
</template>
