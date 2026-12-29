import { createApp } from 'vue';
import { IonicVue } from '@ionic/vue';
import { VueQueryPlugin } from '@tanstack/vue-query';
import App from './App.vue';
import StartFailure from './StartFailure.vue';
import { onUnauthorized } from './api/http';
import { failureMessage } from './format';
import { queryClient } from './queries';
import { router } from './router';
import { markOnScreenKeyboard } from './keyboardState';

import '@ionic/vue/css/core.css';
import '@ionic/vue/css/normalize.css';
import '@ionic/vue/css/structure.css';
import '@ionic/vue/css/typography.css';
import '@ionic/vue/css/palettes/dark.system.css';
import './theme.css';

// A session the server ended starts the app over, which drops what it showed and opens the login page.
onUnauthorized(() => window.location.reload());

// The iOS look on every device, so an Android phone shows the same screens as an iPhone. The browser shrinks the page
// for an on-screen keyboard (interactive-widget in index.html), so Ionic's own iOS keyboard shims, which move a focused
// field and pad the content, would move the page a second time. The Close Watcher API is how a browser hands Android's back
// gesture to an open sheet, menu or alert; without it, going back leaves the page they are on.
const IONIC_CONFIG = {
  mode: 'ios',
  experimentalCloseWatcher: true,
  scrollAssist: false,
  scrollPadding: false,
  animated: !matchMedia('(prefers-reduced-motion: reduce)').matches,
} as const;

markOnScreenKeyboard();
// Android Chrome may wake a frozen page without telling it is visible again, which the live updates and the queries
// wait for.
document.addEventListener('resume', () => document.dispatchEvent(new Event('visibilitychange', { bubbles: true })));
// The service worker shows notifications and receives files shared to the installed app, so it runs from the first visit.
navigator.serviceWorker?.register('/sw.js');

const app = createApp(App).use(IonicVue, IONIC_CONFIG).use(VueQueryPlugin, { queryClient }).use(router);
router.isReady().then(
  () => app.mount('#app'),
  (error) => createApp(StartFailure, { message: failureMessage(error) }).use(IonicVue, IONIC_CONFIG).mount('#app'),
);
