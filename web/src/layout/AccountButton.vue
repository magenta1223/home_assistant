<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { IonButton, IonIcon, IonItem, IonLabel, IonList, IonPopover } from '@ionic/vue';
import { personCircleOutline } from 'ionicons/icons';
import { hasSession, logout } from '../api/auth';
import { isHouseholdAdmin } from '../api/household';

/**
 * The account menu: logout while the session is valid, and the admin page for a household admin. Both are asked once
 * when the button appears, so a tap opens the menu at once.
 */
const account = ref({ signedIn: true, admin: false });
const openedBy = ref<Event | null>(null);

onMounted(async () => {
  const [signedIn, admin] = await Promise.all([hasSession(), isHouseholdAdmin()]);
  account.value = { signedIn, admin };
});

async function logoutAndReload() {
  await logout();
  window.location.reload();
}
</script>

<template>
  <ion-button aria-label="계정" @click="openedBy = $event">
    <ion-icon slot="icon-only" :icon="personCircleOutline" />
  </ion-button>
  <ion-popover class="menu" :arrow="false" :is-open="openedBy !== null" :event="openedBy" @did-dismiss="openedBy = null">
    <ion-list lines="none">
      <ion-item v-if="account.admin" button :detail="false" router-link="/admin" @click="openedBy = null">관리</ion-item>
      <ion-item v-if="account.signedIn" button :detail="false" @click="logoutAndReload">
        <ion-label color="danger">로그아웃</ion-label>
      </ion-item>
      <ion-item v-else>
        <ion-label color="medium">로그인하지 않았습니다.</ion-label>
      </ion-item>
    </ion-list>
  </ion-popover>
</template>

