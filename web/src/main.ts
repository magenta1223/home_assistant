import { createApp } from 'vue';
import { IonicVue } from '@ionic/vue';
import App from './App.vue';
import { router } from './router';
import { onUnauthorized } from './api/http';
import { rememberSignedIn } from './session';
import { fitAppToVisibleViewport } from './visibleViewport';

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

// The iOS look on every device, so an Android phone shows the same screens as an iPhone.
const app = createApp(App).use(IonicVue, { mode: 'ios' }).use(router);

fitAppToVisibleViewport();
router.isReady().then(() => app.mount('#app'));
