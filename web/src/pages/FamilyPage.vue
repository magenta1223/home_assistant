<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { queryOptions, useMutation, useQuery, useQueryClient } from '@tanstack/vue-query';
import {
  IonButton, IonCheckbox, IonChip, IonInput, IonItem, IonLabel, IonList, IonListHeader, IonNote, IonRadio, IonRadioGroup,
  IonSkeletonText,
} from '@ionic/vue';
import LoadFailure from '../layout/LoadFailure.vue';
import PageLayout from '../layout/PageLayout.vue';
import { failureMessage } from '../format';
import { notify } from '../prompts';
import { membersQuery, sessionQuery } from '../queries';
import { useViewActive } from '../viewActive';
import { createHousehold, joinHousehold } from '../api/household';
import {
  findRoutingAccount, listPaymentMethodSettings, savePaymentMethodSettings, type PaymentMethodSetting,
} from '../api/finance';

/** The caller's payment methods and which of them is their routing account, null for none. */
interface PaymentSettings {
  methods: PaymentMethodSetting[];
  routingAccount: string | null;
}

const paymentSettingsQuery = queryOptions({ queryKey: ['paymentSettings'], queryFn: ({ signal }) => loadPaymentSettings(signal) });

const queryClient = useQueryClient();
const active = useViewActive();
const joinCode = ref('');

const { data: members, error: membersError, refetch: reloadMembers } = useQuery({ ...membersQuery, enabled: active });
const inHousehold = computed(() => (members.value?.length ?? 0) > 0);
const { data: saved, error: paymentError, refetch: reloadPaymentSettings } = useQuery({
  ...paymentSettingsQuery,
  enabled: computed(() => active.value && inHousehold.value),
});

async function loadPaymentSettings(signal: AbortSignal): Promise<PaymentSettings> {
  const [methods, routingAccount] = await Promise.all([listPaymentMethodSettings(signal), findRoutingAccount(signal)]);
  return { methods, routingAccount };
}

/** What the user edits: a copy of what is saved, which newly loaded settings replace only while nothing is edited. */
const form = ref<PaymentSettings | null>(null);
watch(saved, (loaded, before) => {
  const edited = form.value !== null && JSON.stringify(form.value) !== JSON.stringify(before);
  if (loaded && !edited) form.value = copyOf(loaded);
}, { immediate: true });

/** 결제수단 설정을 처음 불러오는 중인지. 가족이 있는지 아직 모르는 동안에도 자리를 잡아 둔다. */
const loadingPayment = computed(() =>
  !form.value && !membersError.value && !paymentError.value && (!members.value || inHousehold.value));

function copyOf(settings: PaymentSettings): PaymentSettings {
  return { ...settings, methods: settings.methods.map((method) => ({ ...method })) };
}

const { mutate: startHousehold, isPending: starting } = useMutation({
  mutationFn: () => createHousehold(),
  onSuccess: async () => {
    await reloadHousehold();
    notify('가족을 만들었습니다.', 'success');
  },
  onError: (error) => notify(failureMessage(error, { 409: '이미 다른 가족과 함께입니다.' }), 'danger'),
});

const { mutate: join, isPending: joining } = useMutation({
  mutationFn: joinHousehold,
  onSuccess: async () => {
    await reloadHousehold();
    joinCode.value = '';
    notify('가족에 합류했습니다.', 'success');
  },
  onError: (error) => notify(failureMessage(error, {
    400: '초대 코드가 맞지 않거나, 이미 쓰였거나, 만료되었습니다.',
    409: '이미 다른 사람과 가족으로 묶여 있어 합류할 수 없습니다.',
  }), 'danger'),
});

/** Loads the household just entered, and asks again what the user may do in it. */
function reloadHousehold() {
  return Promise.all([queryClient.invalidateQueries(membersQuery), queryClient.invalidateQueries(sessionQuery)]);
}

const { mutate: saveSettings, isPending: saving } = useMutation({
  mutationFn: ({ methods, routingAccount }: PaymentSettings) => savePaymentMethodSettings(methods, routingAccount),
  onSuccess: async (_, submitted) => {
    queryClient.setQueryData(paymentSettingsQuery.queryKey, submitted);
    await queryClient.invalidateQueries(paymentSettingsQuery);
    notify('결제수단 설정을 저장했습니다.', 'success');
  },
  onError: (error) => notify(failureMessage(error, { 400: '별칭은 30자까지 쓸 수 있습니다.' }), 'danger'),
});
</script>

