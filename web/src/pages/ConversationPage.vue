<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { useQuery } from '@tanstack/vue-query';
import { IonButton, IonIcon, IonTextarea, IonToolbar, onIonViewWillEnter } from '@ionic/vue';
import { arrowUpCircle } from 'ionicons/icons';
import LoadFailure from '../layout/LoadFailure.vue';
import MarkdownText from '../layout/MarkdownText.vue';
import PageLayout from '../layout/PageLayout.vue';
import KnowledgeProposalCard from './knowledge/KnowledgeProposalCard.vue';
import { ask, prepareConversation } from '../api/chat';
import { isOutsideHousehold } from '../api/household';
import { failureMessage } from '../format';
import { knowledgeProposalsQuery } from '../queries';
import { useViewActive } from '../viewActive';

interface Message {
  speaker: 'user' | 'assistant';
  text: string;
  state?: 'pending' | 'failed';
}

const router = useRouter();
const layout = ref<InstanceType<typeof PageLayout> | null>(null);
const question = ref('');
const sending = ref(false);
const messages = ref<Message[]>([]);
const preparation = ref<'preparing' | 'ready' | 'failed'>('preparing');
const canSend = computed(() => preparation.value === 'ready' && !sending.value && question.value.trim() !== '');

/** What the chat proposed to remember, read again after every answer. */
const { data: proposals, error: proposalsError, refetch: reloadProposals } = useQuery({
  ...knowledgeProposalsQuery,
  enabled: useViewActive(),
});

watch(proposals, async () => {
  await nextTick();
  layout.value?.followBottom();
});

onIonViewWillEnter(prepare);

/**
 * Readies the conversation; questions are sent only once it is ready. A page with no messages, such as a reloaded one,
 * shows what was said in it so far. A caller in no household is sent to join one.
 */
async function prepare() {
  preparation.value = 'preparing';
  try {
    const exchanges = await prepareConversation();
    if (messages.value.length === 0) {
      messages.value = exchanges.flatMap(({ question, answer }): Message[] => [
        { speaker: 'user', text: question },
        { speaker: 'assistant', text: answer },
      ]);
      await showNewest();
    }
    preparation.value = 'ready';
  } catch (error) {
    preparation.value = 'failed';
    if (isOutsideHousehold(error)) router.replace('/family');
  }
}

/**
 * Sends the question and shows the answer, or why there is none, in place of a waiting bubble. A caller in no household
 * is sent to join one.
 */
async function send() {
  const text = question.value.trim();
  if (!canSend.value) return;
  question.value = '';
  messages.value.push({ speaker: 'user', text });
  const answer = messages.value[messages.value.push({ speaker: 'assistant', text: '기억을 찾는 중…', state: 'pending' }) - 1];
  sending.value = true;
  await showNewest();
  try {
    answer.text = await ask(text);
    answer.state = undefined;
  } catch (error) {
    answer.text = failureMessage(error, FAILURES);
    answer.state = 'failed';
    if (isOutsideHousehold(error)) router.replace('/family');
  } finally {
    sending.value = false;
    reloadProposals();
    await nextTick();
    layout.value?.followBottom();
  }
}

const FAILURES: Record<number, string> = {
  400: '질문 형식이 올바르지 않습니다.',
  409: '같은 요청을 처리 중입니다. 잠시 후 다시 질문하세요.',
  503: '대화 서비스를 지금 사용할 수 없습니다. 잠시 후 다시 시도하세요.',
};

/**
 * Enter sends; Shift+Enter, or Enter while composing Korean, adds a line. A touch keyboard has no Shift+Enter, so there
 * Enter adds a line and the button sends.
 */
function sendOnEnter(event: KeyboardEvent) {
  if (event.key !== 'Enter' || event.shiftKey || event.isComposing || matchMedia('(pointer: coarse)').matches) return;
  event.preventDefault();
  send();
}

async function showNewest() {
  await nextTick();
  layout.value?.scrollToBottom();
}
</script>

<template>
  <page-layout ref="layout" title="대화">
    <div class="messages" role="log" aria-live="polite">
      <div class="message assistant">
        <div class="bubble">기억에 관해 궁금한 내용을 물어보세요. 마지막 대화 후 10분 동안 문맥이 이어집니다.</div>
      </div>
      <div v-for="(message, index) in messages" :key="index" class="message" :class="[message.speaker, message.state]">
        <div class="bubble">
          <markdown-text v-if="message.speaker === 'assistant' && !message.state" :text="message.text" />
          <template v-else>{{ message.text }}</template>
        </div>
      </div>
      <knowledge-proposal-card v-for="proposal in proposals" :key="proposal.id" :proposal="proposal" />
      <load-failure v-if="proposalsError" :message="failureMessage(proposalsError)" @retry="reloadProposals" />
    </div>
    <template #footer>
      <ion-toolbar class="composer">
        <div v-if="preparation === 'failed'" class="preparation-failed" role="alert">
          대화를 준비하지 못했습니다.
          <ion-button size="small" fill="clear" @click="prepare">다시 시도</ion-button>
        </div>
        <form @submit.prevent="send">
          <ion-textarea
            v-model="question"
            aria-label="질문"
            placeholder="기억에 관해 물어보세요"
            :maxlength="10000"
            :rows="1"
            auto-grow
            @keydown="sendOnEnter"
          />
          <ion-button type="submit" fill="clear" aria-label="전송" :disabled="!canSend">
            <ion-icon slot="icon-only" :icon="arrowUpCircle" />
          </ion-button>
        </form>
      </ion-toolbar>
    </template>
  </page-layout>
</template>

<style scoped>
.messages {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 0 16px 16px;
}
.message { display: flex; }
.message.user { justify-content: flex-end; }
.bubble {
  max-width: 80%;
  padding: 9px 14px;
  border-radius: 18px;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.4;
  animation: appear .2s ease-out;
}
.assistant .bubble { background: var(--ion-item-background); }
.user .bubble { background: var(--ion-color-primary); color: var(--ion-color-primary-contrast); }
.pending .bubble { color: var(--ion-color-medium); }
.failed .bubble { color: var(--ion-color-danger); }
.composer {
  --background: transparent;
  --border-width: 0;
  padding: 8px 12px;
}
.preparation-failed {
  display: flex;
  align-items: center;
  justify-content: center;
  padding-bottom: 6px;
  color: var(--ion-color-danger);
  font-size: 14px;
}
.composer form {
  display: flex;
  align-items: flex-end;
  padding: 2px 2px 2px 16px;
  border-radius: 22px;
  background: var(--ion-item-background);
  box-shadow: 0 1px 4px rgba(0, 0, 0, .08);
}
.composer ion-textarea {
  --padding-top: 9px;
  --padding-bottom: 9px;
  max-height: 140px;
  min-height: 0;
}
.composer ion-button {
  --padding-start: 4px;
  --padding-end: 4px;
  height: 40px;
  margin: 0;
}
.composer ion-icon { font-size: 32px; }
@keyframes appear {
  from { opacity: 0; transform: translateY(6px); }
  to { opacity: 1; transform: none; }
}
</style>
