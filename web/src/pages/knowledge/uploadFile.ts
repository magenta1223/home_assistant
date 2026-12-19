import type { ReferenceFile } from '../../api/knowledge';

/** The largest file the server accepts. */
export const MAX_FILE_BYTES = 20 * 1024 * 1024;

/** A chosen file: a text file's decoded text, or a PDF or image kept as an evidence reference. */
export type Upload =
  | { file: File; text: string; reference: null }
  | { file: File; text: ''; reference: ReferenceFile };

/** Reads [file] as text when it is a text file, or as a reference file otherwise. */
export async function readUpload(file: File): Promise<Upload> {
  const bytes = new Uint8Array(await file.arrayBuffer());
  if (isTextFile(file)) return { file, text: decodeText(bytes), reference: null };
  return { file, text: '', reference: { fileName: file.name, mediaType: file.type, contentBase64: encodeBase64(bytes) } };
}

export function isTextFile(file: File): boolean {
  return file.type === 'text/plain' || file.name.toLowerCase().endsWith('.txt');
}

/** A file size in KB below 1MB and in MB from there. */
export function fileSize(bytes: number): string {
  if (bytes < 1024 * 1024) return `${Math.max(1, Math.round(bytes / 1024))}KB`;
  return `${(bytes / 1024 / 1024).toFixed(1)}MB`;
}

function encodeBase64(bytes: Uint8Array): string {
  let binary = '';
  const chunkSize = 0x8000;
  for (let offset = 0; offset < bytes.length; offset += chunkSize) {
    binary += String.fromCharCode(...bytes.subarray(offset, offset + chunkSize));
  }
  return btoa(binary);
}

/** Text in UTF-16 with a byte order mark, UTF-8, or, failing that, EUC-KR, which older Korean exports use. */
function decodeText(bytes: Uint8Array): string {
  if (bytes[0] === 0xff && bytes[1] === 0xfe) return new TextDecoder('utf-16le').decode(bytes.slice(2));
  if (bytes[0] === 0xfe && bytes[1] === 0xff) return new TextDecoder('utf-16be').decode(bytes.slice(2));
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(bytes);
  } catch {
    return new TextDecoder('euc-kr').decode(bytes);
  }
}
