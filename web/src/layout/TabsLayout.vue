<script setup lang="ts">
import { IonIcon, IonLabel, IonPage, IonRouterOutlet, IonTabBar, IonTabButton, IonTabs } from '@ionic/vue';
import { cardOutline, chatbubbleOutline, checkmarkCircleOutline, downloadOutline, peopleOutline } from 'ionicons/icons';

/** The main features, one tab each, in the order the tab bar shows them. */
const FEATURES = [
  { path: '/conversation', name: '대화', icon: chatbubbleOutline },
  { path: '/finance', name: '지출', icon: cardOutline },
  { path: '/todo', name: '할 일', icon: checkmarkCircleOutline },
  { path: '/family', name: '가족', icon: peopleOutline },
  { path: '/knowledge', name: '지식 주입', icon: downloadOutline },
];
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

<style>
/* On a touch screen, typing into a page's footer, such as the message composer, brings up the on-screen keyboard, so the
   tab bar steps aside and the footer sits right on the keyboard. */
@media (pointer: coarse) {
  ion-tabs:has(ion-footer ion-textarea:focus-within) ion-tab-bar {
    display: none;
  }
}
</style>
