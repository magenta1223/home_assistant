import type { TodoFields, TodoPriority, TodoStatus } from '../../api/todos';
import type { AccessChoice } from './todoAccess';
import { isValidRecurrence, NOT_REPEATING, recurrenceOf, type RepeatChoice } from './todoRepeat';

/** What the form of a todo holds: '' for no assignee or no due date. */
export interface TodoForm extends AccessChoice {
  title: string;
  description: string;
  status: TodoStatus;
  priority: TodoPriority;
  assigneeId: string;
  due: string;
  repeat: RepeatChoice;
}

/** The form before anything is filled in. */
export function emptyForm(): TodoForm {
  return {
    title: '',
    description: '',
    status: 'TODO',
    priority: 'NONE',
    assigneeId: '',
    due: '',
    repeat: NOT_REPEATING,
    visibility: '',
    allowedUserIds: [],
  };
}

/** What a new todo starts with as [form] has it, without who may see it. */
export function fieldsOf(form: TodoForm): TodoFields {
  return {
    title: form.title,
    description: form.description,
    priority: form.priority,
    assigneeId: form.assigneeId || null,
    due: form.due || null,
    recurrence: recurrenceOf(form.repeat, form.due),
  };
}

/** Whether [form] has a title and says completely how the todo repeats, when it does. */
export function hasValidFields({ title, repeat, due }: TodoForm): boolean {
  const recurrence = recurrenceOf(repeat, due);
  return title.trim() !== '' && (!recurrence || isValidRecurrence(recurrence));
}
