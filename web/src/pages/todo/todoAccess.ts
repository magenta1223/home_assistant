import type { HouseholdMember } from '../../api/household';
import { createTodo, type TodoAccess, type TodoFields, type TodoVisibility } from '../../api/todos';

const LAST_ACCESS = 'todo-last-access';

/** Why the server refuses who a todo is assigned to or shared with. */
export const MISPLACED_ASSIGNEE = '담당자는 이 할 일을 볼 수 있는 구성원이어야 하고, 선택한 구성원에는 나를 포함해야 합니다.';

/** Who may see a top-level todo as a form holds it: '' until chosen, with the ticked members when they are chosen. */
export interface AccessChoice {
  visibility: TodoVisibility | '';
  allowedUserIds: string[];
}

/** What was typed of a new top-level todo in the quick-add sheet, which the detail sheet goes on with. */
export type TodoDraft = AccessChoice & { title: string };

/** Whether who may see a todo is settled: the whole household, or at least one ticked member. */
export function isAccessChosen({ visibility, allowedUserIds }: AccessChoice): boolean {
  return visibility === 'HOUSEHOLD' || (visibility === 'RESTRICTED' && allowedUserIds.length > 0);
}

/** The access a chosen [choice] gives a todo. */
export function accessOf({ visibility, allowedUserIds }: AccessChoice): TodoAccess {
  return { visibility: visibility as TodoVisibility, allowedUserIds: visibility === 'RESTRICTED' ? allowedUserIds : [] };
}

/** The access last given to a new todo on this device, or none chosen before the first or when it names someone not in [members]. */
export function lastAccessChoice(members: HouseholdMember[]): AccessChoice {
  const stored = localStorage.getItem(LAST_ACCESS);
  const last = stored === null ? null : JSON.parse(stored) as TodoAccess;
  const isCurrent = last?.allowedUserIds.every((id) => members.some((member) => member.userId === id));
  return last && isCurrent ? last : { visibility: '', allowedUserIds: [] };
}

/** Creates a top-level todo seen by whoever the chosen [choice] says, and remembers the choice for the next one. */
export async function createTopLevelTodo(fields: TodoFields, choice: AccessChoice): Promise<void> {
  const access = accessOf(choice);
  await createTodo(fields, { access });
  localStorage.setItem(LAST_ACCESS, JSON.stringify(access));
}
