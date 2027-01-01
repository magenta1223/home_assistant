<script setup lang="ts">
import { ref } from 'vue';
import { IonButton, IonIcon, IonItem, IonItemDivider, IonLabel, IonList, IonPopover, IonRadio, IonRadioGroup } from '@ionic/vue';
import { filter } from 'ionicons/icons';
import type { HouseholdMember } from '../../api/household';

/** [heading] 아래에서 구성원 한 명을 고르는 필터 메뉴. 한 명을 고른 동안 버튼이 강조색으로 채워진다. */
defineProps<{ heading: string; members: HouseholdMember[] }>();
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
  <ion-button fill="clear" class="capsule" :class="{ chosen: member !== '' }" aria-label="필터" @click="openedBy = $event">
    <ion-icon slot="icon-only" :icon="filter" />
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
    </ion-list>
  </ion-popover>
</template>

<style scoped>
ion-button { width: 36px; }
.chosen { --background: var(--ion-color-primary); --color: var(--ion-color-primary-contrast); }
</style>
