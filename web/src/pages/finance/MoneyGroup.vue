<script setup lang="ts">
import { IonAccordion, IonItem, IonLabel } from '@ionic/vue';

/**
 * One group of transactions that opens to list them: its name, total, a meta line and a bar of its [share] (0 to 1) of
 * the largest; the rows go in the default slot. [value] tells it apart from the other groups beside it.
 */
defineProps<{ value: string; name: string; total: string; meta: string; share: number }>();
</script>

<template>
  <ion-accordion :value="value">
    <ion-item slot="header" lines="none">
      <ion-label>
        <div class="head">
          <span class="name">{{ name }}</span>
          <span class="total">{{ total }}</span>
        </div>
        <p>{{ meta }}</p>
        <div class="bar"><span :style="{ width: `${Math.max(0, Math.min(1, share)) * 100}%` }" /></div>
      </ion-label>
    </ion-item>
    <div slot="content" class="rows">
      <slot />
    </div>
  </ion-accordion>
</template>

<style scoped>
.head {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  font-weight: 700;
}
.name { overflow-wrap: anywhere; white-space: normal; }
.total { font-variant-numeric: tabular-nums; }
.bar {
  height: 6px;
  margin-top: 6px;
  border-radius: 999px;
  background: var(--ion-color-step-150, #e9e9eb);
  overflow: hidden;
}
.bar > span {
  display: block;
  height: 100%;
  border-radius: 999px;
  background: var(--ion-color-primary);
  transition: width .3s ease;
}
.rows {
  padding: 0 16px 8px;
}
</style>
