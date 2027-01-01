import { infiniteQueryOptions, QueryClient, queryOptions } from '@tanstack/vue-query';
import { findSession } from './api/auth';
import { HttpError } from './api/http';
import { listMembers } from './api/household';
import { findKnowledgeProposals } from './api/knowledge';
import { findNotifications } from './api/notifications';
import { findDeployedBundles } from './api/webApp';

/**
 * The data the pages read from the server. A failure that may pass, such as a lost connection, is tried again; an answer
 * that would stay the same, such as 403, is not. Requests go out even when the browser reports being offline, so the
 * failure shows instead of an endless wait.
 */
export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      networkMode: 'always',
      retry: (failures, error) => failures < 2 && !(error instanceof HttpError && error.status < 500),
    },
    mutations: { networkMode: 'always' },
  },
});

/** What the key of every query of spending starts with. */
export const SPENDING_KEY = ['spending'];

/** What the key of every query of calendar events starts with. */
export const CALENDAR_EVENTS_KEY = ['calendarEvents'];

/** The key of the user's latest imports. */
export const IMPORT_JOBS_KEY = ['importJobs'];

/** What the chat proposes to remember, waiting for the user to save or dismiss it. */
export const knowledgeProposalsQuery = queryOptions({
  queryKey: ['knowledgeProposals'],
  queryFn: ({ signal }) => findKnowledgeProposals(signal),
});

/** The notifications the user received, newest first, in pages that go back in time until one is empty. */
export const notificationsQuery = infiniteQueryOptions({
  queryKey: ['notifications'],
  queryFn: ({ pageParam, signal }) => findNotifications(pageParam, signal),
  initialPageParam: null as number | null,
  getNextPageParam: (lastPage) => lastPage.notifications.at(-1)?.id,
});

/** The login session of this device, or null when it is not logged in; an admin changing the user's role changes it too. */
export const sessionQuery = queryOptions({
  queryKey: ['session'],
  queryFn: ({ signal }) => findSession(signal),
});

/** The bundles of the web app version the server serves now. */
export const deployedBundlesQuery = queryOptions({
  queryKey: ['deployedBundles'],
  queryFn: ({ signal }) => findDeployedBundles(signal),
});

/** The members of the caller's household; empty when they are in none. */
export const membersQuery = queryOptions({
  queryKey: ['members'],
  queryFn: ({ signal }) => listMembers(signal),
});
