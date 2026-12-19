// Shows each pushed notification, and opens its page when it is tapped. Served at the root so it controls every page.
self.addEventListener('push', function (event) {
  const message = event.data ? event.data.json() : { title: 'Home Second Brain', body: '', path: '/' };
  event.waitUntil(self.registration.showNotification(message.title, {
    body: message.body,
    icon: '/assets/icons/icon-192.png?v=2',
    data: { path: message.path }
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
