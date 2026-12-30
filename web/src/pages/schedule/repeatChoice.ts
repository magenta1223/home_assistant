import type { DayOfWeek, RecurrenceFrequency, RecurrenceSchedule } from '../../api/recurrence';
import { dateOf, weekdayOf } from '../../days';

/** The longest interval the server takes. */
export const LONGEST_INTERVAL = 999;

/** The days of the week in the order a week has them, with their names. */
export const DAYS_OF_WEEK: { value: DayOfWeek; name: string }[] = [
  { value: 'MONDAY', name: '월' },
  { value: 'TUESDAY', name: '화' },
  { value: 'WEDNESDAY', name: '수' },
  { value: 'THURSDAY', name: '목' },
  { value: 'FRIDAY', name: '금' },
  { value: 'SATURDAY', name: '토' },
  { value: 'SUNDAY', name: '일' },
];

/** How often something repeats, with the names of that and of the periods an interval counts. */
export const FREQUENCIES: { value: RecurrenceFrequency; name: string; period: string }[] = [
  { value: 'DAILY', name: '매일', period: '일' },
  { value: 'WEEKLY', name: '매주', period: '주' },
  { value: 'MONTHLY', name: '매월', period: '개월' },
  { value: 'YEARLY', name: '매년', period: '년' },
];

/** The month and day something repeats on each year. */
interface DayOfYear {
  month: number;
  dayOfMonth: number;
}

/** The days something repeats on as a form holds them: '' for not at all. */
export interface RepeatChoice {
  frequency: RecurrenceFrequency | '';
  interval: number | string;
  daysOfWeek: DayOfWeek[];
  dayOfMonth: number;
  /** The day something stored repeats on each year; left out for what is to repeat on the day it is on. */
  dayOfYear?: DayOfYear;
}

/** The choice of what does not repeat, from which a new one starts. */
export const NOT_REPEATING: RepeatChoice = { frequency: '', interval: 1, daysOfWeek: [], dayOfMonth: 1 };

/** The choice that gives [schedule]. */
export function choiceOf(schedule: RecurrenceSchedule): RepeatChoice {
  const { interval } = schedule;
  switch (schedule.type) {
    case 'daily': return { ...NOT_REPEATING, interval, frequency: 'DAILY' };
    case 'weekly': return { ...NOT_REPEATING, interval, frequency: 'WEEKLY', daysOfWeek: schedule.daysOfWeek };
    case 'monthly': return { ...NOT_REPEATING, interval, frequency: 'MONTHLY', dayOfMonth: schedule.dayOfMonth };
    case 'yearly': {
      const { month, dayOfMonth } = schedule;
      return { ...NOT_REPEATING, interval, frequency: 'YEARLY', dayOfYear: { month, dayOfMonth } };
    }
  }
}

/** [choice] changed to repeat by [frequency], on the day of the week, month or year [day] is. */
export function repeatingBy(choice: RepeatChoice, frequency: RepeatChoice['frequency'], day: string): RepeatChoice {
  return {
    ...choice,
    frequency,
    daysOfWeek: [DAYS_OF_WEEK[weekdayOf(day)]!.value],
    dayOfMonth: dateOf(day).getDate(),
    dayOfYear: undefined,
  };
}

/** The day each year on which what is on [day] repeats by [choice]. */
export function dayOfYearOf(choice: RepeatChoice, day: string): DayOfYear {
  const date = dateOf(day);
  return choice.dayOfYear ?? { month: date.getMonth() + 1, dayOfMonth: date.getDate() };
}

/** How often what is on [day] repeats by [choice]: '' for not at all, as without a day. */
export function frequencyOf(choice: RepeatChoice, day: string): RepeatChoice['frequency'] {
  return day ? choice.frequency : '';
}

/** The schedule [choice] gives what is on [day], or undefined when it does not repeat. */
export function scheduleOf(choice: RepeatChoice, day: string): RecurrenceSchedule | undefined {
  const interval = Number(choice.interval);
  switch (frequencyOf(choice, day)) {
    case '': return undefined;
    case 'DAILY': return { type: 'daily', interval };
    case 'WEEKLY': return { type: 'weekly', interval, daysOfWeek: choice.daysOfWeek };
    case 'MONTHLY': return { type: 'monthly', interval, dayOfMonth: choice.dayOfMonth };
    case 'YEARLY': return { type: 'yearly', interval, ...dayOfYearOf(choice, day) };
  }
}

/** Whether [recurrence] is one the server takes: an interval in its range and, each week, a day of the week. */
export function isValidRecurrence(recurrence: { interval: number; daysOfWeek?: DayOfWeek[] }): boolean {
  const { interval, daysOfWeek } = recurrence;
  return Number.isInteger(interval) && interval >= 1 && interval <= LONGEST_INTERVAL &&
    (daysOfWeek === undefined || daysOfWeek.length > 0);
}
