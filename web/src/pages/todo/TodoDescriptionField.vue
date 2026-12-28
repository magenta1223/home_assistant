<script setup lang="ts">
import { IonItem, IonTextarea } from '@ionic/vue';

/** The row that sets a todo's description. */
const description = defineModel<string>({ required: true });
</script>

<template>
  <ion-item>
    <ion-textarea v-model="description" label="설명" label-placement="stacked" :maxlength="4000" auto-grow />
  </ion-item>
</template>
