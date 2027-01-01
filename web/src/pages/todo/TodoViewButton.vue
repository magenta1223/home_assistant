<script setup lang="ts">
import { ref } from 'vue';
import { IonButton, IonIcon, IonItem, IonList, IonPopover, IonRadio, IonRadioGroup } from '@ionic/vue';
import { chevronDown } from 'ionicons/icons';
import { VIEWS, type TodoView } from './todoView';

/** Tells how the todos are shown, and opens a menu to choose another way. */
const view = defineModel<TodoView>({ required: true });

const openedBy = ref<Event | null>(null);

function choose(chosen: TodoView) {
  view.value = chosen;
  openedBy.value = null;
}
</script>

<template>
  <ion-button fill="clear" class="capsule" @click="openedBy = $event">
    보기: {{ VIEWS.find((option) => option.value === view)?.name }}
    <ion-icon slot="end" :icon="chevronDown" aria-hidden="true" />
  </ion-button>
  <ion-popover class="menu" :arrow="false" :is-open="openedBy !== null" :event="openedBy" @did-dismiss="openedBy = null">
    <ion-list lines="none">
      <ion-radio-group :value="view" @ion-change="choose($event.detail.value)">
        <ion-item v-for="option in VIEWS" :key="option.value"><ion-radio :value="option.value">{{ option.name }}</ion-radio></ion-item>
      </ion-radio-group>
    </ion-list>
  </ion-popover>
</template>
