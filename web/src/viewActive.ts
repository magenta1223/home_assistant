import { readonly, ref, type Ref } from 'vue';
import { onIonViewDidLeave, onIonViewDidEnter } from '@ionic/vue';

/**
 * Whether the page is the one on screen. Ionic keeps a page it leaves, so a query enabled by this stops while another
 * tab is open and loads again on return.
 */
export function useViewActive(): Readonly<Ref<boolean>> {
  const active = ref(false);
  onIonViewDidEnter(() => { active.value = true; });
  onIonViewDidLeave(() => { active.value = false; });
  return readonly(active);
}
