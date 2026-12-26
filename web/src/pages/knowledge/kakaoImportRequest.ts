import type { Audience } from './audience';

// Kept on this device, so the request made before the exporter app opens is still here when its export is shared back.
const LAST_REQUEST = 'kakao-import-last-request';
const AWAITED_REQUEST = 'kakao-import-awaited-request';
const AWAIT_MILLIS = 10 * 60 * 1000;

/** What a KakaoTalk import through the phone's exporter app asks for: the room to export and who may see the record. */
export interface KakaoImportRequest {
  roomName: string;
  audience: Audience;
  /** The ticked members, kept also when the whole household was chosen, so they can be offered again. */
  allowedUserIds: string[];
}

/** The last request made on this device, or null before the first. */
export function lastKakaoImportRequest(): KakaoImportRequest | null {
  return read<KakaoImportRequest>(LAST_REQUEST);
}

/** Remembers [request] as the last one and as awaiting its shared export for the next 10 minutes. */
export function awaitKakaoImport(request: KakaoImportRequest): void {
  localStorage.setItem(LAST_REQUEST, JSON.stringify(request));
  localStorage.setItem(AWAITED_REQUEST, JSON.stringify({ request, expiresAt: Date.now() + AWAIT_MILLIS }));
}

/** Takes the request awaiting a shared export, or null when none awaits or it expired; each request is taken once. */
export function takeAwaitedKakaoImport(): KakaoImportRequest | null {
  const awaited = read<{ request: KakaoImportRequest; expiresAt: number }>(AWAITED_REQUEST);
  localStorage.removeItem(AWAITED_REQUEST);
  return awaited && awaited.expiresAt > Date.now() ? awaited.request : null;
}

function read<T>(key: string): T | null {
  const stored = localStorage.getItem(key);
  return stored === null ? null : JSON.parse(stored) as T;
}
