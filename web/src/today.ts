import { onUnmounted, readonly, ref, type Ref } from 'vue';
import { onIonViewDidEnter } from '@ionic/vue';
import { dayFromToday } from './days';

/**
 * Today on this device, read again when the page comes on screen or the app is shown again: Ionic keeps a page, and a
 * phone the app, for longer than a day.
 */
export function useToday(): Readonly<Ref<string>> {
  const today = ref(dayFromToday(0));
  const update = () => { today.value = dayFromToday(0); };
  onIonViewDidEnter(update);
  document.addEventListener('visibilitychange', update);
  onUnmounted(() => document.removeEventListener('visibilitychange', update));
  return readonly(today);
}
