import { watch } from 'vue';
import { useInfiniteQuery, useMutation, useQueryClient } from '@tanstack/vue-query';
import { markNotificationsReadByPath } from '../api/notifications';
import { useDocumentVisible } from '../documentVisible';
import { notificationsQuery } from '../queries';

/** The address that notifications about the todo [id] open, as the server writes it. */
export function todoNotificationPath(id: string): string {
  return `/todo?id=${id}`;
}

/** The address that notifications about the event [id] on [day] open, as the server writes it. */
export function eventNotificationPath(id: string, day: string): string {
  return `/schedule/calendar?event=${id}&day=${day}`;
}

/**
 * Takes the notifications that open one of [openPaths], the items open on this page, as read once the app is on screen,
 * and so those that arrive while an item stays open. An item that turned out to be gone counts as open too.
 */
export function useMarkOpenItemsRead(openPaths: () => string[]) {
  const queryClient = useQueryClient();
  const visible = useDocumentVisible();
  const { data: center } = useInfiniteQuery(notificationsQuery);

  // A failure shows nothing: the notification stays unread, and opening its item again takes it as read.
  const { mutate: markRead } = useMutation({
    mutationFn: markNotificationsReadByPath,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: notificationsQuery.queryKey }),
  });

  watch([openPaths, visible, center], ([paths, onScreen]) => {
    if (onScreen) paths.forEach((path) => markRead(path));
  }, { immediate: true });
}
