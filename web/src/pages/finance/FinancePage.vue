<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { IonAccordionGroup, IonLabel, IonSegment, IonSegmentButton, onIonViewWillEnter } from '@ionic/vue';
import PageLayout from '../../layout/PageLayout.vue';
import PageStatus from '../../layout/PageStatus.vue';
import MoneyGroup from './MoneyGroup.vue';
import TransactionRow from './TransactionRow.vue';
import { money } from '../../format';
import { isOutsideHousehold } from '../../api/household';
import {
  findMonthlyRoutingFlow, findMonthlySpending, type MemberRoutingFlow, type MonthlyRoutingFlow, type MonthlySpending,
  type RoutingFlowGroup, type SpendingGroup, type SpendingScope, type SpendingTransaction,
} from '../../api/finance';

type View = 'category' | 'paymentMethod' | 'routingFlow';

const router = useRouter();
const thisMonth = currentMonth();
const scope = ref<SpendingScope>('household');
const view = ref<View>('category');
const spending = ref<MonthlySpending | null>(null);
const routingFlow = ref<MonthlyRoutingFlow | null>(null);
const status = ref<{ message: string; tone?: 'error' }>({ message: '' });

onIonViewWillEnter(load);
watch([scope, view], load);

/**
 * Loads this month's spending for the chosen scope, grouped as the view asks, and the routing flow when that view is
 * chosen; the spending stays on top in every view. What is shown stays until the new figures arrive. A caller in no
 * household is sent to join one.
 */
async function load() {
  if (!spending.value) status.value = { message: '불러오는 중…' };
  try {
    const showsFlow = view.value === 'routingFlow';
    const [loadedSpending, loadedFlow] = await Promise.all([
      findMonthlySpending(thisMonth, view.value === 'routingFlow' ? 'category' : view.value, scope.value),
      showsFlow ? findMonthlyRoutingFlow(thisMonth, scope.value) : null,
    ]);
    spending.value = loadedSpending;
    routingFlow.value = loadedFlow;
    status.value = { message: !showsFlow && loadedSpending.groups.length === 0 ? '이번 달 지출이 없습니다.' : '' };
  } catch (error) {
    if (isOutsideHousehold(error)) await router.replace('/family');
    else status.value = { message: '지출을 불러오지 못했습니다. 잠시 후 다시 시도하세요.', tone: 'error' };
  }
}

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

/** The share of the largest KRW spending, which is the most negative total; other currencies show no bar. */
function shareOfLargest(group: SpendingGroup): number {
  const largest = Math.min(0, ...wonGroups.value.map((won) => won.total));
  return group.currency === 'KRW' && largest < 0 ? group.total / largest : 0;
}

function spendingMeta(group: SpendingGroup): string {
  return `${group.count}건${group.currency === 'KRW' ? '' : ` · ${group.currency}`}`;
}

function spendingDetail(transaction: SpendingTransaction): string {
  const where = view.value === 'paymentMethod'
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
      <div class="month">{{ heading }}</div>
      <div v-if="total" class="total">{{ total }}</div>
      <div class="count">{{ summary }}</div>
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
    <page-status :message="status.message" :tone="status.tone" />

    <transition name="swap" mode="out-in">
      <ion-accordion-group v-if="spending && !routingFlow" :key="`${scope}-${view}`" :value="spending.groups[0]?.name" expand="inset">
        <money-group
          v-for="group in spending.groups"
          :key="group.name + group.currency"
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

      <div v-else-if="routingFlow" :key="`${scope}-flow`">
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
                :key="group.majorCategory + group.currency"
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
.month { color: var(--ion-color-medium); font-size: 13px; font-weight: 600; }
.total { font-size: 32px; font-weight: 800; letter-spacing: -0.02em; font-variant-numeric: tabular-nums; }
.count { margin-bottom: 4px; color: var(--ion-color-medium); font-size: 12px; }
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
