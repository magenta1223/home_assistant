import type { Access } from './access';
import { request } from './http';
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
