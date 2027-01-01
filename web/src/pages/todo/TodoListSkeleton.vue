<script setup lang="ts">
import { IonItem, IonLabel, IonList, IonListHeader, IonSkeletonText } from '@ionic/vue';

/** 할 일을 처음 불러오는 동안 제목이 있는 묶음 하나와 그 안의 할 일(TodoRow)들의 자리를 잡아 둔다. */

const ROWS = 5;
</script>

<template>
  <ion-list inset role="status" aria-label="불러오는 중">
    <ion-list-header aria-hidden="true">
      <ion-label><ion-skeleton-text class="skeleton-line" animated style="width: 25%" /></ion-label>
    </ion-list-header>
    <ion-item v-for="row in ROWS" :key="row" lines="none" aria-hidden="true">
      <div class="todo">
        <ion-skeleton-text class="check" animated />
        <div class="content">
          <div><ion-skeleton-text class="skeleton-line" animated style="width: 60%" /></div>
          <div class="meta"><ion-skeleton-text class="skeleton-line" animated style="width: 35%" /></div>
        </div>
      </div>
    </ion-item>
  </ion-list>
</template>

<style scoped>
/* The sizes of TodoRow, so what arrives takes the same room. */
ion-item { --padding-start: 0; --inner-padding-end: 0; --min-height: 0; }
.todo { display: grid; grid-template-columns: 44px 1fr; align-items: center; width: 100%; }
.check { width: 22px; height: 22px; margin: 0 auto; border-radius: 50%; }
.content { padding: 12px 16px 12px 0; }
.meta { margin-top: 2px; font-size: 12px; }
</style>
