<script setup lang="ts">
import { computed } from 'vue';
import { useQuery } from '@tanstack/vue-query';
import { IonItem, IonLabel } from '@ionic/vue';
import { bundlesOf } from '../api/webApp';
import { deployedBundlesQuery } from '../queries';

/**
 * The version of the web app on screen, and whether it is the one the server serves now, which is asked each time this
 * opens.
 */
const VERSION = import.meta.env.VITE_LAST_COMMIT ?? '개발 중';

const { data: deployedBundles, isFetching, isError } = useQuery(deployedBundlesQuery);
const status = computed(() => {
  if (isFetching.value) return '최신인지 확인하는 중…';
  if (isError.value) return '최신인지 확인하지 못했습니다';
  return deployedBundles.value === bundlesOf(document) ? '최신 버전입니다' : '새 버전이 있습니다';
});
</script>

<template>
  <ion-item>
    <ion-label class="ion-text-wrap">
      {{ status }}
      <p>{{ VERSION }}</p>
    </ion-label>
  </ion-item>
</template>
