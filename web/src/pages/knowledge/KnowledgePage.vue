<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useMutation, useQuery } from '@tanstack/vue-query';
import {
  IonButton, IonCheckbox, IonIcon, IonInput, IonItem, IonLabel, IonList, IonNote, IonProgressBar, IonRadio, IonRadioGroup,
  IonSegment, IonSegmentButton, IonSpinner, IonTextarea, IonToolbar, onIonViewWillEnter,
} from '@ionic/vue';
import { chatbubbleOutline, chevronBack, createOutline, documentOutline, downloadOutline } from 'ionicons/icons';
import ActionFailure from '../../layout/ActionFailure.vue';
import ListSkeleton from '../../layout/ListSkeleton.vue';
import LoadFailure from '../../layout/LoadFailure.vue';
import PageLayout from '../../layout/PageLayout.vue';
import ImportJobProgress from './ImportJobProgress.vue';
import { MAX_FILE_BYTES, fileSize, isTextFile, readUpload, type Upload } from './uploadFile';
import { takeSharedKakaoExport } from './sharedKakaoExport';
import { kakaoExporterLink } from './kakaoExporterLink';
import { failureMessage } from '../../format';
import { membersQuery } from '../../queries';
import { useViewActive } from '../../viewActive';
import { findImportJob, submitImport, type AcceptedImport } from '../../api/knowledge';

type Kind = 'KAKAO' | 'DOCUMENT' | 'TEXT';

/** How each kind of record is asked for; a kind with accept takes a file, the others take typed text. */
const KINDS: Record<Kind, { name: string; summary: string; icon: string; title: string; sub: string; accept?: string; limit?: string }> = {
  KAKAO: {
    name: '카카오톡 대화',
    summary: '대화 내보내기로 받은 .txt 파일',
    icon: chatbubbleOutline,
    title: '카카오톡 대화 파일을 올려 주세요',
    sub: '채팅방 설정 → 대화 내용 내보내기에서 받은 .txt 파일이에요.',
    accept: '.txt,text/plain',
    limit: '.txt 파일',
  },
  DOCUMENT: {
    name: '문서·사진',
    summary: 'PDF, 이미지, 텍스트 파일 · 20MB까지',
    icon: documentOutline,
    title: '문서나 사진을 올려 주세요',
    sub: '텍스트 파일은 내용을 읽고, PDF·이미지는 원본과 해석을 evidence로 보존해요.',
    accept: '.txt,text/plain,.pdf,application/pdf,image/*',
    limit: 'PDF, 이미지, 텍스트 파일 · 20MB까지',
  },
  TEXT: {
    name: '직접 쓰기',
    summary: '기억해 둘 내용을 바로 입력',
    icon: createOutline,
    title: '기억해 둘 내용을 적어 주세요',
    sub: '가족과 나눈 결정, 일정, 메모 무엇이든 괜찮아요.',
  },
};
const INPUT_STEPS = 4;
const JOB_POLL_MILLIS = 3000;

const route = useRoute();
const router = useRouter();
const fileInput = ref<HTMLInputElement | null>(null);
const active = useViewActive();
const step = ref(1);
const kind = ref<Kind | null>(null);
const upload = ref<Upload | null>(null);
/** The chosen file while it is read; null once it is read or dropped, so a dropped file is not taken. */
const reading = ref<File | null>(null);
const text = ref('');
const sourceName = ref('');
const audience = ref<'restricted' | 'household'>('restricted');
const allowedUserIds = ref<string[]>([]);
const error = ref('');
const accepted = ref<AcceptedImport | null>(null);
const exporterLink = kakaoExporterLink(location.origin + route.path);

/** The members who may be chosen to see the record; a caller in no household is sent to join one. */
const { data: members, error: membersError, isFetching: loadingMembers, refetch: reloadMembers } = useQuery({ ...membersQuery, enabled: active });
watch([active, members, loadingMembers], ([onScreen, loaded, loading]) => {
  if (onScreen && !loading && loaded?.length === 0) router.replace('/family');
});

/** Where the analysis of the submitted record stands, asked again while the page is open until it completes or fails or cannot be asked. */
const { data: job, error: jobError, refetch: reloadJob } = useQuery({
  queryKey: ['importJob', computed(() => accepted.value?.jobId)],
  queryFn: ({ signal }) => findImportJob(accepted.value!.jobId, signal),
  enabled: computed(() => active.value && accepted.value !== null),
  refetchInterval: ({ state: { status, data } }) =>
    status === 'error' || data?.status === 'COMPLETED' || data?.status === 'FAILED' ? false : JOB_POLL_MILLIS,
});

