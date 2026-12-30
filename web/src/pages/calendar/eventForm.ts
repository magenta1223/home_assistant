import { createEvent, type CalendarEvent, type EventDetails, type EventTime } from '../../api/calendar';
import { dateOf, dayOf, weekdayOf } from '../../days';
import { accessOf, isAccessChosen, rememberAccess, type AccessChoice } from '../schedule/accessChoice';
import {
  choiceOf, DAYS_OF_WEEK, dayOfYearOf, frequencyOf, isValidRecurrence, NOT_REPEATING, repeatingBy, scheduleOf, type RepeatChoice,
} from '../schedule/repeatChoice';
import { daysAfter } from './calendarMonth';

const LAST_HOUR = 23;

/** Why the server refuses who takes part in an event or may see it. */
export const MISPLACED_PARTICIPANT = '참석자는 이 일정을 볼 수 있는 구성원이어야 하고, 선택한 구성원에는 나를 포함해야 합니다.';

/** What the form of an event holds. The times are kept while it is all day, and are '' when cleared, as are the days. */
export interface EventForm extends AccessChoice {
  title: string;
  allDay: boolean;
  startDay: string;
  startTime: string;
  endDay: string;
  endTime: string;
  place: string;
  memo: string;
  participantIds: string[];
  repeat: RepeatChoice;
  /** The last day it may start on when it repeats; '' for no end. */
  until: string;
}

/** The form of a new event on [day], for an hour from the next full one. */
export function emptyEventForm(day: string): EventForm {
  const start = new Date(dateOf(day).setHours(Math.min(new Date().getHours() + 1, LAST_HOUR)));
  const end = new Date(start.getTime() + 60 * 60 * 1000);
  return {
    title: '',
    allDay: false,
    startDay: day,
    startTime: timeOf(start),
    endDay: dayOf(end),
    endTime: timeOf(end),
    place: '',
    memo: '',
    participantIds: [],
    repeat: NOT_REPEATING,
    until: '',
    visibility: '',
    allowedUserIds: [],
  };
}

/** The form of [event] as it is stored. */
export function formOf({ details }: CalendarEvent): EventForm {
  const { title, place, memo, participantIds, access, recurrence } = details;
  return {
    ...whenOf(details.time),
    title,
    place,
    memo,
    participantIds: [...participantIds],
    repeat: recurrence ? choiceOf(recurrence.schedule) : NOT_REPEATING,
    until: recurrence?.until ?? '',
    visibility: access.visibility,
    allowedUserIds: [...access.allowedUserIds].sort(),
  };
}

function whenOf(time: EventTime): Pick<EventForm, 'allDay' | 'startDay' | 'startTime' | 'endDay' | 'endTime'> {
  if (time.type === 'all-day') {
    return { allDay: true, startDay: time.firstDay, startTime: '09:00', endDay: time.lastDay, endTime: '10:00' };
  }
  const [startDay, startTime] = time.start.split('T') as [string, string];
  const [endDay, endTime] = time.end.split('T') as [string, string];
  return { allDay: false, startDay, startTime, endDay, endTime };
}

/** What [form] says an event is about. */
export function detailsOf(form: EventForm): EventDetails {
  const { title, place, memo, participantIds, until } = form;
  const schedule = scheduleOf(form.repeat, form.startDay);
  return {
    title,
    time: form.allDay
      ? { type: 'all-day', firstDay: form.startDay, lastDay: form.endDay }
      : { type: 'timed', start: `${form.startDay}T${form.startTime}`, end: `${form.endDay}T${form.endTime}` },
    place,
    memo,
    participantIds,
    access: accessOf(form),
    recurrence: schedule && { schedule, until: until || undefined },
  };
}

/** Creates the event [form] describes, and remembers who may see it for the next one. */
export async function createEventOf(form: EventForm): Promise<void> {
  const details = detailsOf(form);
  await createEvent(details);
  rememberAccess(details.access);
}

/** [form] changed to be [allDay] or not; an end at midnight is not on the day that starts then, but the last day is. */
export function lastingAllDay(form: EventForm, allDay: boolean): EventForm {
  const endDay = form.endDay && form.endTime === '00:00' ? daysAfter(form.endDay, allDay ? -1 : 1) : form.endDay;
  return { ...form, allDay, endDay };
}

/**
 * [form] with its start moved to [startDay] and [startTime]: it ends as much later as it did, and repeats on the new day
 * where its schedule leaves that out, once the whole year is typed.
 */
export function startingAt(form: EventForm, startDay: string, startTime: string): EventForm {
  const length = instantOf(form.endDay, form.endTime) - instantOf(form.startDay, form.startTime);
  const end = new Date(instantOf(startDay, startTime) + length);
  const { endDay, endTime } = Number.isNaN(end.getTime()) ? form : { endDay: dayOf(end), endTime: timeOf(end) };
  const moved = { ...form, startDay, startTime, endDay, endTime };
  if (!hasWholeYear(startDay) || startsOnSchedule(moved)) return moved;
  return { ...moved, repeat: repeatingBy(form.repeat, form.repeat.frequency, startDay) };
}

/** Whether the year of [day] is typed to its fourth digit; the field gives 0002 for the first. */
function hasWholeYear(day: string): boolean {
  return day !== '' && !day.startsWith('0');
}

/** Whether the days [form] repeats on have its first day among them, which the server asks for. */
function startsOnSchedule({ repeat, startDay }: EventForm): boolean {
  const day = dateOf(startDay);
  const lastDayOfMonth = new Date(day.getFullYear(), day.getMonth() + 1, 0).getDate();
  switch (frequencyOf(repeat, startDay)) {
    case 'WEEKLY': return repeat.daysOfWeek.includes(DAYS_OF_WEEK[weekdayOf(startDay)]!.value);
    case 'MONTHLY': return day.getDate() === Math.min(repeat.dayOfMonth, lastDayOfMonth);
    case 'YEARLY': {
      const { month, dayOfMonth } = dayOfYearOf(repeat, startDay);
      return day.getMonth() + 1 === month && day.getDate() === Math.min(dayOfMonth, lastDayOfMonth);
    }
    default: return true;
  }
}

/** Why [form] cannot be saved with its times, or '' when it can. */
export function timeProblemOf(form: EventForm): string {
  const { allDay, startDay, startTime, endDay, endTime, until } = form;
  if (!startDay || !endDay || (!allDay && (!startTime || !endTime))) return '시작과 종료를 정하세요.';
  if (allDay ? endDay < startDay : `${endDay}T${endTime}` <= `${startDay}T${startTime}`) return '종료는 시작보다 뒤여야 합니다.';
  if (!startsOnSchedule(form)) return '시작일은 반복하는 날이어야 합니다.';
  if (frequencyOf(form.repeat, startDay) && until && until < startDay) return '반복 종료일은 시작일보다 앞설 수 없습니다.';
  return '';
}

/** Whether [form] has all an event needs. */
export function isEventSaveable(form: EventForm): boolean {
  const schedule = scheduleOf(form.repeat, form.startDay);
  return form.title.trim() !== '' && timeProblemOf(form) === '' && isAccessChosen(form) &&
    (!schedule || isValidRecurrence(schedule));
}

function instantOf(day: string, time: string): number {
  return new Date(`${day}T${time}`).getTime();
}

function timeOf(date: Date): string {
  return [date.getHours(), date.getMinutes()].map((part) => String(part).padStart(2, '0')).join(':');
}
