import type { DayOfWeek, Recurrence, RecurrenceFrequency } from '../../api/todos';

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

/** How often a todo repeats, with the names of that and of the periods an interval counts. */
export const FREQUENCIES: { value: RecurrenceFrequency; name: string; period: string }[] = [
  { value: 'DAILY', name: '매일', period: '일' },
  { value: 'WEEKLY', name: '매주', period: '주' },
  { value: 'MONTHLY', name: '매월', period: '개월' },
  { value: 'YEARLY', name: '매년', period: '년' },
];

/** The month and day a todo repeats on each year. */
interface DayOfYear {
  month: number;
  dayOfMonth: number;
}

/** How a todo repeats as the form holds it: '' for not at all. */
export interface RepeatChoice {
  frequency: RecurrenceFrequency | '';
  interval: number | string;
  basis: 'SCHEDULE' | 'COMPLETION';
  daysOfWeek: DayOfWeek[];
  dayOfMonth: number;
  /** The day a stored todo repeats on each year; left out for one that is to repeat on its due day. */
  dayOfYear?: DayOfYear;
}

/** The choice of a todo that does not repeat, from which a new one starts. */
export const NOT_REPEATING: RepeatChoice = { frequency: '', interval: 1, basis: 'SCHEDULE', daysOfWeek: [], dayOfMonth: 1 };

/** The choice that gives [recurrence]. */
export function repeatChoiceOf(recurrence: Recurrence): RepeatChoice {
  const { interval } = recurrence;
  switch (recurrence.type) {
    case 'daily': return { ...NOT_REPEATING, interval, frequency: 'DAILY' };
    case 'weekly': return { ...NOT_REPEATING, interval, frequency: 'WEEKLY', daysOfWeek: recurrence.daysOfWeek };
    case 'monthly': return { ...NOT_REPEATING, interval, frequency: 'MONTHLY', dayOfMonth: recurrence.dayOfMonth };
    case 'yearly': {
      const { month, dayOfMonth } = recurrence;
      return { ...NOT_REPEATING, interval, frequency: 'YEARLY', dayOfYear: { month, dayOfMonth } };
    }
    case 'after-completion': return { ...NOT_REPEATING, interval, frequency: recurrence.frequency, basis: 'COMPLETION' };
  }
}

/** [choice] changed to repeat by [frequency], on the day of the week, month or year [due] is. */
export function repeatingBy(choice: RepeatChoice, frequency: RepeatChoice['frequency'], due: string): RepeatChoice {
  const day = new Date(`${due}T00:00`);
  return {
    ...choice,
    frequency,
    daysOfWeek: [DAYS_OF_WEEK[(day.getDay() + 6) % 7]!.value],
    dayOfMonth: day.getDate(),
    dayOfYear: undefined,
  };
}

/** The day a todo due on [due] repeats on each year by [choice]. */
export function dayOfYearOf(choice: RepeatChoice, due: string): DayOfYear {
  const day = new Date(`${due}T00:00`);
  return choice.dayOfYear ?? { month: day.getMonth() + 1, dayOfMonth: day.getDate() };
}

/** How often a todo due on [due] repeats by [choice]: '' for not at all, as without a due day. */
export function frequencyOf(choice: RepeatChoice, due: string): RepeatChoice['frequency'] {
  return due ? choice.frequency : '';
}

/** The recurrence [choice] gives a todo due on [due], or undefined when it does not repeat. */
export function recurrenceOf(choice: RepeatChoice, due: string): Recurrence | undefined {
  const frequency = frequencyOf(choice, due);
  const interval = Number(choice.interval);
  if (frequency === '') return undefined;
  if (choice.basis === 'COMPLETION') return { type: 'after-completion', frequency, interval };
  switch (frequency) {
    case 'DAILY': return { type: 'daily', interval };
    case 'WEEKLY': return { type: 'weekly', interval, daysOfWeek: choice.daysOfWeek };
    case 'MONTHLY': return { type: 'monthly', interval, dayOfMonth: choice.dayOfMonth };
    case 'YEARLY': return { type: 'yearly', interval, ...dayOfYearOf(choice, due) };
  }
}

/** Whether [recurrence] is one the server takes: an interval in its range and, each week, a day of the week. */
export function isValidRecurrence(recurrence: Recurrence): boolean {
  const { interval } = recurrence;
  return Number.isInteger(interval) && interval >= 1 && interval <= LONGEST_INTERVAL &&
    (recurrence.type !== 'weekly' || recurrence.daysOfWeek.length > 0);
}

/** Whether two recurrences have the same fields, each with the days of a week in its order. */
export function sameRecurrence(before: Recurrence | undefined, after: Recurrence | undefined): boolean {
  const fields = ['type', 'frequency', 'interval', 'daysOfWeek', 'dayOfMonth', 'month'];
  return JSON.stringify(before, fields) === JSON.stringify(after, fields);
}
