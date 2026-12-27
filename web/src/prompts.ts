import { alertController, toastController } from '@ionic/vue';

/**
 * Tells how an action ended, over the page above the tab bar, so nothing on the page moves and no bar is covered. With
 * [undo], a button takes the action back.
 */
export async function notify(message: string, tone: 'success' | 'danger', undo?: () => void): Promise<void> {
  const tabBar = document.querySelector<HTMLElement>('ion-tab-bar');
  const toast = await toastController.create({
    message,
    color: tone,
    duration: 4000,
    position: 'bottom',
    buttons: undo && [{ text: '실행 취소', handler: undo }],
    // An on-screen keyboard hides the tab bar, which leaves the bottom of the screen free.
    positionAnchor: tabBar?.clientHeight ? tabBar : undefined,
  });
  await toast.present();
}

/** Asks before closing a form drops what was typed into it. */
export function confirmDiscard(): Promise<boolean> {
  return confirmDestructive('저장하지 않은 내용을 버릴까요?', '버리기');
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
