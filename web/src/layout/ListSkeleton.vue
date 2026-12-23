<script setup lang="ts">
import { IonItem, IonLabel, IonList, IonSkeletonText } from '@ionic/vue';

/** Holds the place of a list of [rows] rows while it loads, so what is below it stays put. */
defineProps<{ rows: number }>();
</script>

<template>
  <ion-list inset role="status" aria-label="불러오는 중">
    <ion-item v-for="row in rows" :key="row">
      <ion-label aria-hidden="true">
        <ion-skeleton-text animated style="width: 60%" />
        <ion-skeleton-text animated style="width: 35%" />
      </ion-label>
    </ion-item>
  </ion-list>
</template>
