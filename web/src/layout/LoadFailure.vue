<script setup lang="ts">
import { IonButton } from '@ionic/vue';

/** Why a part of a page could not load, with a button that tries again. */
defineProps<{ message: string }>();
defineEmits<{ retry: [] }>();
</script>

<template>
  <div class="load-failure" role="alert">
    <p>{{ message }}</p>
    <ion-button fill="clear" size="small" @click="$emit('retry')">다시 시도</ion-button>
  </div>
</template>

<style scoped>
.load-failure {
  margin: 0 20px 16px;
  color: var(--ion-color-medium);
  font-size: 14px;
  text-align: center;
}
.load-failure p { margin: 0; }
</style>
