<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { IonButton, IonItem, IonLabel, IonList, IonListHeader } from '@ionic/vue';
import PageLayout from '../layout/PageLayout.vue';
import { HttpError } from '../api/http';
import { findImportBacklog, type ImportBacklog } from '../api/importBacklog';
import {
  changeMemberRole,
  createInvitation,
  listMembers,
  listUnusedInvitations,
  removeMember,
  revokeInvitation,
  type CreatedInvitation,
  type HouseholdMember,
  type UnusedInvitation,
} from '../api/household';

const status = ref('');
const backlog = ref<ImportBacklog | null>(null);
const members = ref<HouseholdMember[] | null>(null);
const invitations = ref<UnusedInvitation[] | null>(null);
const createdInvitation = ref<CreatedInvitation | null>(null);
/** The action running now, so its button waits until it ends. */
const runningAction = ref<string | null>(null);

onMounted(loadPage);

/** Opens the page with the import backlog, which only a household admin may read, then the members and invitations. */
async function loadPage() {
  try {
    backlog.value = await findImportBacklog();
  } catch (error) {
    status.value = error instanceof HttpError && error.status === 401
      ? '로그인이 필요합니다. 가족 화면에서 로그인하세요.'
      : '가족 관리자만 볼 수 있습니다.';
    return;
  }
  status.value = '';
  await Promise.all([loadMembers(), loadInvitations()]);
}

async function loadMembers() {
  members.value = await listMembers();
}

async function loadInvitations() {
  invitations.value = await listUnusedInvitations();
}

/** Runs one button's action, then shows the failure message picked for its status, or reloads what the action changed. */
async function run(action: string, act: () => Promise<unknown>, reload: () => Promise<void>, failureMessage: (error: unknown) => string) {
  runningAction.value = action;
  try {
    await act();
    status.value = '';
    await reload();
  } catch (error) {
    status.value = failureMessage(error);
  } finally {
    runningAction.value = null;
  }
}

function memberFailure(error: unknown): string {
  return error instanceof HttpError && error.status === 409
    ? '가족에는 관리자가 한 명 이상 있어야 합니다.'
    : '요청을 처리하지 못했습니다.';
}

function toggleRole(member: HouseholdMember) {
  return run(`role:${member.userId}`, () => changeMemberRole(member.userId, member.role === 'ADMIN' ? 'MEMBER' : 'ADMIN'), loadMembers, memberFailure);
}

function remove(member: HouseholdMember) {
  return run(`remove:${member.userId}`, () => removeMember(member.userId), loadMembers, memberFailure);
}

function invite() {
  return run('invite', async () => { createdInvitation.value = await createInvitation(); }, loadInvitations, () => '초대 코드를 만들지 못했습니다.');
}

function revoke(invitation: UnusedInvitation) {
  return run(`revoke:${invitation.invitationId}`, () => revokeInvitation(invitation.invitationId), loadInvitations, () => '초대를 취소하지 못했습니다.');
}

function dateTime(iso: string): string {
  return new Date(iso).toLocaleString('ko-KR');
}
</script>

<template>
  <page-layout title="관리">
    <p v-if="status" class="status" role="status">{{ status }}</p>

    <ion-list v-if="members" inset>
      <ion-list-header><ion-label>구성원</ion-label></ion-list-header>
      <ion-item v-for="member in members" :key="member.userId">
        <ion-label>{{ member.name }}{{ member.role === 'ADMIN' ? ' (관리자)' : '' }}</ion-label>
        <ion-button slot="end" fill="clear" size="small" :disabled="runningAction === `role:${member.userId}`" @click="toggleRole(member)">
          {{ member.role === 'ADMIN' ? '구성원으로' : '관리자로' }}
        </ion-button>
        <ion-button slot="end" fill="clear" size="small" color="danger" :disabled="runningAction === `remove:${member.userId}`" @click="remove(member)">
          내보내기
        </ion-button>
      </ion-item>
    </ion-list>

    <template v-if="invitations">
      <ion-list inset>
        <ion-list-header><ion-label>가족 초대</ion-label></ion-list-header>
        <ion-item button :disabled="runningAction === 'invite'" @click="invite">
          <ion-label color="primary">초대 코드 만들기</ion-label>
        </ion-item>
        <ion-item v-if="createdInvitation">
          <ion-label>
            <div class="code">{{ createdInvitation.code }}</div>
            <p>{{ dateTime(createdInvitation.expiresAt) }}까지 한 번 쓸 수 있습니다.</p>
          </ion-label>
        </ion-item>
      </ion-list>

      <ion-list inset>
        <ion-list-header><ion-label>아직 쓰지 않은 초대</ion-label></ion-list-header>
        <ion-item v-for="invitation in invitations" :key="invitation.invitationId">
          <ion-label>{{ invitation.invitedBy }} · {{ dateTime(invitation.expiresAt) }}까지</ion-label>
          <ion-button slot="end" fill="clear" size="small" :disabled="runningAction === `revoke:${invitation.invitationId}`" @click="revoke(invitation)">
            취소
          </ion-button>
        </ion-item>
        <ion-item v-if="invitations.length === 0">
          <ion-label color="medium">쓰지 않은 초대가 없습니다.</ion-label>
        </ion-item>
      </ion-list>
    </template>

    <ion-list v-if="backlog" inset>
      <ion-list-header><ion-label>지식 주입 분석</ion-label></ion-list-header>
      <ion-item>
        <ion-label>대기 {{ backlog.pending }} · 분석 중 {{ backlog.processing }} · 실패 {{ backlog.failed }}</ion-label>
      </ion-item>
      <ion-item v-for="failure in backlog.recentFailures" :key="failure.failedAt + failure.sourceName">
        <ion-label>
          <h3>{{ failure.sourceName }}</h3>
          <p>{{ dateTime(failure.failedAt) }} · 시도 {{ failure.attempts }}회 · {{ failure.lastError ?? '' }}</p>
        </ion-label>
      </ion-item>
      <ion-item v-if="backlog.recentFailures.length === 0">
        <ion-label color="medium">최근 실패한 분석이 없습니다.</ion-label>
      </ion-item>
    </ion-list>
  </page-layout>
</template>

<style scoped>
.status {
  margin: 0 20px 12px;
  color: var(--ion-color-medium);
}
.code {
  font-size: 28px;
  font-weight: 800;
  letter-spacing: .12em;
  font-variant-numeric: tabular-nums;
}
</style>
