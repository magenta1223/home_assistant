import type { Access } from './access';
import { jsonRequest, request } from './http';
import type { RecurrenceSchedule } from './recurrence';

/** When an event is: from one local time to another as YYYY-MM-DDTHH:MM, or all day from one day to another. */
export type EventTime =
  | { type: 'timed'; start: string; end: string }
  | { type: 'all-day'; firstDay: string; lastDay: string };

/** What an event is about; the time of one that repeats is that of its first occurrence. */
export interface EventDetails {
  title: string;
  time: EventTime;
  place: string;
  memo: string;
  participantIds: string[];
  access: Access;
  /** How it repeats, until the last day it may start on when that is set. */
  recurrence?: { schedule: RecurrenceSchedule; until?: string };
}

export interface CalendarEvent {
  id: string;
  details: EventDetails;
  createdBy: string;
  /** Which save of the event this is; a change names the one it was decided on. */
  version: number;
}

/** One time an event takes place. */
export interface Occurrence {
  time: EventTime;
  event: CalendarEvent;
}

/** Which occurrences to list. */
export interface OccurrenceSearch {
  from: string;
  to: string;
  /** Only events this member takes part in, 'me' for the caller; '' for all. */
  participant: string;
}

/** The occurrences that share a day with [from] to [to], by when they start; answers 403 to a caller in no household. */
export async function listOccurrences({ from, to, participant }: OccurrenceSearch, signal?: AbortSignal): Promise<Occurrence[]> {
  const query = new URLSearchParams({ from, to });
  if (participant) query.set('participant', participant);
  return (await request<{ occurrences: Occurrence[] }>(`/api/calendar/occurrences?${query}`, { signal })).occurrences;
}

/** An event the caller can see; answers 404 when there is none. */
export async function findEvent(id: string): Promise<CalendarEvent> {
  return request<CalendarEvent>(eventUrl(id));
}

/** Creates an event; answers 400 when someone who takes part may not see it or the chosen members leave out the caller. */
export async function createEvent(details: EventDetails): Promise<void> {
  await request('/api/calendar/events', jsonRequest('POST', details));
}

/**
 * Changes every occurrence of [event], as it was read, to [details]; answers 412 when someone changed it since, 400
 * as createEvent does or when no occurrence would be left, and 403 when who may see it changes and the caller neither
 * made it nor is an admin.
 */
export async function updateEvent(event: CalendarEvent, details: EventDetails): Promise<void> {
  await request(eventUrl(event.id), jsonRequest('PUT', details, ifUnchanged(event)));
}

/**
 * Leaves out the occurrence of an event that starts on [day]; answers 412 when someone changed the event since it was
 * read, and 400 when it is the last occurrence left or none starts that day.
 */
export async function excludeOccurrence(event: CalendarEvent, day: string): Promise<void> {
  await request(`${eventUrl(event.id)}/occurrences/${day}`, { method: 'DELETE', headers: ifUnchanged(event) });
}

/** Deletes an event with every occurrence; answers 403 unless the caller made it or is an admin. */
export async function deleteEvent({ id }: CalendarEvent): Promise<void> {
  await request(eventUrl(id), { method: 'DELETE' });
}

function eventUrl(id: string): string {
  return `/api/calendar/events/${encodeURIComponent(id)}`;
}

function ifUnchanged({ version }: CalendarEvent): Record<string, string> {
  return { 'If-Match': `"${version}"` };
}
