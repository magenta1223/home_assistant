import { createRouter, createWebHistory } from '@ionic/vue-router';
import TabsLayout from './layout/TabsLayout.vue';
import AdminPage from './pages/AdminPage.vue';

/** The pages of this app, each inside the tab bar. */
export const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      component: TabsLayout,
      children: [{ path: 'admin', component: AdminPage }],
    },
    // Any other path is a page the server still serves as its own document, so the browser loads it in full.
    {
      path: '/:path(.*)*',
      component: { render: () => null },
      beforeEnter: (to) => {
        window.location.assign(to.fullPath);
        return false;
      },
    },
  ],
});
