/** Whether a record is for the chosen members or the whole household. */
export type Audience = 'restricted' | 'household';

/** Whether who may see a record is settled: the whole household, or at least one chosen member. */
export function isAudienceChosen(audience: Audience, allowedUserIds: string[]): boolean {
  return audience === 'household' || allowedUserIds.length > 0;
}
