<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { keepPreviousData, useQuery } from '@tanstack/vue-query';
import { IonAccordionGroup, IonLabel, IonSegment, IonSegmentButton, IonSkeletonText } from '@ionic/vue';
import LoadFailure from '../../layout/LoadFailure.vue';
import PageLayout from '../../layout/PageLayout.vue';
import MoneyGroup from './MoneyGroup.vue';
import SpendingSkeleton from './SpendingSkeleton.vue';
import TransactionRow from './TransactionRow.vue';
import { failureMessage, money } from '../../format';
import { isOutsideHousehold } from '../../api/household';
import { SPENDING_KEY } from '../../queries';
import { useViewActive } from '../../viewActive';
import {
  findMonthlyRoutingFlow, findMonthlySpending, type MemberRoutingFlow, type RoutingFlowGroup, type SpendingGroup,
  type SpendingScope, type SpendingTransaction,
} from '../../api/finance';

type View = 'category' | 'paymentMethod' | 'routingFlow';

const router = useRouter();
const scope = ref<SpendingScope>('household');
const view = ref<View>('category');

/**
 * This month's spending of the chosen scope, grouped as the view asks, and the routing flow when that view is chosen;
 * the spending stays on top in every view. What is shown stays, dimmed, until the figures of a new choice arrive or fail
 * to load, and carries the choice it answers, so the page never shows one choice's figures as another's.
 */
const { data: shown, error, isPlaceholderData: outdated, refetch } = useQuery({
  queryKey: [...SPENDING_KEY, scope, view],
  queryFn: ({ signal }) => loadMonth(scope.value, view.value, signal),
  placeholderData: keepPreviousData,
  enabled: useViewActive(),
});

async function loadMonth(ofScope: SpendingScope, ofView: View, signal: AbortSignal) {
  const month = currentMonth();
  const [spending, routingFlow] = await Promise.all([
    findMonthlySpending(month, ofView === 'routingFlow' ? 'category' : ofView, ofScope, signal),
    ofView === 'routingFlow' ? findMonthlyRoutingFlow(month, ofScope, signal) : null,
  ]);
  return { scope: ofScope, view: ofView, spending, routingFlow };
}

// A caller in no household is sent to join one.
watch(error, (failure) => {
  if (isOutsideHousehold(failure)) router.replace('/family');
});

/** 아직 보여 줄 지출이 하나도 없이 처음 불러오는 중인지. */
const loading = computed(() => !shown.value && !error.value);

const spending = computed(() => shown.value?.spending ?? null);
const routingFlow = computed(() => shown.value?.routingFlow ?? null);

const heading = computed(() => {
  if (!spending.value) return '';
  const [year, month] = spending.value.month.split('-');
  return `${year}년 ${Number(month)}월 ${spending.value.members.length > 1 ? '가족 ' : ''}지출`;
});

const wonGroups = computed(() => spending.value?.groups.filter((group) => group.currency === 'KRW') ?? []);

const total = computed(() => spending.value ? money(wonGroups.value.reduce((sum, group) => sum + group.total, 0), 'KRW') : '');

const summary = computed(() => {
  if (!spending.value) return '';
  const count = spending.value.groups.reduce((sum, group) => sum + group.count, 0);
  const members = spending.value.members.length > 1 ? ` · ${spending.value.members.join(', ')}` : '';
  const otherCurrencies = wonGroups.value.length < spending.value.groups.length ? ' · 다른 통화는 아래에 따로 표시' : '';
  return `${count}건${members}${otherCurrencies}`;
});

/** The open group; the first one when the figures of another choice appear. */
const openGroup = ref<string>();
watch([() => shown.value?.scope, () => shown.value?.view], () => {
  const first = spending.value?.groups[0];
  openGroup.value = first && groupKey(first.name, first.currency);
}, { immediate: true });

const hasNoSpending = computed(() => !routingFlow.value && spending.value?.groups.length === 0);

/** Tells a group apart from one of the same name in another currency. */
function groupKey(name: string, currency: string): string {
  return name + currency;
}

/** The share of the largest KRW spending, which is the most negative total; other currencies show no bar. */
function shareOfLargest(group: SpendingGroup): number {
  const largest = Math.min(0, ...wonGroups.value.map((won) => won.total));
  return group.currency === 'KRW' && largest < 0 ? group.total / largest : 0;
}

