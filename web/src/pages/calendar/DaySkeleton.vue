<script setup lang="ts">
import { IonItem, IonLabel, IonSkeletonText } from '@ionic/vue';

/** 달력을 처음 불러오는 동안 선택한 날의 일정(OccurrenceRow)들의 자리를 잡아 둔다. */

const ROWS = 3;
</script>

<template>
  <div role="status" aria-label="불러오는 중">
    <ion-item v-for="row in ROWS" :key="row" lines="none" aria-hidden="true">
      <div slot="start" class="when"><ion-skeleton-text class="skeleton-line" animated /></div>
      <ion-label class="ion-text-wrap">
        <ion-skeleton-text class="skeleton-line" animated style="width: 55%" />
        <p><ion-skeleton-text class="skeleton-line" animated style="width: 35%" /></p>
      </ion-label>
    </ion-item>
  </div>
</template>

<style scoped>
/* The time in OccurrenceRow, with its 8px padding and 3px colour bar as one padding, so the titles line up when they arrive. */
.when { width: 48px; margin-inline-end: 12px; padding-inline-end: 11px; font-size: 13px; }
</style>
