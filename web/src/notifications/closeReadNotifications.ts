import { watch } from 'vue';
import { useInfiniteQuery } from '@tanstack/vue-query';
import { closeShownNotifications } from '../api/push';
import { notificationsQuery } from '../queries';

/** Closes the notifications this device still shows once they are read, here or on another device. */
export function useReadNotificationsClosed() {
  const { data: center } = useInfiniteQuery(notificationsQuery);

  // Vue reports a failure of the returned promise; the notifications are then looked at again on the next change.
  watch(center, async (loaded) => {
    if (!loaded) return;
    const read = loaded.pages.flatMap((page) => page.notifications).filter((notification) => notification.read);
    await closeShownNotifications(read.map((notification) => notification.id));
  }, { immediate: true });
}
