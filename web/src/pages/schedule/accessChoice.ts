import type { Access, Visibility } from '../../api/access';
import type { HouseholdMember } from '../../api/household';

// Named for the todos it was first kept for; another name would lose the choice devices already hold.
const LAST_ACCESS = 'todo-last-access';

/** Who may see something as a form holds it: '' until chosen, with the ticked members when they are chosen. */
export interface AccessChoice {
  visibility: Visibility | '';
  allowedUserIds: string[];
}

/** Whether who may see it is settled: the whole household, or at least one ticked member. */
export function isAccessChosen({ visibility, allowedUserIds }: AccessChoice): boolean {
  return visibility === 'HOUSEHOLD' || (visibility === 'RESTRICTED' && allowedUserIds.length > 0);
}

/** The access a chosen [choice] gives. */
export function accessOf({ visibility, allowedUserIds }: AccessChoice): Access {
  return { visibility: visibility as Visibility, allowedUserIds: visibility === 'RESTRICTED' ? allowedUserIds : [] };
}

/** The choice remembered on this device, or none before the first or when it names someone not in [members]. */
export function lastAccessChoice(members: HouseholdMember[]): AccessChoice {
  const stored = localStorage.getItem(LAST_ACCESS);
  const last = stored === null ? null : JSON.parse(stored) as Access;
  const isCurrent = last?.allowedUserIds.every((id) => members.some((member) => member.userId === id));
  return last && isCurrent ? last : { visibility: '', allowedUserIds: [] };
}

/** Remembers on this device who may see what was just added, for the next one. */
export function rememberAccess(access: Access) {
  localStorage.setItem(LAST_ACCESS, JSON.stringify(access));
}