function spendingMeta(group: SpendingGroup): string {
  return `${group.count}건${group.currency === 'KRW' ? '' : ` · ${group.currency}`}`;
}

function spendingDetail(transaction: SpendingTransaction): string {
  const where = shown.value?.view === 'paymentMethod'
    ? [`${transaction.majorCategory} > ${transaction.minorCategory}`]
    : [transaction.minorCategory, transaction.paymentMethod].filter(Boolean);
  return [transaction.owner, shortTime(transaction.occurredAt), ...where, transaction.memo && `메모: ${transaction.memo}`]
    .filter(Boolean).join(' · ');
}

function routingDetail(transaction: { occurredAt: string; minorCategory: string; memo: string | null }): string {
  return [shortTime(transaction.occurredAt), transaction.minorCategory, transaction.memo && `메모: ${transaction.memo}`]
    .filter(Boolean).join(' · ');
}

function totalsByCurrency(groups: RoutingFlowGroup[]): Record<string, number> {
  return groups.reduce<Record<string, number>>((totals, group) => {
    totals[group.currency] = (totals[group.currency] ?? 0) + group.total;
    return totals;
  }, {});
}

/** The sum of each currency, signed: + for money in, − for money out. */
function signedTotals(groups: RoutingFlowGroup[]): string {
  const totals = Object.entries(totalsByCurrency(groups));
  if (totals.length === 0) return money(0, 'KRW');
  return totals.map(([currency, amount]) => (amount > 0 ? '+' : '') + money(amount, currency).replace('-', '−')).join(' · ');
}

function outgoingShare(flow: MemberRoutingFlow, group: RoutingFlowGroup): number {
  return group.total / totalsByCurrency(flow.outgoing)[group.currency];
}

function remaining(flow: MemberRoutingFlow): string {
  return flow.remaining.map((left) => money(left.amount, left.currency)).join(' · ') || money(0, 'KRW');
}

function incomingDetail(flow: MemberRoutingFlow): string {
  return flow.incoming.map((group) => `${group.majorCategory} ${money(group.total, group.currency)}`).join(' · ') || '없음';
}

/** MM.dd HH:mm of an ISO date-time. */
function shortTime(occurredAt: string): string {
  return `${occurredAt.slice(5, 10).replace('-', '.')} ${occurredAt.slice(11, 16)}`;
}

function currentMonth(): string {
  const today = new Date();
  return `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}`;
}
</script>

