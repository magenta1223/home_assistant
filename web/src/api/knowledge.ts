import { jsonRequest, request } from './http';

/** Enough for the largest file, 32MB as sent, at 0.3Mbps. */
const UPLOAD_TIMEOUT_MILLIS = 15 * 60_000;

/** A file kept as evidence: its original bytes, for PDFs and images the server interprets. */
export interface ReferenceFile {
  fileName: string;
  mediaType: string;
  contentBase64: string;
}

export interface KnowledgeImport {
  sourceType: 'KAKAO' | 'TEXT';
  sourceName: string;
  householdVisible: boolean;
  allowedUserIds: string[];
  text: string;
  reference: ReferenceFile | null;
}

export interface AcceptedImport {
  jobId: number;
  importedRecordCount: number;
  alreadyStoredRecordCount: number;
}

export type ImportJob =
  | { status: 'PENDING' | 'PROCESSING' }
  | { status: 'COMPLETED'; recordCount: number }
  | { status: 'FAILED'; lastError: string };

/** Stores the records of an import and queues their analysis; the analysis runs later on the server. */
export function submitImport(knowledgeImport: KnowledgeImport): Promise<AcceptedImport> {
  return request('/api/knowledge/import/analyze', {
    ...jsonRequest('POST', knowledgeImport),
    timeoutMillis: UPLOAD_TIMEOUT_MILLIS,
  });
}

/** Where the analysis of a submitted import stands. */
export function findImportJob(jobId: number, signal?: AbortSignal): Promise<ImportJob> {
  return request(`/api/knowledge/import/jobs/${jobId}`, { signal });
}
