<script setup lang="ts">
import { computed, ref } from 'vue';
import { queryOptions, useMutation, useQuery, useQueryClient, type QueryKey } from '@tanstack/vue-query';
import { IonButton, IonItem, IonLabel, IonList, IonListHeader } from '@ionic/vue';
import ListSkeleton from '../layout/ListSkeleton.vue';
import LoadFailure from '../layout/LoadFailure.vue';
import PageLayout from '../layout/PageLayout.vue';
import { dateTime, failureMessage } from '../format';
import { confirmDestructive, notify } from '../prompts';
import { membersQuery, sessionQuery } from '../queries';
import { useViewActive } from '../viewActive';
import { findImportBacklog } from '../api/importBacklog';
import {
  changeMemberRole,
  createInvitation,
  listUnusedInvitations,
  removeMember,
  revokeInvitation,
  type CreatedInvitation,
  type HouseholdMember,
  type UnusedInvitation,
} from '../api/household';

const invitationsQuery = queryOptions({ queryKey: ['invitations'], queryFn: ({ signal }) => listUnusedInvitations(signal) });
const backlogQuery = queryOptions({ queryKey: ['importBacklog'], queryFn: ({ signal }) => findImportBacklog(signal) });

const queryClient = useQueryClient();
const active = useViewActive();
const { data: session } = useQuery({ ...sessionQuery, enabled: active });
const managing = computed(() => active.value && session.value?.canManageMembers === true);
const { data: members, error: membersError, refetch: reloadMembers } = useQuery({ ...membersQuery, enabled: managing });
const { data: invitations, error: invitationsError, refetch: reloadInvitations } = useQuery({ ...invitationsQuery, enabled: managing });
const { data: backlog, error: backlogError, refetch: reloadBacklog } = useQuery({ ...backlogQuery, enabled: managing });
const createdInvitation = ref<CreatedInvitation | null>(null);

/** One button's action: what to ask before it, if anything, what it does, what it changes, and how its failure reads. */
interface HouseholdAction {
  confirmation?: { question: string; action: string };
  act: () => Promise<unknown>;
  changes: QueryKey[];
  failure: (error: unknown) => string;
}

/** Carries out an action, then loads again what it changes; every button waits, so two changes never cross. */
const { mutate: carryOut, isPending: running } = useMutation({
  mutationFn: ({ act }: HouseholdAction) => act(),
  onError: (error, { failure }) => notify(failure(error), 'danger'),
  onSettled: (_data, _error, { changes }) => Promise.all(changes.map((queryKey) => queryClient.invalidateQueries({ queryKey }))),
});

/** Carries out an action once the user agrees to it, if it asks. */
async function run(action: HouseholdAction) {
  const { confirmation } = action;
  if (!confirmation || await confirmDestructive(confirmation.question, confirmation.action)) carryOut(action);
}

function memberFailure(error: unknown): string {
  return failureMessage(error, { 409: '가족에는 관리자가 한 명 이상 있어야 합니다.' });
}

// A user who changes their own role changes what their session may do.
const MEMBER_CHANGES = [membersQuery.queryKey, sessionQuery.queryKey];

function promote(member: HouseholdMember) {
  return run({ act: () => changeMemberRole(member.userId, 'ADMIN'), changes: MEMBER_CHANGES, failure: memberFailure });
}

function demote(member: HouseholdMember) {
  return run({
    confirmation: { question: `${member.name}님이 더는 가족을 관리하지 못하게 할까요?`, action: '구성원으로' },
    act: () => changeMemberRole(member.userId, 'MEMBER'),
    changes: MEMBER_CHANGES,
    failure: memberFailure,
  });
}

function remove(member: HouseholdMember) {
  return run({
    confirmation: { question: `${member.name}님을 가족에서 내보낼까요?`, action: '내보내기' },
    act: () => removeMember(member.userId),
    changes: MEMBER_CHANGES,
    failure: memberFailure,
  });
}

function invite() {
  return run({
    act: async () => { createdInvitation.value = await createInvitation(); },
    changes: [invitationsQuery.queryKey],
    failure: () => '초대 코드를 만들지 못했습니다.',
  });
}

function revoke(invitation: UnusedInvitation) {
  return run({
    confirmation: { question: '이 초대를 없앨까요? 받은 사람은 코드를 쓸 수 없게 됩니다.', action: '없애기' },
    act: () => revokeInvitation(invitation.invitationId),
    changes: [invitationsQuery.queryKey],
    failure: () => '초대를 취소하지 못했습니다.',
  });
}
</script>

<template>
  <page-layout title="관리">
    <p v-if="!session?.canManageMembers" class="notice">가족 관리자만 볼 수 있습니다.</p>
    <template v-else>
      <load-failure v-if="membersError" :message="failureMessage(membersError)" @retry="reloadMembers" />
      <list-skeleton v-else-if="!members" :rows="2" />
      <ion-list v-if="members" inset>
        <ion-list-header><ion-label>구성원</ion-label></ion-list-header>
        <ion-item v-for="member in members" :key="member.userId">
          <ion-label>{{ member.name }}{{ member.role === 'ADMIN' ? ' (관리자)' : '' }}</ion-label>
          <ion-button slot="end" fill="clear" size="small" :disabled="running" @click="member.role === 'ADMIN' ? demote(member) : promote(member)">
            {{ member.role === 'ADMIN' ? '구성원으로' : '관리자로' }}
          </ion-button>
          <ion-button slot="end" fill="clear" size="small" color="danger" :disabled="running" @click="remove(member)">
            내보내기
          </ion-button>
        </ion-item>
      </ion-list>

      <load-failure v-if="invitationsError" :message="failureMessage(invitationsError)" @retry="reloadInvitations" />
      <list-skeleton v-else-if="!invitations" :rows="2" />
      <template v-if="invitations">
        <ion-list inset>
          <ion-list-header><ion-label>가족 초대</ion-label></ion-list-header>
          <ion-item button :disabled="running" @click="invite">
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
            <ion-button slot="end" fill="clear" size="small" :disabled="running" @click="revoke(invitation)">
              취소
            </ion-button>
          </ion-item>
          <ion-item v-if="invitations.length === 0">
            <ion-label color="medium">쓰지 않은 초대가 없습니다.</ion-label>
          </ion-item>
        </ion-list>
      </template>

      <load-failure v-if="backlogError" :message="failureMessage(backlogError)" @retry="reloadBacklog" />
      <list-skeleton v-else-if="!backlog" :rows="2" />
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
    </template>
  </page-layout>
</template>

<style scoped>
/* A small button still takes the 44px a finger needs (Apple HIG). */
ion-item ion-button { min-width: 44px; min-height: 44px; }
.code {
  font-size: 28px;
  font-weight: 800;
  letter-spacing: .12em;
  font-variant-numeric: tabular-nums;
}
</style>
