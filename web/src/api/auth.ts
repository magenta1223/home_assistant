/** Whether this device holds a valid login session. */
export async function hasSession(): Promise<boolean> {
  return (await fetch('/api/auth/session')).ok;
}

/** Ends this device's login session. */
export async function logout(): Promise<void> {
  await fetch('/api/auth/logout', { method: 'POST' });
}
