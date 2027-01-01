import type { Occurrence } from '../../api/calendar';
import type { Todo } from '../../api/todos';
import { dateOf, dayOf, weekdayOf } from '../../days';
import { OPEN_STATUSES } from '../todo/todoOptions';

/** The rows a week has under its day numbers. */
export const LANES = 3;

/** An occurrence or a todo as the month shows it: its title on each day from the first to the last. */
export interface CalendarEntry {
  key: string;
  title: string;
  kind: 'event' | 'todo';
  /** Whether it is a todo that is done or canceled. */
  closed: boolean;
  firstDay: string;
  lastDay: string;
}

/** An entry in the row of a week it is shown in, from the day at [column] over [span] days. */
export interface PlacedEntry {
  entry: CalendarEntry;
  lane: number;
  column: number;
  span: number;
}

/** What a week shows: the entries that have room, and how many of each day do not. */
export interface WeekLayout {
  placed: PlacedEntry[];
  hiddenCounts: number[];
}

/** The weeks from Monday that [day]'s month is in, each with its seven days, among them days of the months beside it. */
export function weeksOfMonth(day: string): string[][] {
  const first = firstOfMonth(day, 0);
  const weeks: string[][] = [];
  for (let monday = daysAfter(first, -weekdayOf(first)); monday < firstOfMonth(first, 1); monday = daysAfter(monday, 7)) {
    weeks.push(Array.from({ length: 7 }, (_, weekday) => daysAfter(monday, weekday)));
  }
  return weeks;
}

/** The first day of the month [months] after that of [day]. */
export function firstOfMonth(day: string, months: number): string {
  const date = dateOf(day);
  return dayOf(new Date(date.getFullYear(), date.getMonth() + months, 1));
}

/** Whether [day] is in the month of [other]. */
export function isInMonthOf(day: string, other: string): boolean {
  return firstOfMonth(day, 0) === firstOfMonth(other, 0);
}

/** The day [days] days after [day], or before it when negative. */
export function daysAfter(day: string, days: number): string {
  const date = dateOf(day);
  date.setDate(date.getDate() + days);
  return dayOf(date);
}

/** The entry of an [occurrence]; one that ends at midnight is not on the day that starts then. */
export function entryOfOccurrence({ time, event }: Occurrence): CalendarEntry {
  const [firstDay, lastDay] = time.type === 'all-day'
    ? [time.firstDay, time.lastDay]
    : [time.start.slice(0, 10), dayOf(new Date(new Date(time.end).getTime() - 1))];
  return { key: `${event.id} ${firstDay}`, title: event.details.title, kind: 'event', closed: false, firstDay, lastDay };
}

/** The entry of a [todo], on the day it is due. */
export function entryOfTodo({ id, title, status, due }: Todo & { due: string }): CalendarEntry {
  return { key: id, title, kind: 'todo', closed: !OPEN_STATUSES.includes(status), firstDay: due, lastDay: due };
}

/** Whether [entry] is on [day]. */
export function isOn(entry: CalendarEntry, day: string): boolean {
  return entry.firstDay <= day && day <= entry.lastDay;
}

/**
 * Places [entries] in the lanes of the week of [days]: those that last longest in it first, so their bars stay on top,
 * and the others in the order given. A day with more than its lanes hold keeps the last lane free for telling how many
 * are hidden.
 */
export function layoutWeek(days: string[], entries: CalendarEntry[]): WeekLayout {
  const lanes: PlacedEntry[][] = [];
  const inWeek = entries.filter((entry) => days.some((day) => isOn(entry, day))).map((entry) => {
    const column = days.findIndex((day) => isOn(entry, day));
    return { entry, column, span: days.filter((day) => isOn(entry, day)).length };
  });
  for (const bar of inWeek.sort((one, other) => other.span - one.span)) {
    const free = lanes.findIndex((lane) => !lane.some((placed) => overlap(placed, bar)));
    const lane = free === -1 ? lanes.length : free;
    (lanes[lane] ??= []).push({ ...bar, lane });
  }
  const overflowing = lanes.slice(LANES).flat();
  const inLastLane = lanes[LANES - 1] ?? [];
  const displaced = inLastLane.filter((placed) => overflowing.some((other) => overlap(placed, other)));
  const hidden = [...overflowing, ...displaced];
  return {
    placed: lanes.slice(0, LANES).flat().filter((placed) => !displaced.includes(placed)),
    hiddenCounts: days.map((day) => hidden.filter(({ entry }) => isOn(entry, day)).length),
  };
}

function overlap(one: Pick<PlacedEntry, 'column' | 'span'>, other: Pick<PlacedEntry, 'column' | 'span'>): boolean {
  return one.column < other.column + other.span && other.column < one.column + one.span;
}
