/** The day [days] days from today on this device, as YYYY-MM-DD, the form every day here has. */
export function dayFromToday(days: number): string {
  const day = new Date();
  day.setDate(day.getDate() + days);
  return dayOf(day);
}

/** The day [date] is on this device; a year still being typed, such as 20, gets its zeros in front too. */
export function dayOf(date: Date): string {
  const [month, dayOfMonth] = [date.getMonth() + 1, date.getDate()].map((part) => String(part).padStart(2, '0'));
  return `${String(date.getFullYear()).padStart(4, '0')}-${month}-${dayOfMonth}`;
}

/** The start of [day] on this device. */
export function dateOf(day: string): Date {
  return new Date(`${day}T00:00`);
}

/** The place of [day] in its week, from 0 for Monday. */
export function weekdayOf(day: string): number {
  return (dateOf(day).getDay() + 6) % 7;
}
