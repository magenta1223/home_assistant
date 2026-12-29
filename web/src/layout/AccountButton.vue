<script setup lang="ts">
import { ref } from 'vue';
import { useMutation, useQuery } from '@tanstack/vue-query';
import { IonButton, IonIcon, IonItem, IonLabel, IonList, IonPopover } from '@ionic/vue';
import { personCircleOutline } from 'ionicons/icons';
import { logout } from '../api/auth';
import { failureMessage } from '../format';
import { notify } from '../prompts';
import { sessionQuery } from '../queries';
import AppVersion from './AppVersion.vue';

/** The account menu: logout, the admin page for a household admin, and the version of the app. */
const { data: session } = useQuery(sessionQuery);
const openedBy = ref<Event | null>(null);

/** Ends the session and starts the app over, so nothing the user saw stays behind. */
const { mutate: logoutAndReload, isPending: loggingOut } = useMutation({
  mutationFn: logout,
  onSuccess: () => window.location.reload(),
  onError: (error) => notify(failureMessage(error), 'danger'),
});
</script>

<template>
  <ion-button aria-label="계정" @click="openedBy = $event">
    <ion-icon slot="icon-only" :icon="personCircleOutline" />
  </ion-button>
  <ion-popover class="menu" :arrow="false" :is-open="openedBy !== null" :event="openedBy" @did-dismiss="openedBy = null">
    <ion-list lines="none">
      <ion-item v-if="session?.canManageMembers" button :detail="false" router-link="/admin" @click="openedBy = null">관리</ion-item>
      <ion-item button :detail="false" :disabled="loggingOut" @click="logoutAndReload()">
        <ion-label color="danger">로그아웃</ion-label>
      </ion-item>
      <app-version />
    </ion-list>
  </ion-popover>
</template>
