import { jsonRequest, request } from './http';

function isSupported(): boolean {
  return 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window;
}

/** Whether this browser already receives the server's notifications. */
export async function isPushEnabled(): Promise<boolean> {
  if (!isSupported() || Notification.permission !== 'granted') return false;
  const registration = await navigator.serviceWorker.getRegistration('/');
  return Boolean(registration && await registration.pushManager.getSubscription());
}

/**
 * Subscribes this browser to the server's notifications through /sw.js. Asks for permission first, so that Safari sees
 * the request inside the tap that called this; throws with a message to show when it cannot.
 */
export async function enablePush(): Promise<void> {
  if (!isSupported()) {
    throw new Error('이 브라우저는 알림을 받을 수 없습니다. iPhone은 Safari 공유 메뉴의 "홈 화면에 추가"로 연 앱에서 켜세요.');
  }
  if (await Notification.requestPermission() !== 'granted') {
    throw new Error('알림이 허용되지 않았습니다. 브라우저의 사이트 설정에서 알림을 허용한 뒤 다시 누르세요.');
  }
  const registration = await navigator.serviceWorker.register('/sw.js');
  await navigator.serviceWorker.ready;
  try {
    const { applicationServerKey } = await request<{ applicationServerKey: string }>('/api/push/key');
    const subscription = await registration.pushManager.subscribe({
      userVisibleOnly: true,
      applicationServerKey: bytesOf(applicationServerKey),
    });
    await request('/api/push/subscriptions', jsonRequest('POST', subscription));
  } catch {
    throw new Error('알림을 켜지 못했습니다.');
  }
}

// The Push API takes the server key as bytes; the server sends it Base64url-encoded.
function bytesOf(base64Url: string): Uint8Array<ArrayBuffer> {
  const base64 = base64Url.replace(/-/g, '+').replace(/_/g, '/') + '='.repeat((4 - base64Url.length % 4) % 4);
  return Uint8Array.from(atob(base64), (character) => character.charCodeAt(0));
}
