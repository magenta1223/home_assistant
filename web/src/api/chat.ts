import { jsonRequest, request } from './http';

/** Asks the household memory a question and returns the answer; the conversation context lasts 10 minutes after the last turn. */
export async function ask(question: string): Promise<string> {
  return (await request<{ answer: string }>('/api/episode/conversation', jsonRequest('POST', { question }))).answer;
}
