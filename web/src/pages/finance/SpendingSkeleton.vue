<script setup lang="ts">
import { IonAccordion, IonAccordionGroup, IonItem, IonLabel, IonSkeletonText } from '@ionic/vue';

/** 이번 달 지출을 처음 불러오는 동안 묶음(MoneyGroup)들의 자리를 잡아 둔다. 도착했을 때처럼 첫 묶음은 펼쳐져 있다. */

const OPEN_GROUP = '1';
const GROUPS = [OPEN_GROUP, '2', '3', '4', '5'];
const TRANSACTIONS = 3;
</script>

<template>
  <ion-accordion-group :value="OPEN_GROUP" expand="inset" readonly :animated="false" role="status" aria-label="불러오는 중">
    <ion-accordion v-for="group in GROUPS" :key="group" :value="group" inert>
      <ion-item slot="header" lines="none">
        <ion-label>
          <div class="head">
            <ion-skeleton-text class="skeleton-line" animated style="width: 30%" />
            <ion-skeleton-text class="skeleton-line" animated style="width: 25%" />
          </div>
          <p><ion-skeleton-text class="skeleton-line" animated style="width: 15%" /></p>
          <ion-skeleton-text class="bar" animated />
        </ion-label>
      </ion-item>
      <div slot="content" class="rows">
        <div v-for="transaction in TRANSACTIONS" :key="transaction" class="row">
          <div><ion-skeleton-text class="skeleton-line" animated style="width: 45%" /></div>
          <div class="detail"><ion-skeleton-text class="skeleton-line" animated style="width: 65%" /></div>
        </div>
      </div>
    </ion-accordion>
  </ion-accordion-group>
</template>

<style scoped>
/* The sizes of MoneyGroup and TransactionRow, so what arrives takes the same room. */
.head { display: flex; align-items: center; justify-content: space-between; height: 1lh; }
.bar { height: 6px; margin: 6px 0 0; border-radius: 999px; line-height: 0; }
.rows { padding: 0 16px 8px; }
.row { display: grid; gap: 2px; padding: 10px 0; border-top: .5px solid var(--ion-border-color, #c6c6c8); }
.detail { font-size: 12px; }
</style>
