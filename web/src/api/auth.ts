import { HttpError, jsonRequest } from './http';

/** Whether this device holds a valid login session. */
export async function hasSession(): Promise<boolean> {
  return (await fetch('/api/auth/session')).ok;
}

/** Logs in on this device; throws with a message to show when the name or password is wrong. */
export async function login(name: string, password: string): Promise<void> {
  const response = await fetch('/api/auth/login', jsonRequest('POST', { name, password }));
  if (!response.ok) throw new HttpError(response.status, '이름 또는 비밀번호가 올바르지 않습니다.');
}

/** Creates an account and logs in with it; throws with the server's reason when the account cannot be created. */
export async function signUp(name: string, password: string): Promise<void> {
  const response = await fetch('/api/auth/signup', jsonRequest('POST', { name, password }));
  if (!response.ok) {
    const body = await response.json().catch(() => ({}));
    throw new HttpError(response.status, body.error || '요청을 처리하지 못했습니다.');
  }
  await login(name, password);
}

/** Ends this device's login session. */
export async function logout(): Promise<void> {
  await fetch('/api/auth/logout', { method: 'POST' });
}
