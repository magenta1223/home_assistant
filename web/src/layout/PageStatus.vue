<script setup lang="ts">
/** A one-line status under the page title: a failure in red, a success in green, anything else muted. Hidden when empty. */
defineProps<{ message: string; tone?: 'error' | 'success' }>();
</script>

<template>
  <p v-if="message" class="page-status" :data-tone="tone" role="status">{{ message }}</p>
</template>

<style scoped>
.page-status {
  margin: 0 20px 12px;
  color: var(--ion-color-medium);
  font-size: 14px;
}
.page-status[data-tone="error"] { color: var(--ion-color-danger); }
.page-status[data-tone="success"] { color: var(--ion-color-success); }
</style>
