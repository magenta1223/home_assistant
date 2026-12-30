import type { EventTime } from '../../api/calendar';
import { dateOf } from '../../days';

/** What the list of a day tells of when something is: its start there, and its whole period when that says more. */
export interface WhenOnDay {
  start: string;
  period: string;
}

/** When [time] is, told in the list of [day]: one that began on an earlier day goes on from its start. */
export function whenOn(time: EventTime, day: string): WhenOnDay {
  if (time.type === 'all-day') {
    const { firstDay, lastDay } = time;
    return { start: '종일', period: firstDay === lastDay ? '' : `${shortDay(firstDay)} ~ ${shortDay(lastDay)}` };
  }
  const [startDay, startTime] = time.start.split('T') as [string, string];
  const [endDay, endTime] = time.end.split('T') as [string, string];
  if (startDay === endDay) return { start: startTime, period: `${startTime} ~ ${endTime}` };
  return {
    start: startDay === day ? startTime : '계속',
    period: `${shortDay(startDay)} ${startTime} ~ ${shortDay(endDay)} ${endTime}`,
  };
}

function shortDay(day: string): string {
  return dateOf(day).toLocaleDateString('ko-KR', { month: 'long', day: 'numeric' });
}
