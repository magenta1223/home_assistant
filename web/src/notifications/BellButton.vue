<script setup lang="ts">
import { computed, ref } from 'vue';
import { useInfiniteQuery } from '@tanstack/vue-query';
import { IonBadge, IonButton, IonIcon } from '@ionic/vue';
import { notificationsOutline } from 'ionicons/icons';
import { isOutsideHousehold } from '../api/household';
import { notificationsQuery } from '../queries';
import NotificationCenterModal from './NotificationCenterModal.vue';

const MAX_SHOWN_COUNT = 9;

/**
 * Opens the notification center and counts the notifications that came since it was last open. A user in no household
 * receives none and has no bell.
 */
const { data: center, error } = useInfiniteQuery(notificationsQuery);
const open = ref(false);

const unseenCount = computed(() => center.value?.pages[0]?.unseenCount ?? 0);
const shownCount = computed(() => unseenCount.value > MAX_SHOWN_COUNT ? `${MAX_SHOWN_COUNT}+` : unseenCount.value);
const name = computed(() => unseenCount.value > 0 ? `알림, 새 알림 ${unseenCount.value}개` : '알림');
</script>

<template>
  <ion-button v-if="!isOutsideHousehold(error)" class="bell" :aria-label="name" @click="open = true">
    <ion-icon slot="icon-only" :icon="notificationsOutline" aria-hidden="true" />
    <ion-badge v-if="unseenCount > 0" color="danger" aria-hidden="true">{{ shownCount }}</ion-badge>
  </ion-button>
  <notification-center-modal :open="open" @close="open = false" />
</template>

<style scoped>
.bell { position: relative; }
ion-badge {
  position: absolute;
  top: 0;
  right: 0;
  min-width: 16px;
  padding: 2px 4px;
  border-radius: 999px;
  font-size: 11px;
}
</style>
