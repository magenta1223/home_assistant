import { jsonRequest, request } from './http';

/** A notification the user received; [path] is the page of the app it opens. */
export interface ReceivedNotification {
  id: number;
  title: string;
  body: string;
  path: string;
  receivedAt: string;
  read: boolean;
}

/** Some notifications, newest first, and how many of all the user received were never listed to them. */
export interface NotificationPage {
  notifications: ReceivedNotification[];
  unseenCount: number;
}

/** The newest notifications of the user, or the next ones older than the one with the id [before]. */
export function findNotifications(before: number | null, signal?: AbortSignal): Promise<NotificationPage> {
  return request(`/api/notifications${before === null ? '' : `?before=${before}`}`, { signal });
}

/** Takes the notifications up to the one with the id [upTo] as seen, which means they were listed to the user. */
export async function markNotificationsSeen(upTo: number): Promise<void> {
  await request('/api/notifications/seen', jsonRequest('POST', { upTo }));
}

/** Takes every notification that opens [path] as read. */
export async function markNotificationsReadByPath(path: string): Promise<void> {
  await request('/api/notifications/read-by-path', jsonRequest('POST', { path }));
}

/** Takes the notifications up to the one with the id [upTo] as read. */
export async function markAllNotificationsRead(upTo: number): Promise<void> {
  await request('/api/notifications/read-all', jsonRequest('POST', { upTo }));
}
