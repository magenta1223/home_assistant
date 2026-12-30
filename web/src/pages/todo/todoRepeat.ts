import type { Recurrence } from '../../api/todos';
import { choiceOf, frequencyOf, NOT_REPEATING, scheduleOf, type RepeatChoice } from '../schedule/repeatChoice';

/** How a todo repeats as the form holds it: on set days, or counted from the day it is completed. */
export interface TodoRepeatChoice extends RepeatChoice {
  basis: 'SCHEDULE' | 'COMPLETION';
}

/** The choice of a todo that does not repeat, from which a new one starts. */
export const TODO_NOT_REPEATING: TodoRepeatChoice = { ...NOT_REPEATING, basis: 'SCHEDULE' };

/** The choice that gives [recurrence]. */
export function repeatChoiceOf(recurrence: Recurrence): TodoRepeatChoice {
  if (recurrence.type !== 'after-completion') return { ...choiceOf(recurrence), basis: 'SCHEDULE' };
  const { frequency, interval } = recurrence;
  return { ...NOT_REPEATING, interval, frequency, basis: 'COMPLETION' };
}

/** The recurrence [choice] gives a todo due on [due], or undefined when it does not repeat. */
export function recurrenceOf(choice: TodoRepeatChoice, due: string): Recurrence | undefined {
  const frequency = frequencyOf(choice, due);
  if (frequency === '') return undefined;
  if (choice.basis === 'SCHEDULE') return scheduleOf(choice, due);
  return { type: 'after-completion', frequency, interval: Number(choice.interval) };
}

/** Whether two recurrences have the same fields, each with the days of a week in its order. */
export function sameRecurrence(before: Recurrence | undefined, after: Recurrence | undefined): boolean {
  const fields = ['type', 'frequency', 'interval', 'daysOfWeek', 'dayOfMonth', 'month'];
  return JSON.stringify(before, fields) === JSON.stringify(after, fields);
}
