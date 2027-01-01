<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { useInfiniteQuery, useMutation, useQueryClient } from '@tanstack/vue-query';
import {
  IonButton, IonButtons, IonContent, IonHeader, IonInfiniteScroll, IonInfiniteScrollContent, IonItem, IonLabel, IonList,
  IonModal, IonTitle, IonToolbar, type InfiniteScrollCustomEvent,
} from '@ionic/vue';
import { markAllNotificationsRead, markNotificationsSeen, type ReceivedNotification } from '../api/notifications';
import { dateTime, failureMessage } from '../format';
import ListSkeleton from '../layout/ListSkeleton.vue';
import LoadFailure from '../layout/LoadFailure.vue';
import { notify } from '../prompts';
import { notificationsQuery } from '../queries';

/**
 * The sheet that lists the notifications the user received, newest first, with a dot on those not read yet. Listing them
 * takes them as seen; one is read once the todo or event it opens is.
 */
const props = defineProps<{ open: boolean }>();
const emit = defineEmits<{ close: [] }>();

const router = useRouter();
const queryClient = useQueryClient();
const modal = ref<InstanceType<typeof IonModal> | null>(null);

const { data: center, error, hasNextPage, fetchNextPage, refetch } = useInfiniteQuery(notificationsQuery);

const notifications = computed(() => center.value?.pages.flatMap((page) => page.notifications));
const newestId = computed(() => notifications.value?.[0]?.id);
const unseenCount = computed(() => center.value?.pages[0]?.unseenCount ?? 0);
const hasUnread = computed(() => notifications.value?.some((notification) => !notification.read) ?? false);

function reload() {
  return queryClient.invalidateQueries({ queryKey: notificationsQuery.queryKey });
}

// A failure shows nothing: the bell keeps its count, and opening the sheet again takes them as seen.
const { mutate: markSeen } = useMutation({ mutationFn: markNotificationsSeen, onSuccess: reload });

watch([() => props.open, newestId, unseenCount], ([open, newest, unseen]) => {
  if (open && newest !== undefined && unseen > 0) markSeen(newest);
});

const { mutate: markAllRead, isPending: markingAllRead } = useMutation({
  mutationFn: markAllNotificationsRead,
  onSuccess: reload,
  onError: (failure) => notify(failureMessage(failure), 'danger'),
});

async function openTarget({ path }: ReceivedNotification) {
  await modal.value?.$el.dismiss();
  router.push(path);
}

async function loadOlder(event: InfiniteScrollCustomEvent) {
  await fetchNextPage();
  event.target.complete();
}
</script>

<template>
  <ion-modal ref="modal" :is-open="open" @did-dismiss="emit('close')">
    <ion-header>
      <ion-toolbar>
        <ion-buttons slot="start">
          <ion-button @click="modal?.$el.dismiss()">닫기</ion-button>
        </ion-buttons>
        <ion-title>알림</ion-title>
        <ion-buttons slot="end">
          <ion-button :disabled="!hasUnread || markingAllRead" @click="markAllRead(newestId!)">모두 읽음</ion-button>
        </ion-buttons>
      </ion-toolbar>
    </ion-header>
    <ion-content class="ion-padding-vertical">
      <load-failure v-if="error" :message="failureMessage(error)" @retry="refetch" />
      <list-skeleton v-else-if="!notifications" :rows="5" />
      <ion-list v-if="notifications" inset>
        <ion-item v-for="notification in notifications" :key="notification.id" button :detail="false" @click="openTarget(notification)">
          <span slot="start" class="state">
            <span v-if="!notification.read" class="unread" role="img" aria-label="안 읽음" />
          </span>
          <ion-label class="ion-text-wrap">
            <h3>{{ notification.title }}</h3>
            <p>{{ notification.body }}</p>
            <p>{{ dateTime(notification.receivedAt) }}</p>
          </ion-label>
        </ion-item>
        <ion-item v-if="notifications.length === 0" lines="none">
          <ion-label color="medium">알림이 없습니다.</ion-label>
        </ion-item>
      </ion-list>
      <ion-infinite-scroll :disabled="!hasNextPage" @ion-infinite="loadOlder">
        <ion-infinite-scroll-content />
      </ion-infinite-scroll>
    </ion-content>
  </ion-modal>
</template>

<style scoped>
/* Every row keeps the room of the dot, so the texts stay in line. */
.state { width: 10px; margin-inline-end: 10px; }
.unread { display: block; width: 10px; height: 10px; border-radius: 50%; background: var(--ion-color-primary); }
</style>
