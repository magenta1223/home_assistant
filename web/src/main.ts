import { createApp } from 'vue';
import { IonicVue } from '@ionic/vue';
import App from './App.vue';
import { router } from './router';
import { onUnauthorized } from './api/http';
import { rememberSignedIn } from './session';
import { markOnScreenKeyboard } from './keyboardState';

import '@ionic/vue/css/core.css';
import '@ionic/vue/css/normalize.css';
import '@ionic/vue/css/structure.css';
import '@ionic/vue/css/typography.css';
import '@ionic/vue/css/palettes/dark.system.css';
import './theme.css';

// A session the server ended sends the user to log in, then back to the page they were on.
onUnauthorized(() => {
  rememberSignedIn(false);
  router.push({ path: '/login', query: { redirect: router.currentRoute.value.fullPath } });
});

// The iOS look on every device, so an Android phone shows the same screens as an iPhone. The browser shrinks the page
// for an on-screen keyboard (interactive-widget in index.html), so Ionic's own iOS keyboard shims, which move a focused
// field and pad the content, would move the page a second time.
const app = createApp(App).use(IonicVue, { mode: 'ios', scrollAssist: false, scrollPadding: false }).use(router);

markOnScreenKeyboard();
// The service worker shows notifications and receives files shared to the installed app, so it runs from the first visit.
navigator.serviceWorker?.register('/sw.js');
router.isReady().then(() => app.mount('#app'));
