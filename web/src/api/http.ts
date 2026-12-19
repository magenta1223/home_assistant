/** An API answer outside 2xx, with its status and the error message the server sent, if any. */
export class HttpError extends Error {
  readonly status: number;

  constructor(status: number, serverMessage: string) {
    super(serverMessage);
    this.status = status;
  }
}

let unauthorizedHandler: () => void = () => {};

/** Sets what happens when the server answers 401, which means the login session has ended. */
export function onUnauthorized(handler: () => void): void {
  unauthorizedHandler = handler;
}

/**
 * Calls an API route and returns its JSON body, or undefined for an answer with no body, such as 204 No Content or a bare
 * 201 Created; throws {@link HttpError} for any non-2xx answer.
 */
export async function request<T>(url: string, init?: RequestInit): Promise<T> {
  const response = await fetch(url, init);
  if (response.status === 401) unauthorizedHandler();
  if (!response.ok) throw new HttpError(response.status, await serverMessageOf(response));
  const body = await response.text();
  return (body ? JSON.parse(body) : undefined) as T;
}

/** A request that sends [body] as JSON with [method]. */
export function jsonRequest(method: string, body: unknown): RequestInit {
  return { method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) };
}

async function serverMessageOf(response: Response): Promise<string> {
  const body = await response.json().catch(() => ({}));
  return typeof body.error === 'string' ? body.error : '';
}
