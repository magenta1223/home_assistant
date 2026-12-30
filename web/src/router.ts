import type { RouteLocationNormalized } from 'vue-router';
import { createRouter, createWebHistory } from '@ionic/vue-router';
import { queryClient, sessionQuery } from './queries';
import TabsLayout from './layout/TabsLayout.vue';
import LoginPage from './pages/LoginPage.vue';
import ConversationPage from './pages/ConversationPage.vue';
import FinancePage from './pages/finance/FinancePage.vue';
import FamilyPage from './pages/FamilyPage.vue';
import KnowledgePage from './pages/knowledge/KnowledgePage.vue';
import AdminPage from './pages/AdminPage.vue';
import SchedulePage from './pages/schedule/SchedulePage.vue';
import { lastSide, pathOf, SIDES } from './pages/schedule/scheduleSide';

const LOGIN_PATH = '/login';
/** The page the bare address and any unknown path open. */
const HOME_PATH = '/conversation';

/** The pages of the app: login on its own, the rest inside the tab bar and only after login. */
export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: LOGIN_PATH, component: LoginPage },
    {
      path: '/',
      component: TabsLayout,
      children: [
        { path: '', redirect: HOME_PATH },
        { path: 'conversation', component: ConversationPage },
        { path: 'finance', component: FinancePage },
        {
          path: 'schedule',
          component: SchedulePage,
          // Ionic's swipe from the left edge goes back to another page, and all of the schedule is on this one. With reduced
          // motion Ionic would take the swipe for a page change all the same, and leave the next tab opened blank.
          meta: { isSwipeBackOff: true },
          redirect: () => pathOf(lastSide()),
          // The page shows the side itself. As its children, the addresses of both sides open the same page for Ionic,
          // which would build the page anew for each switch otherwise. A route without a component needs a name.
          children: SIDES.map(({ value, path }) => ({ path, name: value, components: {} })),
        },
        // Notifications of todos open this address with the todo's id in the query, which the redirect keeps.
        { path: 'todo', redirect: pathOf('todos') },
        { path: 'family', component: FamilyPage },
        { path: 'knowledge', component: KnowledgePage },
        { path: 'admin', component: AdminPage },
      ],
    },
    { path: '/:path(.*)*', redirect: HOME_PATH },
  ],
});

// Without a login every page opens the login page, and with one the login page opens the page that asked for it.
router.beforeEach(async (to) => {
  const session = await queryClient.query({ ...sessionQuery, staleTime: 'static' });
  if (to.path === LOGIN_PATH) return session ? requestedPath(to) : true;
  return session ? true : { path: LOGIN_PATH, query: { redirect: to.fullPath } };
});

/** The page a login page was opened for. */
function requestedPath(login: RouteLocationNormalized): string {
  return typeof login.query.redirect === 'string' ? login.query.redirect : HOME_PATH;
}
