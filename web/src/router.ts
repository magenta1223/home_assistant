import { createRouter, createWebHistory } from '@ionic/vue-router';
import { isSignedIn } from './session';
import TabsLayout from './layout/TabsLayout.vue';
import LoginPage from './pages/LoginPage.vue';
import ConversationPage from './pages/ConversationPage.vue';
import FinancePage from './pages/finance/FinancePage.vue';
import TodoPage from './pages/todo/TodoPage.vue';
import FamilyPage from './pages/FamilyPage.vue';
import KnowledgePage from './pages/knowledge/KnowledgePage.vue';
import AdminPage from './pages/AdminPage.vue';

declare module 'vue-router' {
  interface RouteMeta {
    /** Open without logging in. */
    public?: boolean;
  }
}

/** The page the bare address and any unknown path open. */
const HOME_PATH = '/conversation';

/** The pages of the app: login on its own, the rest inside the tab bar and only after login. */
export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: LoginPage, meta: { public: true } },
    {
      path: '/',
      component: TabsLayout,
      children: [
        { path: '', redirect: HOME_PATH },
        { path: 'conversation', component: ConversationPage },
        { path: 'finance', component: FinancePage },
        { path: 'todo', component: TodoPage },
        { path: 'family', component: FamilyPage },
        { path: 'knowledge', component: KnowledgePage },
        { path: 'admin', component: AdminPage },
      ],
    },
    { path: '/:path(.*)*', redirect: HOME_PATH },
  ],
});

router.beforeEach(async (to) =>
  to.meta.public || await isSignedIn() ? true : { path: '/login', query: { redirect: to.fullPath } });
