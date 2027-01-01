import { jsonRequest, request } from './http';

function isSupported(): boolean {
  return 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window;
}

/** Whether this browser receives the server's notifications. */
export async function isPushEnabled(): Promise<boolean> {
  return await currentSubscription() !== null;
}

/** Sends this browser's subscription to the server again, so one the server missed or the browser renewed works. */
export async function resendPushSubscription(): Promise<void> {
  const subscription = await currentSubscription();
  if (subscription) await sendSubscription(subscription);
}

async function currentSubscription(): Promise<PushSubscription | null> {
  if (!isSupported() || Notification.permission !== 'granted') return null;
  const registration = await navigator.serviceWorker.getRegistration('/');
  return await registration?.pushManager.getSubscription() ?? null;
}

async function sendSubscription(subscription: PushSubscription): Promise<void> {
  await request('/api/push/subscriptions', jsonRequest('POST', subscription));
}

const UNSUPPORTED = '이 브라우저는 알림을 받을 수 없습니다. iPhone은 Safari 공유 메뉴의 "홈 화면에 추가"로 연 앱에서 켜세요.';
const SAMSUNG_INSTALLED = 'Samsung 인터넷으로 설치한 앱에서는 알림이 오지 않습니다. 이 앱을 지우고 Chrome에서 이 사이트를 열어 켜세요.';
const DENIED = '알림이 차단되어 있습니다. 브라우저 설정의 사이트 알림 목록에서 이 사이트를 허용으로 바꾼 뒤 다시 누르세요.';
const SAMSUNG_DENIED = '알림이 차단되어 있습니다. Samsung 인터넷은 이 사이트를 앱으로 설치하면 알림을 막습니다. 설치한 앱을 지우고 설정 → 사이트 및 다운로드 → 사이트 알림에서 이 사이트를 허용하거나, Chrome에서 켜세요.';
const DISMISSED = '알림을 허용하지 않고 창이 닫혔습니다. 다시 누르세요. 창이 뜨지 않으면 브라우저 설정의 사이트 알림에서 이 사이트를 허용으로 바꾼 뒤 누르세요.';

// Samsung Internet hands an installed site's notifications to its installed app and drops them there.
function isSamsungInternet(): boolean {
  return navigator.userAgent.includes('SamsungBrowser');
}

function isInstalledApp(): boolean {
  return matchMedia('(display-mode: standalone)').matches;
}

/**
 * Asks the user to allow this browser's notifications and settles once they are allowed, through the browser's prompt or
 * in its site settings while the prompt is still unanswered: a browser may show a prompt that does not block the page.
 * Call it inside the tap that asked for them, so that Safari shows its prompt; throws with a message to show when they
 * are not allowed, such as in an app installed by Samsung Internet.
 */
export async function askNotificationPermission(): Promise<void> {
  if (!isSupported()) throw new Error(UNSUPPORTED);
  if (isSamsungInternet() && isInstalledApp()) throw new Error(SAMSUNG_INSTALLED);
  const answered = new AbortController();
  try {
    await Promise.race([allowedInPrompt(), allowedInSettings(answered.signal)]);
  } finally {
    answered.abort();
  }
}

async function allowedInPrompt(): Promise<void> {
  const permission = await Notification.requestPermission();
  if (permission === 'denied') throw new Error(isSamsungInternet() ? SAMSUNG_DENIED : DENIED);
  if (permission === 'default') throw new Error(DISMISSED);
}

// The Permissions API tells when notifications become allowed outside the prompt; the listener goes with [signal]. A
// browser that cannot tell never settles this, which leaves the prompt's answer to decide.
function allowedInSettings(signal: AbortSignal): Promise<void> {
  return new Promise((resolve) => {
    navigator.permissions.query({ name: 'notifications' }).then((status) => {
      status.addEventListener('change', () => {
        if (status.state === 'granted') resolve();
      }, { signal });
    }, () => {});
  });
}

/** Subscribes this browser, once notifications are allowed, to the server's notifications through /sw.js. */
export async function subscribeToPush(): Promise<void> {
  try {
    await navigator.serviceWorker.register('/sw.js');
    const registration = await navigator.serviceWorker.ready;
    const { applicationServerKey } = await request<{ applicationServerKey: string }>('/api/push/key');
    const subscription = await registration.pushManager.subscribe({
      userVisibleOnly: true,
      applicationServerKey: bytesOf(applicationServerKey),
    });
    await sendSubscription(subscription);
  } catch {
    throw new Error('알림을 켜지 못했습니다.');
  }
}

// The Push API takes the server key as bytes; the server sends it Base64url-encoded.
function bytesOf(base64Url: string): Uint8Array<ArrayBuffer> {
  const base64 = base64Url.replace(/-/g, '+').replace(/_/g, '/') + '='.repeat((4 - base64Url.length % 4) % 4);
  return Uint8Array.from(atob(base64), (character) => character.charCodeAt(0));
}

/** Closes the notifications this device shows for [ids], which the service worker keeps in the data of each. */
export async function closeShownNotifications(ids: number[]): Promise<void> {
  const registration = await navigator.serviceWorker?.getRegistration('/');
  const shown = await registration?.getNotifications() ?? [];
  shown.filter((notification) => ids.includes(notification.data?.id)).forEach((notification) => notification.close());
}
