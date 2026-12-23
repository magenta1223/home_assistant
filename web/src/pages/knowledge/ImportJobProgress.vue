<script setup lang="ts">
import { computed } from 'vue';
import type { AcceptedImport, ImportJob } from '../../api/knowledge';

/** Where a submitted import stands: accepted, being analyzed, then stored, or failed in the analysis. */
const props = defineProps<{ sourceName: string; accepted: AcceptedImport; job: ImportJob }>();

const title = computed(() => ({
  COMPLETED: '기록을 저장했어요',
  FAILED: '분석하지 못했어요',
  PENDING: '기록을 분석하고 있어요',
  PROCESSING: '기록을 분석하고 있어요',
})[props.job.status]);

const analysisState = computed(() => ({ COMPLETED: 'done', FAILED: 'failed', PENDING: 'now', PROCESSING: 'now' })[props.job.status]);

const analysisDetail = computed(() => {
  const job = props.job;
  if (job.status === 'COMPLETED') return `기록 ${job.recordCount}개를 저장했어요.`;
  if (job.status === 'FAILED') return `서버가 잠시 뒤 다시 시도할 수 있어요. ${job.lastError}`;
  return job.status === 'PROCESSING' ? '분석 중이에요.' : '분석 순서를 기다리고 있어요.';
});
</script>

<template>
  <div class="job" :data-job="job.status">
    <div class="mark" aria-hidden="true" />
    <div role="status"><h1>{{ title }}</h1></div>
    <p class="sub">{{ sourceName }}</p>
    <ol class="timeline">
      <li data-state="done">
        <span class="dot" />
        <span><b>접수됨</b><small>새 기록 {{ accepted.importedRecordCount }}개 · 이미 있던 기록 {{ accepted.alreadyStoredRecordCount }}개</small></span>
      </li>
      <li :data-state="analysisState">
        <span class="dot" />
        <span><b>분석</b><small>{{ analysisDetail }}</small></span>
      </li>
      <li :data-state="job.status === 'COMPLETED' ? 'done' : undefined">
        <span class="dot" />
        <span><b>저장 완료</b><small>에피소드는 메모리 갱신 때 만들어져요.</small></span>
      </li>
    </ol>
    <p class="note">이 화면을 떠나도 분석은 계속돼요.</p>
  </div>
</template>

<style scoped>
.mark {
  display: grid;
  place-items: center;
  width: 64px;
  height: 64px;
  margin: 12px 0 22px;
  border-radius: 50%;
  background: rgba(var(--ion-color-primary-rgb), .12);
  transition: background .3s;
}
.mark::after {
  content: "";
  width: 30px;
  height: 30px;
  border: 3px solid var(--ion-color-step-200, #c6c6c8);
  border-top-color: var(--ion-color-primary);
  border-radius: 50%;
  animation: spin 1s linear infinite;
}
[data-job="COMPLETED"] .mark {
  background: var(--ion-color-primary) url('data:image/svg+xml;utf8,<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="white" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"><path d="M6 12l4 4 8-8"/></svg>') center/30px no-repeat;
}
[data-job="FAILED"] .mark { background: rgba(var(--ion-color-danger-rgb), .15); }
[data-job="COMPLETED"] .mark::after, [data-job="FAILED"] .mark::after { display: none; }
h1 { margin: 0; font-size: 26px; font-weight: 800; }
.sub { margin: 6px 0 0; color: var(--ion-color-medium); }
.timeline { margin: 28px 0 0; padding: 0; list-style: none; }
.timeline li { position: relative; display: grid; grid-template-columns: 24px 1fr; gap: 14px; padding-bottom: 22px; }
.timeline li:not(:last-child)::before {
  content: "";
  position: absolute;
  left: 11px;
  top: 26px;
  bottom: 2px;
  width: 2px;
  background: var(--ion-color-step-150, #e5e5ea);
}
.timeline li[data-state="done"]:not(:last-child)::before { background: var(--ion-color-primary); }
.dot {
  width: 24px;
  height: 24px;
  border: 2px solid var(--ion-color-step-250, #c6c6c8);
  border-radius: 50%;
  transition: all .3s;
}
[data-state="done"] .dot {
  border: 0;
  background: var(--ion-color-primary) url('data:image/svg+xml;utf8,<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="white" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"><path d="M6 12l4 4 8-8"/></svg>') center/13px no-repeat;
}
[data-state="now"] .dot { border-color: var(--ion-color-primary); box-shadow: inset 0 0 0 5px var(--ion-item-background), inset 0 0 0 12px var(--ion-color-primary); }
[data-state="failed"] .dot { border-color: var(--ion-color-danger); background: rgba(var(--ion-color-danger-rgb), .15); }
.timeline b { display: block; font-size: 15px; }
.timeline small { color: var(--ion-color-medium); font-size: 13px; overflow-wrap: anywhere; }
.timeline li:not([data-state]) b { color: var(--ion-color-medium); }
.note { color: var(--ion-color-medium); font-size: 13px; }
@keyframes spin { to { transform: rotate(360deg); } }
</style>
