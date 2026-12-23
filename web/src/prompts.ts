import { toastController } from '@ionic/vue';

/** Tells why an action failed, over the page above the tab bar, so nothing on the page moves and no bar is covered. */
export async function notify(message: string): Promise<void> {
  const tabBar = document.querySelector<HTMLElement>('ion-tab-bar');
  const toast = await toastController.create({
    message,
    color: 'danger',
    duration: 4000,
    position: 'bottom',
    // An on-screen keyboard hides the tab bar, which leaves the bottom of the screen free.
    positionAnchor: tabBar?.clientHeight ? tabBar : undefined,
  });
  await toast.present();
}