// Opened from the share sheet, the page starts on the shared KakaoTalk export.
onIonViewWillEnter(async () => {
  if (route.query.shared === 'kakao') await openSharedKakaoExport();
});

const takesFile = computed(() => kind.value !== null && KINDS[kind.value].accept !== undefined);
const householdVisible = computed(() => audience.value === 'household');
const preview = computed(() => upload.value?.text.split(/\r?\n/).filter(Boolean).slice(0, 3).join('\n') ?? '');

const stepComplete = computed(() => {
  if (step.value === 1) return kind.value !== null;
  if (step.value === 2) return (upload.value !== null || (!takesFile.value && text.value.trim() !== '')) && sourceName.value.trim() !== '';
  if (step.value === 3) return householdVisible.value || allowedUserIds.value.length > 0;
  return true;
});

const nextLabel = computed(() => {
  if (step.value === 3 && !householdVisible.value && allowedUserIds.value.length > 0) return `${allowedUserIds.value.length}명 선택 · 다음`;
  if (step.value === INPUT_STEPS) return '분석하고 저장';
  if (accepted.value) return '다른 기록 넣기';
  return '다음';
});

const audienceSummary = computed(() => householdVisible.value
  ? '가족 모두'
  : (members.value ?? []).filter((member) => allowedUserIds.value.includes(member.userId)).map((member) => member.name).join(', '));

function chooseKind(chosen: Kind) {
  kind.value = chosen;
  dropUpload();
  text.value = '';
  sourceName.value = '';
  error.value = '';
  step.value = 2;
}

/** Lets go of the chosen file and of the record name taken from it; a name the user typed stays. */
function dropUpload() {
  if (upload.value && sourceName.value === nameOf(upload.value.file)) sourceName.value = '';
  upload.value = null;
  reading.value = null;
}

/** Starts a KakaoTalk record over on the export shared from the phone's share sheet, if one is waiting. */
async function openSharedKakaoExport() {
  await router.replace('/knowledge');
  const file = await takeSharedKakaoExport();
  if (!file) return;
  startOver();
  chooseKind('KAKAO');
  await acceptFile(file);
}

async function pickFile(event: Event) {
  const file = (event.target as HTMLInputElement).files?.[0];
  (event.target as HTMLInputElement).value = '';
  error.value = '';
  if (file) await acceptFile(file);
}

/** Takes [file] as the upload when it fits the chosen kind, and names the record after it; otherwise says why not. */
async function acceptFile(file: File) {
  if (file.size > MAX_FILE_BYTES) {
    error.value = '파일은 20MB 이하여야 합니다.';
    return;
  }
  if (kind.value === 'KAKAO' && !isTextFile(file)) {
    error.value = '카카오톡 내보내기는 .txt 파일만 사용할 수 있습니다.';
    return;
  }
  dropUpload();
  reading.value = file;
  const read = await readUpload(file).catch(() => null);
  if (reading.value !== file) return;
  reading.value = null;
  upload.value = read;
  if (!read) error.value = '파일을 읽지 못했습니다. 다시 선택하세요.';
  else if (!sourceName.value) sourceName.value = nameOf(file);
}

/** The name a record gets from its file: the file name without its extension. */
function nameOf(file: File): string {
  return file.name.replace(/\.[^.]+$/, '');
}

function toggleAllowed(userId: string, allowed: boolean) {
  allowedUserIds.value = allowed ? [...allowedUserIds.value, userId] : allowedUserIds.value.filter((id) => id !== userId);
}

/** Moves on: the next step, the submission after the last input step, or a fresh start after a submission. */
function next() {
  if (accepted.value) startOver();
  else if (step.value === INPUT_STEPS) submit();
  else step.value += 1;
}

const FAILURES: Record<number, string> = {
  400: '기록을 넣지 못했습니다. 파일 형식(PDF, PNG, JPEG, WebP, 텍스트)과 내용, 볼 수 있는 사람을 확인하세요.',
  409: '이미 저장된 기록이 있어 넣지 못했습니다. 새 기록도 있다면 볼 수 있는 사람을 전과 같게 골라 다시 넣으세요.',
  503: '기록 저장을 지금 사용할 수 없습니다. 잠시 후 다시 시도하세요.',
};

