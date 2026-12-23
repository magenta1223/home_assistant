import { jsonRequest, request } from './http';

/** Longer than the 10 minutes the server waits by default (agentTimeoutSeconds in application.yaml), so its own answer comes first. */
const CHAT_TIMEOUT_MILLIS = 11 * 60_000;

/** Readies the user's conversation before the first question, so that question does not wait for it to start. */
export function prepareConversation(): Promise<void> {
  return request('/api/episode/conversation/session', { method: 'POST' });
}

/** Asks the household memory a question and returns the answer; the conversation context lasts 10 minutes after the last turn. */
export async function ask(question: string): Promise<string> {
  return (await request<{ answer: string }>('/api/episode/conversation', {
    ...jsonRequest('POST', { question }),
    timeoutMillis: CHAT_TIMEOUT_MILLIS,
  })).answer;
}
