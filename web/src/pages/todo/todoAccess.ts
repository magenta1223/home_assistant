import { createTodo, type TodoFields } from '../../api/todos';
import { accessOf, rememberAccess, type AccessChoice } from '../schedule/accessChoice';

/** Why the server refuses who a todo is assigned to or shared with. */
export const MISPLACED_ASSIGNEE = '담당자는 이 할 일을 볼 수 있는 구성원이어야 하고, 선택한 구성원에는 나를 포함해야 합니다.';

/** Creates a top-level todo seen by whoever the chosen [choice] says, and remembers the choice for the next one. */
export async function createTopLevelTodo(fields: TodoFields, choice: AccessChoice): Promise<void> {
  const access = accessOf(choice);
  await createTodo(fields, { access });
  rememberAccess(access);
}
