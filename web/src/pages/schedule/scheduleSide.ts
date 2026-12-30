const LAST_SIDE = 'schedule-last-side';

/** The two sides of the schedule tab, in the order the user switches between them. */
export const SIDES = [
  { value: 'calendar', name: '달력', path: '/schedule/calendar' },
  { value: 'todos', name: '할 일', path: '/schedule/todos' },
] as const;

export type ScheduleSide = (typeof SIDES)[number]['value'];

/** The address of [side]. */
export function pathOf(side: ScheduleSide): string {
  return SIDES.find((option) => option.value === side)!.path;
}

/** The side last chosen on this device, the calendar before the first choice. */
export function lastSide(): ScheduleSide {
  return localStorage.getItem(LAST_SIDE) as ScheduleSide | null ?? 'calendar';
}

/** Has the schedule tab open [side] from now on. */
export function rememberSide(side: ScheduleSide) {
  localStorage.setItem(LAST_SIDE, side);
}
