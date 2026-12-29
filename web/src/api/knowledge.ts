import { jsonRequest, request } from './http';

/** Enough for the largest file, 30MB as sent, at 0.3Mbps. */
const UPLOAD_TIMEOUT_MILLIS = 15 * 60_000;

/** The exported text of the KakaoTalk room [sourceName] and who may see its records. */
export interface KakaoImport {
  sourceName: string;
  householdVisible: boolean;
  allowedUserIds: string[];
  text: string;
}

/** An import the user submitted and where its analysis stood at [updatedAt]. */
export type ImportJob = { jobId: number; sourceName: string; updatedAt: string } & (
  | { status: 'PENDING' | 'PROCESSING' }
  | { status: 'COMPLETED'; recordCount: number }
  | { status: 'FAILED'; lastError: string }
);

/** Stores the new records of a KakaoTalk export and queues their analysis; the analysis runs later on the server. */
export function submitKakaoImport(kakaoImport: KakaoImport): Promise<void> {
  return request('/api/knowledge/import/analyze', {
    ...jsonRequest('POST', { sourceType: 'KAKAO', ...kakaoImport }),
    timeoutMillis: UPLOAD_TIMEOUT_MILLIS,
  });
}

/** What the chat proposes to remember for the user: the words that are saved when they accept it. */
export interface KnowledgeProposal {
  id: string;
  content: string;
}

/** The proposals waiting for the user to save or dismiss them, oldest first. */
export function findKnowledgeProposals(signal?: AbortSignal): Promise<KnowledgeProposal[]> {
  return request('/api/knowledge/proposals', { signal });
}

/** Saves the proposal [id] for the whole household, or for the members [allowedUserIds] when not [householdVisible]. */
export function acceptKnowledgeProposal(id: string, viewers: { householdVisible: boolean; allowedUserIds: string[] }): Promise<void> {
  return request(`/api/knowledge/proposals/${id}/accept`, jsonRequest('POST', viewers));
}

/** Drops the proposal [id] without saving it. */
export function dismissKnowledgeProposal(id: string): Promise<void> {
  return request(`/api/knowledge/proposals/${id}`, { method: 'DELETE' });
}

/** The latest imports the user submitted, newest first. */
export function findRecentImportJobs(signal?: AbortSignal): Promise<ImportJob[]> {
  return request('/api/knowledge/import/jobs', { signal });
}
