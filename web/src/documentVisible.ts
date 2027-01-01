import { onUnmounted, readonly, ref, type Ref } from 'vue';

/** Whether the app is on screen, rather than in a background tab or behind another app. */
export function useDocumentVisible(): Readonly<Ref<boolean>> {
  const visible = ref(!document.hidden);
  const update = () => { visible.value = !document.hidden; };
  document.addEventListener('visibilitychange', update);
  onUnmounted(() => document.removeEventListener('visibilitychange', update));
  return readonly(visible);
}
