import { jsonRequest, request } from './http';

/** Longer than the 10 minutes the server waits by default (agentTimeoutSeconds in application.yaml), so its own answer comes first. */
const CHAT_TIMEOUT_MILLIS = 11 * 60_000;

/** A question of the user and the answer it got. */
export interface Exchange {
  question: string;
  answer: string;
}

/**
 * Readies the user's conversation before the first question, so that question does not wait for it to start, and returns
 * what was said in it so far, oldest first.
 */
export async function prepareConversation(): Promise<Exchange[]> {
  return (await request<{ exchanges: Exchange[] }>('/api/episode/conversation/session', { method: 'POST' })).exchanges;
}

/** Asks the household memory a question and returns the answer; the conversation context lasts 10 minutes after the last turn. */
export async function ask(question: string): Promise<string> {
  return (await request<{ answer: string }>('/api/episode/conversation', {
    ...jsonRequest('POST', { question }),
    timeoutMillis: CHAT_TIMEOUT_MILLIS,
  })).answer;
}
