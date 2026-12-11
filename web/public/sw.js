/* Service worker for desktop pop-ups (Web Push, NTF-01). Shows the alert and opens its page when clicked. */
self.addEventListener('push', (event) => {
  let data = { title: 'Bhairavi', body: '', link: '/' };
  try {
    data = { ...data, ...event.data.json() };
  } catch {
    // not JSON: show the default title
  }
  event.waitUntil(
    self.registration.showNotification(data.title, { body: data.body, tag: data.tag, data: { link: data.link }, icon: '/favicon.svg' }),
  );
});

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  const link = (event.notification.data && event.notification.data.link) || '/';
  event.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((wins) => {
      for (const w of wins) {
        if ('focus' in w) {
          w.navigate(link);
          return w.focus();
        }
      }
      return self.clients.openWindow(link);
    }),
  );
});
