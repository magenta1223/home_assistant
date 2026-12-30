<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { queryOptions, useQuery, useQueryClient } from '@tanstack/vue-query';
import { IonItem, IonLabel, IonList, IonListHeader, IonNote, IonSpinner } from '@ionic/vue';
import ActionFailure from '../../layout/ActionFailure.vue';
import { askNotificationPermission, isPushEnabled, resendPushSubscription, subscribeToPush } from '../../api/push';
import { notify } from '../../prompts';

/** Offers to turn on notifications on this device, until they are on; read only while the page is [active]. */
const props = defineProps<{ active: boolean }>();

const pushQuery = queryOptions({ queryKey: ['pushEnabled'], queryFn: isPushEnabled });

/** The step turning on notifications waits on, shown on its row so a stuck step can be told apart. */
const PUSH_STEPS = {
  asking: '알림 허용을 기다리는 중… 창이 뜨지 않으면 브라우저 설정의 사이트 알림에서 이 사이트를 허용하세요.',
  subscribing: '알림 받을 준비를 하는 중…',
};

const queryClient = useQueryClient();
const { data: receivesPush } = useQuery({ ...pushQuery, enabled: () => props.active });
const pushStep = ref<keyof typeof PUSH_STEPS | null>(null);
const pushFailure = ref('');

onMounted(resendPushSubscription);

async function turnOnPush() {
  pushFailure.value = '';
  try {
    pushStep.value = 'asking';
    await askNotificationPermission();
    pushStep.value = 'subscribing';
    await subscribeToPush();
    queryClient.setQueryData(pushQuery.queryKey, true);
    notify('이 기기에서 알림을 받습니다.', 'success');
  } catch (failure) {
    pushFailure.value = (failure as Error).message;
  } finally {
    pushStep.value = null;
  }
}
</script>

<template>
  <ion-list v-if="receivesPush === false" inset>
    <ion-list-header><ion-label>알림</ion-label></ion-list-header>
    <ion-item lines="none">
      <ion-note class="ion-text-wrap">일정이 시작하기 30분 전과 종일 일정의 아침 9시, 할 일이 맡겨지거나 완료되거나 누가 재촉했을 때, 마감일과 그다음 날에 이 기기로 알려 줍니다. iPhone은 홈 화면에 추가한 앱에서, Android는 Chrome에서 켜세요.</ion-note>
    </ion-item>
    <ion-item button :disabled="pushStep !== null" @click="turnOnPush">
      <ion-label color="primary" class="ion-text-wrap">{{ pushStep ? PUSH_STEPS[pushStep] : '이 기기에서 알림 받기' }}</ion-label>
      <ion-spinner v-if="pushStep" slot="end" />
    </ion-item>
  </ion-list>
  <action-failure :message="pushFailure" />
</template>
