// Where /sw.js keeps a KakaoTalk export shared from the phone's share sheet; the names are repeated there.
const SHARED_FILES = 'shared-files';
const SHARED_KAKAO_EXPORT = '/shared/kakao-export';

/** Takes the KakaoTalk export shared to the app, or null when none is waiting; each shared export is taken once. */
export async function takeSharedKakaoExport(): Promise<File | null> {
  const cache = await caches.open(SHARED_FILES);
  const shared = await cache.match(SHARED_KAKAO_EXPORT);
  if (!shared) return null;
  const content = await shared.blob();
  const file = new File([content], decodeURIComponent(shared.headers.get('X-File-Name') ?? ''), { type: content.type });
  await cache.delete(SHARED_KAKAO_EXPORT);
  return file;
}
