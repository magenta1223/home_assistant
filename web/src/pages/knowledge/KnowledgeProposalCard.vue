<script setup lang="ts">
import { ref } from 'vue';
import { useMutation, useQueryClient } from '@tanstack/vue-query';
import { IonButton } from '@ionic/vue';
import ActionFailure from '../../layout/ActionFailure.vue';
import AudienceChoice from './AudienceChoice.vue';
import { isAudienceChosen, viewersOf, type Audience } from './audience';
import { failureMessage } from '../../format';
import { knowledgeProposalsQuery } from '../../queries';
import { acceptKnowledgeProposal, dismissKnowledgeProposal, type KnowledgeProposal } from '../../api/knowledge';

/** What the chat proposes to remember; it is saved only when the user chooses who may see it and presses save. */
const props = defineProps<{ proposal: KnowledgeProposal }>();

const FAILURES: Record<number, string> = {
  400: '저장하지 못했습니다. 볼 수 있는 사람이 가족인지 확인하세요.',
  503: '기록 저장을 지금 사용할 수 없습니다. 잠시 후 다시 시도하세요.',
};

const queryClient = useQueryClient();
const audience = ref<Audience>('restricted');
const allowedUserIds = ref<string[]>([]);

/** Carries out what the user decided on the proposal, then shows the proposals still waiting. */
const { mutate: decide, isPending: deciding, error: failure } = useMutation({
  mutationFn: (decision: () => Promise<void>) => decision(),
  onSuccess: () => queryClient.invalidateQueries(knowledgeProposalsQuery),
});

const save = () => decide(() => acceptKnowledgeProposal(props.proposal.id, viewersOf(audience.value, allowedUserIds.value)));
const dismiss = () => decide(() => dismissKnowledgeProposal(props.proposal.id));
</script>

<template>
  <section class="proposal" aria-label="기억 제안">
    <h2>이 내용을 기억할까요?</h2>
    <p class="content">{{ proposal.content }}</p>
    <audience-choice v-model:audience="audience" v-model:allowed-user-ids="allowedUserIds" />
    <action-failure :message="failure ? failureMessage(failure, FAILURES) : ''" />
    <div class="actions">
      <ion-button fill="clear" size="small" :disabled="deciding" @click="dismiss">저장 안 함</ion-button>
      <ion-button size="small" :disabled="deciding || !isAudienceChosen(audience, allowedUserIds)" @click="save">저장</ion-button>
    </div>
  </section>
</template>

<style scoped>
.proposal {
  padding: 14px;
  border-radius: 18px;
  background: var(--ion-item-background);
}
h2 {
  margin: 0;
  color: var(--ion-color-medium);
  font-size: 14px;
}
.content {
  margin: 6px 0 12px;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
