<script setup lang="ts">
import { IonApp, IonContent, IonPage } from '@ionic/vue';
import LoadFailure from './layout/LoadFailure.vue';

/** Stands in for the app when its first page cannot open, such as with no connection. */
defineProps<{ message: string }>();

function reload() {
  window.location.reload();
}
</script>

<template>
  <ion-app>
    <ion-page>
      <ion-content class="ion-padding">
        <load-failure :message="message" @retry="reload" />
      </ion-content>
    </ion-page>
  </ion-app>
</template>
