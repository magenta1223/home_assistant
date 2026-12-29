/** Whether a record is for the chosen members or the whole household. */
export type Audience = 'restricted' | 'household';

/** How a request names who may see a record; the whole household is named without its members. */
export function viewersOf(audience: Audience, allowedUserIds: string[]) {
  const householdVisible = audience === 'household';
  return { householdVisible, allowedUserIds: householdVisible ? [] : allowedUserIds };
}

/** Whether who may see a record is settled: the whole household, or at least one chosen member. */
export function isAudienceChosen(audience: Audience, allowedUserIds: string[]): boolean {
  return audience === 'household' || allowedUserIds.length > 0;
}
