/** An API answer outside 2xx, with its status and the error message the server sent, if any. */
export class HttpError extends Error {
  readonly status: number;

  constructor(status: number, serverMessage: string) {
    super(serverMessage);
    this.status = status;
  }
}

/** How long an answer may take, unless a call says otherwise. */
const ANSWER_TIMEOUT_MILLIS = 30_000;

let unauthorizedHandler: () => void = () => {};

/** Sets what happens when the server answers 401, which means the login session has ended. */
export function onUnauthorized(handler: () => void): void {
  unauthorizedHandler = handler;
}

/** What an API call sends and how long it waits for the answer. */
export interface RequestOptions extends RequestInit {
  timeoutMillis?: number;
}

/** Sends a request and returns whatever the server answers; fails when no answer comes in time or [signal] aborts it. */
export function send(url: string, { signal, timeoutMillis = ANSWER_TIMEOUT_MILLIS, ...init }: RequestOptions = {}): Promise<Response> {
  const timeout = AbortSignal.timeout(timeoutMillis);
  return fetch(url, { ...init, signal: signal ? AbortSignal.any([signal, timeout]) : timeout });
}

/**
 * Calls an API route and returns its JSON body, or undefined for an answer with no body, such as 204 No Content or a bare
 * 201 Created; throws {@link HttpError} for any non-2xx answer, and the browser's own error when none comes.
 */
export async function request<T>(url: string, options?: RequestOptions): Promise<T> {
  const response = await send(url, options);
  if (response.status === 401) unauthorizedHandler();
  if (!response.ok) throw await httpErrorOf(response);
  const body = await response.text();
  return (body ? JSON.parse(body) : undefined) as T;
}

/** A request that sends [body] as JSON with [method]. */
export function jsonRequest(method: string, body: unknown): RequestInit {
  return { method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) };
}

/** The error a non-2xx [response] stands for, with the message its JSON body carries, if any. */
export async function httpErrorOf(response: Response): Promise<HttpError> {
  const body = await response.json().catch(() => ({}));
  return new HttpError(response.status, typeof body.error === 'string' ? body.error : '');
}
