<script setup lang="ts">
import { IonIcon, IonLabel, IonPage, IonRouterOutlet, IonTabBar, IonTabButton, IonTabs } from '@ionic/vue';
import { cardOutline, chatbubbleOutline, checkmarkCircleOutline, downloadOutline, peopleOutline } from 'ionicons/icons';
import { isExporterAppAvailable } from '../exporterApp';
import { useLiveUpdates } from '../liveUpdates';

/**
 * The main features, one tab each, in the order the tab bar shows them. Importing starts in the phone's exporter app, so
 * only a device that can run that app shows its tab.
 */
const FEATURES = [
  { path: '/conversation', name: '대화', icon: chatbubbleOutline },
  { path: '/finance', name: '지출', icon: cardOutline },
  { path: '/todo', name: '할 일', icon: checkmarkCircleOutline },
  { path: '/family', name: '가족', icon: peopleOutline },
  ...(isExporterAppAvailable() ? [{ path: '/knowledge', name: '가져오기', icon: downloadOutline }] : []),
];

useLiveUpdates();
</script>

<template>
  <ion-page>
    <ion-tabs>
      <ion-router-outlet />
      <ion-tab-bar slot="bottom" translucent>
        <ion-tab-button v-for="feature in FEATURES" :key="feature.path" :tab="feature.path" :href="feature.path">
          <ion-icon :icon="feature.icon" aria-hidden="true" />
          <ion-label>{{ feature.name }}</ion-label>
        </ion-tab-button>
      </ion-tab-bar>
    </ion-tabs>
  </ion-page>
</template>

