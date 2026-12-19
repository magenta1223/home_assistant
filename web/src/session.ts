import { hasSession } from './api/auth';

let signedIn: boolean | undefined;

/** Whether this device is logged in, asking the server only the first time. */
export async function isSignedIn(): Promise<boolean> {
  signedIn ??= await hasSession();
  return signedIn;
}

/** Records a login or a session the server ended, so the next navigation knows without asking. */
export function rememberSignedIn(value: boolean): void {
  signedIn = value;
}
