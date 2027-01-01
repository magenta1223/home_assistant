import { computed, onUnmounted, readonly, ref, watch, type Ref } from 'vue';
import { useQuery, useQueryClient, type QueryClient } from '@tanstack/vue-query';
import {
  CALENDAR_EVENTS_KEY, deployedBundlesQuery, IMPORT_JOBS_KEY, membersQuery, notificationsQuery, SPENDING_KEY,
} from './queries';
import { reloadTodos } from './pages/todo/todoEdit';

const RECONNECT_MILLIS = 5000;

/** How to read again the data of each topic the server names when it changes; other topics are of no page here. */
const RELOADS = new Map<string, (queryClient: QueryClient) => void>([
  ['todos', reloadTodos],
  ['calendar-events', (queryClient) => queryClient.invalidateQueries({ queryKey: CALENDAR_EVENTS_KEY })],
  ['import-jobs', (queryClient) => queryClient.invalidateQueries({ queryKey: IMPORT_JOBS_KEY })],
  ['notifications', (queryClient) => queryClient.invalidateQueries({ queryKey: notificationsQuery.queryKey })],
  ['spending', (queryClient) => queryClient.invalidateQueries({ queryKey: SPENDING_KEY })],
]);

/**
 * Reads what the pages show again as soon as the server tells it changed, while the app is on screen and its user is in a
 * household. Each time it connects it reads everything again, as changes may have been missed until then, and asks for
 * the deployed bundles, as a deploy restarts the server and so ends the connection.
 */
export function useLiveUpdates() {
  const queryClient = useQueryClient();
  const { data: members, refetch: reloadMembers } = useQuery(membersQuery);
  const inHousehold = computed(() => (members.value?.length ?? 0) > 0);
  const visible = useDocumentVisible();
  const reconnections = ref(0);

  watch([inHousehold, visible, reconnections], (_now, _before, onCleanup) => {
    if (!inHousehold.value || !visible.value) return;
    const updates = new EventSource('/api/live-updates');
    let reconnecting: number | undefined;
    updates.addEventListener('connected', () => {
      RELOADS.forEach((reload) => reload(queryClient));
      queryClient.invalidateQueries({ queryKey: deployedBundlesQuery.queryKey });
    });
    updates.addEventListener('message', ({ data }) => RELOADS.get(data)?.(queryClient));
    // The browser reconnects by itself after a lost connection, but not after an answer such as 401, 403 or 502.
    updates.addEventListener('error', () => {
      if (updates.readyState === EventSource.CLOSED) reconnecting = window.setTimeout(reconnect, RECONNECT_MILLIS);
    });
    onCleanup(() => {
      window.clearTimeout(reconnecting);
      updates.close();
    });
  }, { immediate: true });

  /** Connects again once it is known whether the user is still logged in and in a household. */
  async function reconnect() {
    await reloadMembers();
    reconnections.value++;
  }
}

/** Whether the app is on screen, rather than in a background tab or behind another app. */
function useDocumentVisible(): Readonly<Ref<boolean>> {
  const visible = ref(!document.hidden);
  const update = () => { visible.value = !document.hidden; };
  document.addEventListener('visibilitychange', update);
  onUnmounted(() => document.removeEventListener('visibilitychange', update));
  return readonly(visible);
}