<template>
  <page-layout title="지출">
    <div class="summary">
      <div class="month" :class="{ outdated }"><ion-skeleton-text v-if="loading" class="skeleton-line" animated style="width: 35%" /><template v-else>{{ heading }}</template></div>
      <div class="total" :class="{ outdated }"><ion-skeleton-text v-if="loading" class="skeleton-line" animated style="width: 55%" /><template v-else>{{ total }}</template></div>
      <div class="count" :class="{ outdated }"><ion-skeleton-text v-if="loading" class="skeleton-line" animated style="width: 25%" /><template v-else>{{ summary }}</template></div>
      <ion-segment v-model="scope" aria-label="누구의 지출">
        <ion-segment-button value="household"><ion-label>가족 전체</ion-label></ion-segment-button>
        <ion-segment-button value="mine"><ion-label>나</ion-label></ion-segment-button>
      </ion-segment>
      <ion-segment v-model="view" aria-label="묶는 기준">
        <ion-segment-button value="category"><ion-label>카테고리별</ion-label></ion-segment-button>
        <ion-segment-button value="paymentMethod"><ion-label>카드별</ion-label></ion-segment-button>
        <ion-segment-button value="routingFlow"><ion-label>자금 흐름</ion-label></ion-segment-button>
      </ion-segment>
    </div>
    <load-failure v-if="error && !isOutsideHousehold(error)" :message="failureMessage(error)" @retry="refetch" />
    <spending-skeleton v-if="loading" />

    <transition name="swap" mode="out-in">
      <p v-if="shown && hasNoSpending" :key="`${shown.scope}-${shown.view}-empty`" class="notice" :class="{ outdated }">이번 달 지출이 없습니다.</p>

      <ion-accordion-group
        v-else-if="shown && !routingFlow"
        :key="`${shown.scope}-${shown.view}`"
        class="figures"
        :class="{ outdated }"
        v-model="openGroup"
        expand="inset"
      >
        <money-group
          v-for="group in shown.spending.groups"
          :key="groupKey(group.name, group.currency)"
          :value="groupKey(group.name, group.currency)"
          :name="group.name"
          :total="money(group.total, group.currency)"
          :meta="spendingMeta(group)"
          :share="shareOfLargest(group)"
        >
          <transaction-row
            v-for="(transaction, index) in group.transactions"
            :key="index"
            :description="transaction.description"
            :amount="transaction.amount"
            :currency="transaction.currency"
            :detail="spendingDetail(transaction)"
          />
        </money-group>
      </ion-accordion-group>

      <div v-else-if="shown && routingFlow" :key="`${shown.scope}-${shown.view}`" class="figures" :class="{ outdated }">
        <p class="flow-intro">routing 계좌에 들어온 돈과 나간 돈</p>
        <section v-for="flow in routingFlow.flows" :key="flow.owner ?? ''" class="flow">
          <div class="flow-owner">{{ flow.owner || '나' }}</div>
          <div class="flow-account">routing 계좌 · {{ flow.routingAccount || '미지정' }}</div>
          <p v-if="!flow.routingAccount" class="flow-detail">
            routing 계좌를 정하세요. <router-link to="/family">가족 페이지에서 정하기</router-link>
          </p>
          <template v-else>
            <div class="flow-line">
              <span class="flow-label">들어온 돈</span>
              <span class="flow-amount incoming">{{ signedTotals(flow.incoming) }}</span>
              <span class="flow-detail">{{ incomingDetail(flow) }}</span>
            </div>
            <div class="flow-line">
              <span class="flow-label">나간 돈</span>
              <span class="flow-amount">{{ signedTotals(flow.outgoing) }}</span>
            </div>
            <ion-accordion-group>
              <money-group
                v-for="group in flow.outgoing"
                :key="groupKey(group.majorCategory, group.currency)"
                :value="groupKey(group.majorCategory, group.currency)"
                :name="group.majorCategory"
                :total="money(group.total, group.currency)"
                :meta="`${group.count}건 · ${Math.round(outgoingShare(flow, group) * 100)}%`"
                :share="outgoingShare(flow, group)"
              >
                <transaction-row
                  v-for="(transaction, index) in group.transactions"
                  :key="index"
                  :description="transaction.description"
                  :amount="transaction.amount"
                  :currency="transaction.currency"
                  :detail="routingDetail(transaction)"
                />
              </money-group>
            </ion-accordion-group>
            <div class="flow-line flow-remaining">
              <span class="flow-label">이번 달 남은 돈</span>
              <span class="flow-amount">{{ remaining(flow) }}</span>
            </div>
          </template>
        </section>
      </div>
    </transition>
  </page-layout>
</template>

<style scoped>
.summary {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 0 20px 12px;
}
.month, .total, .count { min-height: 1lh; }
.month { color: var(--ion-color-medium); font-size: 13px; font-weight: 600; }
.total { font-size: 32px; font-weight: 800; letter-spacing: -0.02em; font-variant-numeric: tabular-nums; }
.count { margin-bottom: 4px; color: var(--ion-color-medium); font-size: 12px; }
.month, .total, .count, .notice, .figures { transition: opacity .18s ease; }
.outdated { opacity: .5; }
.flow-intro { margin: 4px 20px 8px; color: var(--ion-color-medium); font-size: 13px; }
.swap-enter-active, .swap-leave-active { transition: opacity .18s ease, transform .18s ease; }
.swap-enter-from { opacity: 0; transform: translateY(6px); }
.swap-leave-to { opacity: 0; }
.flow {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin: 0 16px 16px;
  padding: 16px;
  border-radius: 10px;
  background: var(--ion-item-background);
}
.flow-owner { font-weight: 700; }
.flow-account { margin-top: -10px; color: var(--ion-color-medium); font-size: 12px; overflow-wrap: anywhere; }
.flow-line { display: grid; grid-template-columns: 1fr auto; gap: 2px 12px; align-items: baseline; }
.flow-label { color: var(--ion-color-medium); font-size: 13px; font-weight: 600; }
.flow-amount { font-weight: 700; font-variant-numeric: tabular-nums; text-align: right; }
.flow-amount.incoming { color: var(--ion-color-success); }
.flow-detail { grid-column: 1 / -1; margin: 0; color: var(--ion-color-medium); font-size: 12px; }
.flow-remaining { padding-top: 12px; border-top: .5px solid var(--ion-border-color, #c6c6c8); }
</style>
