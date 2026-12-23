<script setup lang="ts">
/** Why an action could not go on, read out as soon as it appears. Hidden when empty. */
defineProps<{ message: string }>();
</script>

<template>
  <p v-if="message" class="action-failure" role="alert">{{ message }}</p>
</template>

<style scoped>
.action-failure {
  margin: 0 20px 12px;
  color: var(--ion-color-danger);
  font-size: 14px;
}
</style>
