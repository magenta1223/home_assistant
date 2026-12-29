<script setup lang="ts">
import { ref, watch } from 'vue';
import { useQuery } from '@tanstack/vue-query';
import { IonApp, IonRouterOutlet, IonToast, toastController, useBackButton } from '@ionic/vue';
import { bundlesOf } from './api/webApp';
import { deployedBundlesQuery } from './queries';

// A phone keeps an installed app open for days, so a deploy leaves it on the old version. The query asks again whenever
// the app comes back on screen or connects to the server again (liveUpdates.ts), and each answer offers the new version
// again until the user takes it.
const { data: deployedBundles, dataUpdatedAt } = useQuery(deployedBundlesQuery);
const runningBundles = bundlesOf(document);
const offersNewVersion = ref(false);
watch(dataUpdatedAt, () => {
  offersNewVersion.value = deployedBundles.value !== runningBundles;
});

// The user decides when to reload, since it drops what they are typing.
const NEW_VERSION_BUTTONS = [
  { text: '새로고침', handler: () => window.location.reload() },
  { text: '나중에', role: 'cancel' },
];

// When a toast covers an open sheet, Ionic passes the back gesture on to the router, which leaves the page. This handler
// comes before the router's (priority 0) and closes the toast instead.
useBackButton(1, () => { toastController.dismiss(); });
</script>

<template>
  <ion-app>
    <ion-router-outlet />
    <ion-toast
      message="새 버전이 있습니다."
      position="top"
      :buttons="NEW_VERSION_BUTTONS"
      :is-open="offersNewVersion"
      @did-dismiss="offersNewVersion = false"
    />
  </ion-app>
</template>
