<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { queryOptions, useMutation, useQuery, useQueryClient } from '@tanstack/vue-query';
import { IonButton, IonIcon, IonItem, IonLabel, IonList, IonListHeader, IonSpinner, onIonViewWillEnter } from '@ionic/vue';
import { cardOutline, chatbubbleOutline } from 'ionicons/icons';
import ActionFailure from '../../layout/ActionFailure.vue';
import ListSkeleton from '../../layout/ListSkeleton.vue';
import LoadFailure from '../../layout/LoadFailure.vue';
import PageLayout from '../../layout/PageLayout.vue';
import BanksaladImport from './BanksaladImport.vue';
import KakaoImportModal from './KakaoImportModal.vue';
import { readKakaoExport } from './exportFile';
import { takeAwaitedKakaoImport } from './kakaoImportRequest';
import { takeSharedKakaoExport } from './sharedKakaoExport';
import { dateTime, failureMessage } from '../../format';
import { useViewActive } from '../../viewActive';
import { HttpError } from '../../api/http';
import { isOutsideHousehold } from '../../api/household';
import { findRecentImportJobs, submitKakaoImport, type ImportJob, type KakaoImport } from '../../api/knowledge';

const JOB_POLL_MILLIS = 3000;

const SUBMIT_FAILURES: Record<number, string> = {
  400: '대화를 저장하지 못했습니다. 카카오톡에서 내보낸 대화인지, 볼 수 있는 사람이 가족인지 확인하고 다시 가져오세요.',
  409: '새로 저장할 대화가 없습니다. 볼 수 있는 사람을 전과 다르게 골랐다면, 전과 같게 골라 다시 가져오세요.',
  503: '기록 저장을 지금 사용할 수 없습니다. 잠시 후 다시 시도하세요.',
};

const route = useRoute();
const router = useRouter();
const queryClient = useQueryClient();
const active = useViewActive();
const openModal = ref<'kakao' | 'banksalad' | null>(null);
/** Why the last shared export was not sent to the server; empty when it was. */
const rejection = ref('');

/** The latest imports of the user, asked again while the page is open until none is waiting or being analyzed. */
const jobsQuery = queryOptions({
  queryKey: ['importJobs'],
  queryFn: ({ signal }) => findRecentImportJobs(signal),
  refetchInterval: ({ state }) => state.data?.some(isUnfinished) ? JOB_POLL_MILLIS : false,
});
const { data: jobs, error: jobsError, refetch: reloadJobs } = useQuery({ ...jobsQuery, enabled: active });

// A caller in no household is sent to join one.
watch(jobsError, (failure) => {
  if (isOutsideHousehold(failure)) router.replace('/family');
});

const { mutate: submit, isPending: submitting, error: submitError, variables: submitted, reset: forgetSubmission } = useMutation({
  mutationFn: submitKakaoImport,
  onSettled: () => queryClient.invalidateQueries(jobsQuery),
});

/** Whether sending the same export again may succeed: no answer arrived, or the server failed. */
const resendable = computed(() => submitError.value !== null &&
  !(submitError.value instanceof HttpError && submitError.value.status < 500));

// Opened from the share sheet, the page saves the shared KakaoTalk export.
onIonViewWillEnter(async () => {
  if (route.query.shared === 'kakao') await saveSharedKakaoExport();
});

/** Saves the export shared from the phone's share sheet for the viewers of the request this app made for it, or says why not. */
async function saveSharedKakaoExport() {
  await router.replace('/knowledge');
  const file = await takeSharedKakaoExport();
  if (!file) return;
  forgetSubmission();
  rejection.value = '';
  try {
    submit(await awaitedImportOf(file));
  } catch (failure) {
    rejection.value = (failure as Error).message;
  }
}

/** The import the awaited request asked for, with the text of [file]; throws with a message to show when it cannot be saved. */
async function awaitedImportOf(file: File): Promise<KakaoImport> {
  const request = takeAwaitedKakaoImport();
  if (!request) throw new Error('이 대화는 저장하지 않았습니다. 가져오기 탭의 "카카오톡에서 가져오기"로 시작하세요.');
  const householdVisible = request.audience === 'household';
  return {
    sourceName: request.roomName,
    householdVisible,
    allowedUserIds: householdVisible ? [] : request.allowedUserIds,
    text: await readKakaoExport(file),
  };
}

function isUnfinished(job: ImportJob): boolean {
  return job.status === 'PENDING' || job.status === 'PROCESSING';
}

function stateOf(job: ImportJob): string {
  switch (job.status) {
    case 'PENDING': return '대기';
    case 'PROCESSING': return '분석 중';
    case 'COMPLETED': return `저장됨 ${job.recordCount}개`;
    case 'FAILED': return '실패';
  }
}
</script>

<template>
  <page-layout title="가져오기">
    <ion-list inset>
      <ion-item button detail @click="openModal = 'kakao'">
        <ion-icon slot="start" :icon="chatbubbleOutline" color="primary" aria-hidden="true" />
        <ion-label>카카오톡에서 가져오기</ion-label>
      </ion-item>
      <ion-item button detail @click="openModal = 'banksalad'">
        <ion-icon slot="start" :icon="cardOutline" color="primary" aria-hidden="true" />
        <ion-label>뱅크샐러드에서 가져오기</ion-label>
      </ion-item>
    </ion-list>

    <ion-list v-if="submitting" inset role="status">
      <ion-item>
        <ion-label class="ion-text-wrap">{{ submitted?.sourceName }} 대화를 보내는 중…</ion-label>
        <ion-spinner slot="end" />
      </ion-item>
    </ion-list>
    <action-failure :message="rejection" />
    <template v-if="submitError">
      <action-failure :message="failureMessage(submitError, SUBMIT_FAILURES)" />
      <ion-button v-if="resendable" fill="clear" size="small" class="resend" @click="submit(submitted!)">다시 시도</ion-button>
    </template>

    <load-failure v-if="jobsError && !isOutsideHousehold(jobsError)" :message="failureMessage(jobsError)" @retry="reloadJobs" />
    <list-skeleton v-else-if="!jobs" :rows="3" />
    <ion-list v-if="jobs" inset>
      <ion-list-header><ion-label>최근 기록</ion-label></ion-list-header>
      <ion-item v-for="job in jobs" :key="job.jobId">
        <ion-label class="ion-text-wrap">
          <h3>{{ job.sourceName }}</h3>
          <p>{{ dateTime(job.updatedAt) }}</p>
          <p v-if="job.status === 'FAILED'" class="reason">{{ job.lastError }}</p>
        </ion-label>
        <ion-label slot="end" :color="job.status === 'FAILED' ? 'danger' : 'medium'">{{ stateOf(job) }}</ion-label>
      </ion-item>
      <ion-item v-if="jobs.length === 0">
        <ion-label color="medium">아직 가져온 기록이 없습니다.</ion-label>
      </ion-item>
    </ion-list>

    <kakao-import-modal :open="openModal === 'kakao'" @close="openModal = null" />
    <banksalad-import :open="openModal === 'banksalad'" @close="openModal = null" />
  </page-layout>
</template>

<style scoped>
.reason { overflow-wrap: anywhere; }
.resend { margin: 0 12px 12px; }
</style>
