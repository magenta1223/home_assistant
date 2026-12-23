import { alertController, toastController } from '@ionic/vue';

/** Tells how an action ended, over the page above the tab bar, so nothing on the page moves and no bar is covered. */
export async function notify(message: string, tone: 'success' | 'danger'): Promise<void> {
  const tabBar = document.querySelector<HTMLElement>('ion-tab-bar');
  const toast = await toastController.create({
    message,
    color: tone,
    duration: 4000,
    position: 'bottom',
    // An on-screen keyboard hides the tab bar, which leaves the bottom of the screen free.
    positionAnchor: tabBar?.clientHeight ? tabBar : undefined,
  });
  await toast.present();
}

/** Asks before something that cannot be undone; [action] names it on the button. */
export async function confirmDestructive(question: string, action: string): Promise<boolean> {
  const alert = await alertController.create({
    header: question,
    buttons: [{ text: '취소', role: 'cancel' }, { text: action, role: 'destructive' }],
  });
  await alert.present();
  return (await alert.onDidDismiss()).role === 'destructive';
}