<template>
  <page-layout title="가족">
    <load-failure v-if="membersError" :message="failureMessage(membersError)" @retry="reloadMembers" />
    <ion-list v-if="members || !membersError" inset>
      <ion-list-header><ion-label>우리 가족</ion-label></ion-list-header>
      <ion-item v-if="!members" lines="none" role="status" aria-label="불러오는 중">
        <div class="chips" aria-hidden="true">
          <ion-skeleton-text v-for="chip in 2" :key="chip" class="chip" animated />
        </div>
      </ion-item>
      <ion-item v-else-if="members.length > 0" lines="none">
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
        <ion-item button :disabled="starting || joining" @click="startHousehold()">
          <ion-label color="primary">가족 만들기</ion-label>
        </ion-item>
      </template>
    </ion-list>

    <load-failure v-if="paymentError" :message="failureMessage(paymentError)" @retry="reloadPaymentSettings" />
    <template v-if="loadingPayment || (inHousehold && form)">
      <ion-list inset>
        <ion-list-header><ion-label>가족에게 보여 줄 결제수단</ion-label></ion-list-header>
        <ion-item lines="none">
          <ion-note class="ion-text-wrap hint">체크한 결제수단의 지출만 가족 지출에 나옵니다. 별칭을 붙이면 결제수단 이름 대신 별칭으로 보입니다. routing으로 고른 계좌 하나의 거래로 이번 달 자금 흐름을 봅니다.</ion-note>
        </ion-item>
        <ion-radio-group v-if="form" v-model="form.routingAccount">
          <ion-item v-for="method in form.methods" :key="method.paymentMethod">
            <ion-checkbox slot="start" v-model="method.shared" :aria-label="`${method.paymentMethod} 가족에게 보이기`" />
            <ion-input
              :value="method.alias ?? ''"
              :label="method.paymentMethod"
              label-placement="stacked"
              placeholder="별칭"
              :maxlength="30"
              @ion-input="method.alias = $event.detail.value || undefined"
            />
            <ion-radio slot="end" :value="method.paymentMethod" :aria-label="`${method.paymentMethod} routing 계좌로 쓰기`" label-placement="stacked">routing</ion-radio>
          </ion-item>
          <ion-item v-if="form.methods.length === 0" lines="none">
            <ion-label color="medium">아직 주입된 거래가 없습니다.</ion-label>
          </ion-item>
        </ion-radio-group>
        <div v-else role="status" aria-label="불러오는 중">
          <ion-item v-for="row in 4" :key="row" aria-hidden="true">
            <ion-skeleton-text slot="start" class="mark" animated />
            <div class="method">
              <div class="name"><ion-skeleton-text class="skeleton-line" animated style="width: 60%" /></div>
              <div><ion-skeleton-text class="skeleton-line" animated style="width: 35%" /></div>
            </div>
            <ion-skeleton-text slot="end" class="routing" animated />
          </ion-item>
        </div>
      </ion-list>
      <div v-if="!form" class="actions">
        <ion-button expand="block" disabled>저장</ion-button>
      </div>
      <div v-else-if="form.methods.length > 0" class="actions">
        <ion-button expand="block" :disabled="saving" @click="saveSettings(copyOf(form))">저장</ion-button>
      </div>
    </template>

    <ion-list inset>
      <ion-list-header><ion-label>초대 코드로 합류</ion-label></ion-list-header>
      <form @submit.prevent="joinCode.trim() && join(joinCode)">
        <ion-item>
          <ion-input v-model="joinCode" aria-label="초대 코드" placeholder="예: ABCD2345" :maxlength="20" autocapitalize="characters" autocomplete="off" />
          <ion-button slot="end" type="submit" :disabled="starting || joining">합류</ion-button>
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
/* The sizes of a chip and of a payment method's row, so what arrives takes the same room. */
.chip {
  width: 84px;
  height: 32px;
  margin: 4px;
  border-radius: 16px;
}
.mark {
  width: 22px;
  height: 22px;
  border-radius: 50%;
}
.method {
  display: flex;
  flex-direction: column;
  justify-content: center;
  width: 100%;
  /* As tall as an ion-input with its label stacked above it. */
  height: 79px;
}
.routing {
  width: 48px;
  border-radius: 4px;
}
.name {
  font-size: 12px;
}
.hint {
  font-size: 13px;
}
.actions {
  margin: 0 16px 16px;
}
</style>
