<script setup lang="ts">
import { money } from '../../format';

/** One transaction: what it was, its amount (a refund in green) and a detail line. */
defineProps<{ description: string; amount: number; currency: string; detail: string }>();
</script>

<template>
  <div class="row">
    <span class="description">{{ description }}</span>
    <span class="amount" :class="{ refund: amount > 0 }">{{ money(amount, currency) }}</span>
    <span class="detail">{{ detail }}</span>
  </div>
</template>

<style scoped>
.row {
  display: grid;
  grid-template-columns: 1fr auto;
  gap: 2px 12px;
  padding: 10px 0;
  border-top: .5px solid var(--ion-border-color, #c6c6c8);
}
.description { font-weight: 600; overflow-wrap: anywhere; }
.amount { font-weight: 600; font-variant-numeric: tabular-nums; text-align: right; }
.amount.refund { color: var(--ion-color-success); }
.detail { grid-column: 1 / -1; color: var(--ion-color-medium); font-size: 12px; }
</style>
