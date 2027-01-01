// Shows each pushed notification, and opens its page when it is tapped. Served at the root so it controls every page.
// The app closes one by the id in its data once it is read: web/src/api/push.ts.

// A new version takes over at once: an installed app is rarely closed, so waiting for that would keep the old one.
self.addEventListener('install', function (event) {
  event.waitUntil(self.skipWaiting());
});
self.addEventListener('activate', function (event) {
  event.waitUntil(self.clients.claim());
});

self.addEventListener('push', function (event) {
  const message = event.data ? event.data.json() : { title: 'Home Second Brain', body: '', path: '/' };
  event.waitUntil(self.registration.showNotification(message.title, {
    body: message.body,
    icon: '/assets/icons/icon-192.png?v=2',
    data: { id: message.id, path: message.path }
  }));
});

self.addEventListener('notificationclick', function (event) {
  event.notification.close();
  const url = new URL(event.notification.data.path, self.location.origin).href;
  event.waitUntil(self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then(function (windows) {
    const open = windows.find(function (window) { return window.url === url; });
    return open ? open.focus() : self.clients.openWindow(url);
  }));
});

// Keeps a KakaoTalk export shared from the phone's share sheet (manifest share_target) and opens the knowledge page,
// which takes it from SHARED_FILES; the names are repeated in web/src/pages/knowledge/sharedKakaoExport.ts.
const SHARED_FILES = 'shared-files';
const SHARED_KAKAO_EXPORT = '/shared/kakao-export';

self.addEventListener('fetch', function (event) {
  const url = new URL(event.request.url);
  if (event.request.method === 'POST' && url.pathname === '/share-target') event.respondWith(keepSharedKakaoExport(event.request));
});

async function keepSharedKakaoExport(request) {
  const file = (await request.formData()).get('file');
  if (file instanceof File) {
    const cache = await caches.open(SHARED_FILES);
    await cache.put(SHARED_KAKAO_EXPORT, new Response(file, { headers: { 'X-File-Name': encodeURIComponent(file.name) } }));
  }
  return Response.redirect(new URL('/knowledge?shared=kakao', self.location.origin).href, 303);
}
