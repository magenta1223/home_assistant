import { jsonRequest, request } from './http';

export type SpendingScope = 'household' | 'mine';
export type SpendingGrouping = 'category' | 'paymentMethod';

export interface SpendingTransaction {
  owner: string | null;
  occurredAt: string;
  majorCategory: string;
  minorCategory: string;
  description: string;
  amount: number;
  currency: string;
  paymentMethod: string;
  memo: string | null;
}

export interface SpendingGroup {
  name: string;
  currency: string;
  total: number;
  count: number;
  transactions: SpendingTransaction[];
}

export interface MonthlySpending {
  month: string;
  members: string[];
  groups: SpendingGroup[];
}

export interface RoutingFlowTransaction {
  occurredAt: string;
  minorCategory: string;
  description: string;
  amount: number;
  currency: string;
  memo: string | null;
}

export interface RoutingFlowGroup {
  majorCategory: string;
  currency: string;
  total: number;
  count: number;
  transactions: RoutingFlowTransaction[];
}

/** A member's routing account flow; routingAccount is absent when the member has designated none. */
export interface MemberRoutingFlow {
  owner: string | null;
  routingAccount?: string;
  incoming: RoutingFlowGroup[];
  outgoing: RoutingFlowGroup[];
  remaining: { currency: string; amount: number }[];
}

export interface MonthlyRoutingFlow {
  month: string;
  members: string[];
  flows: MemberRoutingFlow[];
}

export interface PaymentMethodSetting {
  paymentMethod: string;
  shared: boolean;
  alias: string | null;
}

/** The month's spending of [scope], grouped by category or payment method; month is yyyy-MM. */
export function findMonthlySpending(month: string, grouping: SpendingGrouping, scope: SpendingScope, signal?: AbortSignal): Promise<MonthlySpending> {
  return request(`/api/finance/spending?month=${month}&by=${grouping}&scope=${scope}`, { signal });
}

/** What came into and went out of each member's routing account in the month; month is yyyy-MM. */
export function findMonthlyRoutingFlow(month: string, scope: SpendingScope, signal?: AbortSignal): Promise<MonthlyRoutingFlow> {
  return request(`/api/finance/routing-flow?month=${month}&scope=${scope}`, { signal });
}

/** The caller's payment methods with whether each is shown to the household and its alias. */
export async function listPaymentMethodSettings(): Promise<PaymentMethodSetting[]> {
  return (await request<{ paymentMethods: PaymentMethodSetting[] }>('/api/finance/payment-methods')).paymentMethods;
}

/** Stores the payment method settings and returns them as saved; answers 400 for an alias over 30 characters. */
export async function savePaymentMethodSettings(settings: PaymentMethodSetting[]): Promise<PaymentMethodSetting[]> {
  return (await request<{ paymentMethods: PaymentMethodSetting[] }>('/api/finance/payment-methods',
    jsonRequest('PUT', { paymentMethods: settings }))).paymentMethods;
}

/** The payment method the caller designated as their routing account, or null. */
export async function findRoutingAccount(): Promise<string | null> {
  return (await request<{ routingAccount: { paymentMethod: string } | null }>('/api/finance/routing-account')).routingAccount?.paymentMethod ?? null;
}

/** Designates the caller's routing account. */
export async function designateRoutingAccount(paymentMethod: string): Promise<void> {
  await request('/api/finance/routing-account', jsonRequest('PUT', { paymentMethod }));
}
