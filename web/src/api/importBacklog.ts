import { request } from './http';

export interface ImportFailure {
  sourceName: string;
  failedAt: string;
  attempts: number;
  lastError: string | null;
}

export interface ImportBacklog {
  pending: number;
  processing: number;
  failed: number;
  recentFailures: ImportFailure[];
}

/** The household's import analysis queue: received records are analyzed later, so failures and a growing queue show here. */
export function findImportBacklog(signal?: AbortSignal): Promise<ImportBacklog> {
  return request('/api/admin/import-jobs', { signal });
}
