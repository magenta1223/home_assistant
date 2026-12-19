/** An API answer outside 2xx, keeping its status so a page can pick the message to show. */
export class HttpError extends Error {
  readonly status: number;

  constructor(status: number) {
    super(`HTTP ${status}`);
    this.status = status;
  }
}

/** Calls an API route and returns its JSON body, or undefined for 204 No Content; throws {@link HttpError} for any other non-2xx answer. */
export async function request<T>(url: string, init?: RequestInit): Promise<T> {
  const response = await fetch(url, init);
  if (!response.ok) throw new HttpError(response.status);
  return (response.status === 204 ? undefined : await response.json()) as T;
}
