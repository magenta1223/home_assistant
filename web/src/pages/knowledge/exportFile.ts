/** The largest KakaoTalk export the app saves. */
const MAX_FILE_BYTES = 20 * 1024 * 1024;

/** The text of the KakaoTalk export [file]; throws with a message to show when it cannot be one or cannot be read. */
export async function readKakaoExport(file: File): Promise<string> {
  if (file.size > MAX_FILE_BYTES) throw new Error('파일은 20MB 이하여야 합니다.');
  if (!isTextFile(file)) throw new Error('카카오톡 내보내기는 .txt 파일만 사용할 수 있습니다.');
  try {
    return decode(new Uint8Array(await file.arrayBuffer()));
  } catch {
    throw new Error('파일을 읽지 못했습니다. 다시 가져오세요.');
  }
}

function isTextFile(file: File): boolean {
  return file.type.startsWith('text/plain') || file.name.toLowerCase().endsWith('.txt');
}

// The text of [bytes] in UTF-16 with a byte order mark, UTF-8, or, failing that, EUC-KR, which older Korean exports use.
function decode(bytes: Uint8Array): string {
  if (bytes[0] === 0xff && bytes[1] === 0xfe) return new TextDecoder('utf-16le').decode(bytes.slice(2));
  if (bytes[0] === 0xfe && bytes[1] === 0xff) return new TextDecoder('utf-16be').decode(bytes.slice(2));
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(bytes);
  } catch {
    return new TextDecoder('euc-kr').decode(bytes);
  }
}
