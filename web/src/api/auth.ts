import { HttpError, jsonRequest, request, send } from './http';

/** The login session of this device and what its user may do in their household. */
export interface Session {
  canManageMembers: boolean;
}

/** This device's login session, or null when it is not logged in. */
export async function findSession(signal?: AbortSignal): Promise<Session | null> {
  const response = await send('/api/auth/session', { signal });
  if (response.status === 401) return null;
  if (!response.ok) throw new HttpError(response.status);
  return response.json();
}

/** Logs in on this device; answers 401 when the name or password is wrong. */
export async function login(name: string, password: string): Promise<void> {
  await submitCredentials('/api/auth/login', name, password);
}

/** Creates an account and logs in with it; answers 400 for a name or password it cannot take and 409 for a taken name. */
export async function signUp(name: string, password: string): Promise<void> {
  await submitCredentials('/api/auth/signup', name, password);
  await login(name, password);
}

/** Ends this device's login session. */
export async function logout(): Promise<void> {
  await request('/api/auth/logout', { method: 'POST' });
}

// A 401 here refuses the credentials; it does not end a session as it does for request().
async function submitCredentials(url: string, name: string, password: string): Promise<void> {
  const response = await send(url, jsonRequest('POST', { name, password }));
  if (!response.ok) throw new HttpError(response.status);
}