const { mutate: submit, isPending: submitting } = useMutation({
  mutationFn: () => submitImport({
    sourceType: kind.value === 'KAKAO' ? 'KAKAO' : 'TEXT',
    sourceName: sourceName.value.trim(),
    householdVisible: householdVisible.value,
    allowedUserIds: householdVisible.value ? [] : allowedUserIds.value,
    text: upload.value ? upload.value.text : text.value,
    reference: upload.value?.reference ?? null,
  }),
  onMutate: () => { error.value = ''; },
  onSuccess: (answer) => {
    accepted.value = answer;
    step.value = INPUT_STEPS + 1;
  },
  onError: (failure) => { error.value = failureMessage(failure, FAILURES); },
});

function startOver() {
  accepted.value = null;
  kind.value = null;
  dropUpload();
  text.value = '';
  sourceName.value = '';
  audience.value = 'restricted';
  allowedUserIds.value = [];
  step.value = 1;
}
</script>

<template>
  <page-layout title="지식 주입">
    <div class="wizard">
      <div v-if="!accepted" class="progress">
        <ion-button v-if="step > 1" fill="clear" size="small" aria-label="이전" :disabled="submitting" @click="step -= 1">
          <ion-icon slot="icon-only" :icon="chevronBack" />
        </ion-button>
        <ion-progress-bar aria-label="입력 단계" :value="step / INPUT_STEPS" />
        <span class="step-count">{{ step }}/{{ INPUT_STEPS }}</span>
      </div>

      <transition name="step" mode="out-in">
        <section v-if="step === 1" key="kind">
          <h1>어떤 기록을 넣을까요?</h1>
          <p class="sub">넣은 기록은 대화에서 근거로 쓰여요.</p>
          <ion-radio-group :value="kind" @ion-change="chooseKind($event.detail.value)">
            <ion-list inset class="flush">
              <ion-item v-for="(option, value) in KINDS" :key="value">
                <ion-icon slot="start" :icon="option.icon" color="primary" />
                <ion-radio :value="value" justify="space-between">
                  <ion-label><h2>{{ option.name }}</h2><p>{{ option.summary }}</p></ion-label>
                </ion-radio>
              </ion-item>
            </ion-list>
          </ion-radio-group>
          <div v-if="exporterLink" class="import">
            <ion-button expand="block" fill="outline" :href="exporterLink">
              <ion-icon slot="start" :icon="downloadOutline" />
              카카오톡에서 가져오기
            </ion-button>
            <ion-note>카카오톡에서 대화를 내보내 여기에 바로 저장해요.</ion-note>
          </div>
        </section>

        <section v-else-if="step === 2 && kind" key="content">
          <h1>{{ KINDS[kind].title }}</h1>
          <p class="sub">{{ KINDS[kind].sub }}</p>
          <template v-if="takesFile">
            <input ref="fileInput" type="file" hidden :accept="KINDS[kind].accept" @change="pickFile">
            <ion-list inset class="flush">
              <ion-item v-if="reading">
                <ion-label><h2>{{ reading.name }}</h2><p>파일을 읽는 중…</p></ion-label>
                <ion-spinner slot="end" />
              </ion-item>
              <ion-item v-else-if="upload" button @click="fileInput?.click()">
                <ion-icon slot="start" :icon="documentOutline" color="primary" />
                <ion-label><h2>{{ upload.file.name }}</h2><p>{{ fileSize(upload.file.size) }}</p></ion-label>
                <ion-note slot="end">바꾸기</ion-note>
              </ion-item>
              <ion-item v-else button @click="fileInput?.click()">
                <ion-label color="primary"><h2>파일 선택</h2><p>{{ KINDS[kind].limit }}</p></ion-label>
              </ion-item>
            </ion-list>
            <pre v-if="preview" class="preview">{{ preview }}</pre>
          </template>
          <ion-list v-else inset class="flush">
            <ion-item>
              <ion-textarea v-model="text" aria-label="기록 내용" placeholder="기억해 둘 내용을 입력하세요." :rows="6" auto-grow />
            </ion-item>
          </ion-list>
          <ion-list inset class="flush">
            <ion-item>
              <ion-input v-model="sourceName" label="이 기록의 이름" label-placement="stacked" placeholder="예: 가족 대화 2026-11" :maxlength="200" helper-text="나중에 출처로 보여요." />
            </ion-item>
          </ion-list>
          <action-failure :message="error" />
        </section>

        <section v-else-if="step === 3" key="audience">
          <h1>누가 볼 수 있나요?</h1>
          <p class="sub">고른 사람의 대화에서만 이 기록이 근거로 쓰여요.</p>
          <ion-segment v-model="audience">
            <ion-segment-button value="restricted"><ion-label>골라서</ion-label></ion-segment-button>
            <ion-segment-button value="household"><ion-label>가족 공개</ion-label></ion-segment-button>
          </ion-segment>
          <template v-if="!householdVisible">
            <load-failure v-if="membersError" :message="failureMessage(membersError)" @retry="reloadMembers" />
            <list-skeleton v-else-if="!members" :rows="2" class="flush" />
            <ion-list v-if="members" inset class="flush">
              <ion-item v-for="member in members" :key="member.userId">
                <ion-checkbox
                  :checked="allowedUserIds.includes(member.userId)"
                  justify="space-between"
                  @ion-change="toggleAllowed(member.userId, $event.detail.checked)"
                >{{ member.name }}</ion-checkbox>
              </ion-item>
            </ion-list>
          </template>
        </section>

        <section v-else-if="step === INPUT_STEPS && kind" key="confirm">
          <h1>이대로 넣을까요?</h1>
          <p class="sub">분석은 서버에서 진행돼요.</p>
          <ion-list inset class="flush">
            <ion-item button detail :disabled="submitting" @click="step = 1"><ion-label><p>종류</p><h2>{{ KINDS[kind].name }}</h2></ion-label></ion-item>
            <ion-item button detail :disabled="submitting" @click="step = 2"><ion-label><p>내용</p><h2>{{ upload ? upload.file.name : `${text.trim().length}자` }}</h2></ion-label></ion-item>
            <ion-item button detail :disabled="submitting" @click="step = 2"><ion-label><p>이름</p><h2>{{ sourceName.trim() }}</h2></ion-label></ion-item>
            <ion-item button detail :disabled="submitting" @click="step = 3"><ion-label><p>볼 수 있는 사람</p><h2>{{ audienceSummary }}</h2></ion-label></ion-item>
          </ion-list>
          <action-failure :message="error" />
        </section>

        <section v-else-if="accepted" key="job">
          <load-failure v-if="jobError" :message="failureMessage(jobError)" @retry="reloadJob" />
          <import-job-progress :source-name="sourceName.trim()" :accepted="accepted" :job="job ?? { status: 'PENDING' }" />
        </section>
      </transition>
    </div>

    <template #footer>
      <ion-toolbar class="cta">
        <ion-button expand="block" :disabled="!stepComplete || submitting" @click="next">{{ nextLabel }}</ion-button>
      </ion-toolbar>
    </template>
  </page-layout>
</template>

<style scoped>
.wizard { padding: 0 20px 24px; }
.progress { display: flex; align-items: center; gap: 8px; min-height: 36px; margin-bottom: 12px; }
.progress ion-progress-bar { flex: 1; height: 6px; border-radius: 999px; }
.step-count { color: var(--ion-color-medium); font-size: 13px; font-variant-numeric: tabular-nums; }
h1 { margin: 0; font-size: 26px; font-weight: 800; letter-spacing: -0.02em; }
.sub { margin: 6px 0 18px; color: var(--ion-color-medium); }
.flush { margin-inline: 0; }
.import { margin-top: 28px; text-align: center; }
.import ion-note { display: block; margin-top: 6px; font-size: 13px; }
ion-segment { margin-bottom: 4px; }
.preview {
  margin: 0 0 16px;
  padding: 12px 14px;
  border-radius: 10px;
  background: var(--ion-item-background);
  color: var(--ion-color-medium);
  font: inherit;
  font-size: 13px;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.cta { padding: 4px 12px; }
.step-enter-active, .step-leave-active { transition: opacity .18s ease, transform .18s ease; }
.step-enter-from { opacity: 0; transform: translateX(16px); }
.step-leave-to { opacity: 0; transform: translateX(-16px); }
</style>
