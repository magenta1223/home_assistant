// Subscribes this browser to the notifications the server pushes. Needs /sw.js.
(function (global) {
  'use strict';

  function isSupported() {
    return 'serviceWorker' in global.navigator && 'PushManager' in global && 'Notification' in global;
  }

  // The Push API takes the server key as bytes; the server sends it Base64url-encoded.
  function bytesOf(base64Url) {
    const base64 = base64Url.replace(/-/g, '+').replace(/_/g, '/') + '='.repeat((4 - base64Url.length % 4) % 4);
    return Uint8Array.from(global.atob(base64), function (c) { return c.charCodeAt(0); });
  }

  async function isEnabled() {
    if (!isSupported() || global.Notification.permission !== 'granted') return false;
    const registration = await global.navigator.serviceWorker.getRegistration('/');
    return Boolean(registration && await registration.pushManager.getSubscription());
  }

  // Asks for permission first, so that Safari sees the request inside the tap that called this.
  async function enable() {
    if (!isSupported()) {
      throw new Error('이 브라우저는 알림을 받을 수 없습니다. iPhone은 Safari 공유 메뉴의 "홈 화면에 추가"로 연 앱에서 켜세요.');
    }
    if (await global.Notification.requestPermission() !== 'granted') throw new Error('알림이 허용되지 않았습니다.');
    const registration = await global.navigator.serviceWorker.register('/sw.js');
    await global.navigator.serviceWorker.ready;
    const keyResponse = await fetch('/api/push/key');
    if (!keyResponse.ok) throw new Error('알림을 켜지 못했습니다.');
    const subscription = await registration.pushManager.subscribe({
      userVisibleOnly: true,
      applicationServerKey: bytesOf((await keyResponse.json()).applicationServerKey)
    });
    const response = await fetch('/api/push/subscriptions', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(subscription)
    });
    if (!response.ok) throw new Error('알림을 켜지 못했습니다.');
  }

  global.HomeSecondBrainPush = Object.freeze({ isEnabled: isEnabled, enable: enable });
})(window);
