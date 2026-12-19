<script setup lang="ts">
import { ref } from 'vue';
import { IonButton, IonIcon, IonItem, IonLabel, IonList, IonPopover } from '@ionic/vue';
import { personCircleOutline } from 'ionicons/icons';
import { hasSession, logout } from '../api/auth';
import { isHouseholdAdmin } from '../api/household';

/** The account menu: logout while the session is valid, and the admin page for a household admin. */
const menu = ref<{ event: Event; signedIn: boolean; admin: boolean } | null>(null);

async function openMenu(event: Event) {
  const [signedIn, admin] = await Promise.all([hasSession(), isHouseholdAdmin()]);
  menu.value = { event, signedIn, admin };
}

async function logoutAndReload() {
  await logout();
  window.location.reload();
}
</script>

<template>
  <ion-button aria-label="계정" @click="openMenu">
    <ion-icon slot="icon-only" :icon="personCircleOutline" />
  </ion-button>
  <ion-popover :is-open="menu !== null" :event="menu?.event" @did-dismiss="menu = null">
    <ion-list v-if="menu" lines="none">
      <ion-item v-if="menu.admin" button router-link="/admin" @click="menu = null">관리</ion-item>
      <ion-item v-if="menu.signedIn" button @click="logoutAndReload">
        <ion-label color="danger">로그아웃</ion-label>
      </ion-item>
      <ion-item v-else>
        <ion-label color="medium">로그인하지 않았습니다.</ion-label>
      </ion-item>
    </ion-list>
  </ion-popover>
</template>
