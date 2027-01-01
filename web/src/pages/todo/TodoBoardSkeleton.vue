<script setup lang="ts">
import { IonSkeletonText } from '@ionic/vue';
import { BOARD_STATUSES, statusName } from './todoOptions';

/** 할 일을 처음 불러오는 동안 보드(TodoBoard)의 열과 카드 자리를 잡아 둔다. */

const CARDS = 3;
</script>

<template>
  <div class="board" role="status" aria-label="불러오는 중">
    <section v-for="status in BOARD_STATUSES" :key="status" class="column" aria-hidden="true">
      <h2>{{ statusName(status) }}</h2>
      <div class="cards">
        <div v-for="card in CARDS" :key="card" class="card">
          <div><ion-skeleton-text class="skeleton-line" animated style="width: 70%" /></div>
          <div class="meta"><ion-skeleton-text class="skeleton-line" animated style="width: 45%" /></div>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
/* The sizes of TodoBoard and of a card's TodoSummary, so what arrives takes the same room. */
.board { display: grid; grid-auto-flow: column; grid-auto-columns: calc(100% - 28px); gap: 12px; padding: 0 16px; overflow: hidden; }
.column { display: flex; flex-direction: column; }
.column h2 { margin: 0 4px 8px; font-size: 17px; font-weight: 700; }
.cards {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 8px;
  padding: 8px 8px 88px;
  border-radius: 12px;
  background: var(--ion-color-step-100, #e9e9eb);
}
.card { padding: 12px; border-radius: 10px; background: var(--ion-item-background); }
.meta { margin-top: 2px; font-size: 12px; }
@media (min-width: 768px) {
  .board { grid-auto-columns: 1fr; }
}
</style>
