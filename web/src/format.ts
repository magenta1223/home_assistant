import { HttpError } from './api/http';

/** A date and time the way Korean readers write it. */
export function dateTime(iso: string): string {
  return new Date(iso).toLocaleString('ko-KR');
}

/** An amount with its currency: 원 for KRW, the currency code otherwise. */
export function money(amount: number, currency: string): string {
  return amount.toLocaleString('ko-KR') + (currency === 'KRW' ? '원' : ' ' + currency);
}

/** The message for a failed request: the one [byStatus] gives for its status, or a general one. */
export function failureMessage(error: unknown, byStatus: Record<number, string> = {}): string {
  return (error instanceof HttpError && byStatus[error.status]) || '요청을 처리하지 못했습니다. 잠시 후 다시 시도하세요.';
}
