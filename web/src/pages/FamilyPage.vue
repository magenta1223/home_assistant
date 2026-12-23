<script setup lang="ts">
import { ref } from 'vue';
import { useQueryClient } from '@tanstack/vue-query';
import {
  IonButton, IonCheckbox, IonChip, IonInput, IonItem, IonLabel, IonList, IonListHeader, IonNote, IonRadio, IonRadioGroup,
  onIonViewWillEnter,
} from '@ionic/vue';
import PageLayout from '../layout/PageLayout.vue';
import PageStatus from '../layout/PageStatus.vue';
import { failureMessage } from '../format';
import { sessionQuery } from '../queries';
import { createHousehold, joinHousehold, listMembers, type HouseholdMember } from '../api/household';
import {
  designateRoutingAccount, findRoutingAccount, listPaymentMethodSettings, savePaymentMethodSettings, type PaymentMethodSetting,
} from '../api/finance';

const queryClient = useQueryClient();
const members = ref<HouseholdMember[] | null>(null);
const paymentMethods = ref<PaymentMethodSetting[] | null>(null);
const routingAccount = ref<string | null>(null);
const joinCode = ref('');
const status = ref<{ message: string; tone?: 'error' | 'success' }>({ message: '' });
const busy = ref(false);

onIonViewWillEnter(() => Promise.all([loadMembers(), loadPaymentMethods()]));

async function loadMembers() {
  try {
    members.value = await listMembers();
  } catch (error) {
    showFailure(error);
  }
}

async function loadPaymentMethods() {
  try {
    [paymentMethods.value, routingAccount.value] = await Promise.all([listPaymentMethodSettings(), findRoutingAccount()]);
  } catch (error) {
    showFailure(error);
  }
}

/** Runs one action with every button waiting, and shows what it reports or the failure message picked for its status. */
async function run(act: () => Promise<string>, byStatus: Record<number, string>) {
  busy.value = true;
  try {
    status.value = { message: await act(), tone: 'success' };
  } catch (error) {
    showFailure(error, byStatus);
  } finally {
    busy.value = false;
  }
}

function showFailure(error: unknown, byStatus: Record<number, string> = {}) {
  status.value = { message: failureMessage(error, byStatus), tone: 'error' };
}

function startHousehold() {
  return run(async () => {
    members.value = await createHousehold();
    queryClient.invalidateQueries(sessionQuery);
    await loadPaymentMethods();
    return '';
  }, { 409: '이미 다른 가족과 함께입니다.' });
}

function join() {
  if (!joinCode.value.trim()) return;
  return run(async () => {
    members.value = await joinHousehold(joinCode.value);
    queryClient.invalidateQueries(sessionQuery);
    joinCode.value = '';
    return '가족에 합류했습니다.';
  }, {
    400: '초대 코드가 맞지 않거나, 이미 쓰였거나, 만료되었습니다.',
    409: '이미 다른 사람과 가족으로 묶여 있어 합류할 수 없습니다.',
  });
}

function saveSettings() {
  return run(async () => {
    paymentMethods.value = await savePaymentMethodSettings(paymentMethods.value ?? []);
    if (routingAccount.value) await designateRoutingAccount(routingAccount.value);
    return '결제수단 설정을 저장했습니다.';
  }, { 400: '별칭은 30자까지 쓸 수 있습니다.' });
}
</script>

<template>
  <page-layout title="가족">
    <page-status :message="status.message" :tone="status.tone" />

    <ion-list v-if="members" inset>
      <ion-list-header><ion-label>우리 가족</ion-label></ion-list-header>
      <ion-item v-if="members.length > 0" lines="none">
        <div class="chips">
          <ion-chip v-for="member in members" :key="member.userId" color="primary">
            {{ member.name }}{{ member.role === 'ADMIN' ? ' (관리자)' : '' }}
          </ion-chip>
        </div>
      </ion-item>
      <template v-else>
        <ion-item lines="none">
          <ion-label color="medium" class="ion-text-wrap">아직 가족이 없습니다. 가족을 새로 만들어 관리자가 되거나, 받은 초대 코드로 합류하세요.</ion-label>
        </ion-item>
        <ion-item button :disabled="busy" @click="startHousehold">
          <ion-label color="primary">가족 만들기</ion-label>
        </ion-item>
      </template>
    </ion-list>

    <template v-if="paymentMethods">
      <ion-radio-group v-model="routingAccount">
        <ion-list inset>
          <ion-list-header><ion-label>가족에게 보여 줄 결제수단</ion-label></ion-list-header>
          <ion-item lines="none">
            <ion-note class="ion-text-wrap hint">체크한 결제수단의 지출만 가족 지출에 나옵니다. 별칭을 붙이면 결제수단 이름 대신 별칭으로 보입니다. routing으로 고른 계좌 하나의 거래로 이번 달 자금 흐름을 봅니다.</ion-note>
          </ion-item>
          <ion-item v-for="method in paymentMethods" :key="method.paymentMethod">
            <ion-checkbox slot="start" v-model="method.shared" :aria-label="`${method.paymentMethod} 가족에게 보이기`" />
            <ion-input
              :value="method.alias ?? ''"
              :label="method.paymentMethod"
              label-placement="stacked"
              placeholder="별칭"
              :maxlength="30"
              @ion-input="method.alias = String($event.detail.value ?? '')"
            />
            <ion-radio slot="end" :value="method.paymentMethod" label-placement="stacked">routing</ion-radio>
          </ion-item>
          <ion-item v-if="paymentMethods.length === 0" lines="none">
            <ion-label color="medium">아직 주입된 거래가 없습니다.</ion-label>
          </ion-item>
        </ion-list>
      </ion-radio-group>
      <div v-if="paymentMethods.length > 0" class="actions">
        <ion-button expand="block" :disabled="busy" @click="saveSettings">저장</ion-button>
      </div>
    </template>

    <ion-list inset>
      <ion-list-header><ion-label>초대 코드로 합류</ion-label></ion-list-header>
      <form @submit.prevent="join">
        <ion-item>
          <ion-input v-model="joinCode" aria-label="초대 코드" placeholder="예: ABCD2345" :maxlength="20" autocapitalize="characters" autocomplete="off" />
          <ion-button slot="end" type="submit" :disabled="busy">합류</ion-button>
        </ion-item>
      </form>
    </ion-list>
  </page-layout>
</template>

<style scoped>
.chips {
  display: flex;
  flex-wrap: wrap;
  padding: 4px 0 8px;
}
.hint {
  font-size: 13px;
}
.actions {
  margin: 0 16px 16px;
}
</style>
