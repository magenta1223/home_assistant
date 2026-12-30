<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useMutation, useQueryClient } from '@tanstack/vue-query';
import {
  IonButton, IonButtons, IonContent, IonHeader, IonItem, IonLabel, IonList, IonModal, IonNote, IonTitle, IonToolbar,
} from '@ionic/vue';
import { deleteEvent, excludeOccurrence, updateEvent, type CalendarEvent } from '../../api/calendar';
import type { HouseholdMember } from '../../api/household';
import { dateOf } from '../../days';
import { failureMessage } from '../../format';
import { confirmDestructive, confirmDiscard, notify } from '../../prompts';
import { CALENDAR_EVENTS_KEY } from '../../queries';
import AccessFields from '../schedule/AccessFields.vue';
import TitleField from '../schedule/TitleField.vue';
import EventDetailFields from './EventDetailFields.vue';
import EventTimeFields from './EventTimeFields.vue';
import { detailsOf, emptyEventForm, formOf, isEventSaveable, MISPLACED_PARTICIPANT, type EventForm } from './eventForm';

/** An event opened from its occurrence that starts on [day]. */
export interface OpenedEvent {
  event: CalendarEvent;
  day: string;
}

/**
 * The detail sheet of the [opened] event, closed while that is null. It changes or deletes the event with all its
 * occurrences, or leaves out only the one it was opened from, and then emits close.
 */
const props = defineProps<{ opened: OpenedEvent | null; members: HouseholdMember[] }>();
const emit = defineEmits<{ close: [] }>();

const queryClient = useQueryClient();
const modal = ref<InstanceType<typeof IonModal> | null>(null);
const form = ref<EventForm>(emptyEventForm(''));

watch(() => props.opened, (opened) => {
  if (opened) form.value = formOf(opened.event);
});

const repeats = computed(() => props.opened?.event.details.recurrence !== undefined);
const openedDay = computed(() => props.opened &&
  dateOf(props.opened.day).toLocaleDateString('ko-KR', { month: 'long', day: 'numeric', weekday: 'short' }));

const CHANGED_MEANWHILE = '다른 사람이 먼저 고쳤습니다. 다시 열어 확인하세요.';

const { mutate: save, isPending: saving } = useMutation({
  mutationFn: () => updateEvent(props.opened!.event, detailsOf(form.value)),
  onSuccess: () => finish('저장했습니다.'),
  onError: (failure) => tellFailure(failure, {
    400: `${MISPLACED_PARTICIPANT} 남는 회차도 하나는 있어야 합니다.`,
    403: '공개 범위는 만든 사람이나 관리자만 바꿀 수 있습니다.',
    404: '이 일정을 볼 수 없습니다.',
    412: CHANGED_MEANWHILE,
  }),
});

const { mutate: exclude, isPending: excluding } = useMutation({
  mutationFn: () => excludeOccurrence(props.opened!.event, props.opened!.day),
  onSuccess: () => finish('이번 일정만 삭제했습니다.'),
  onError: (failure) => tellFailure(failure, {
    400: '이날 회차가 이미 없거나, 하나 남은 회차입니다. 달력에서 확인하세요.',
    404: '이 일정을 볼 수 없습니다.',
    412: CHANGED_MEANWHILE,
  }),
});

const { mutate: remove, isPending: removing } = useMutation({
  mutationFn: () => deleteEvent(props.opened!.event),
  onSuccess: () => finish('삭제했습니다.'),
  onError: (failure) => tellFailure(failure, { 403: '만든 사람이나 관리자만 삭제할 수 있습니다.' }),
});

const busy = computed(() => saving.value || excluding.value || removing.value);

/** Closes the sheet once the calendar shows the change, so that opening the event again does not open what it was. */
async function finish(message: string) {
  await reloadEvents();
  notify(message, 'success');
  emit('close');
}

function tellFailure(failure: Error, messages: Record<number, string>) {
  notify(failureMessage(failure, messages), 'danger');
  reloadEvents();
}

function reloadEvents(): Promise<void> {
  return queryClient.invalidateQueries({ queryKey: CALENDAR_EVENTS_KEY });
}

function isEdited(): boolean {
  return JSON.stringify(form.value) !== JSON.stringify(formOf(props.opened!.event));
}

async function confirmExclusion() {
  const loss = isEdited() ? '고친 내용은 저장되지 않고, ' : '';
  if (await confirmDestructive(`${openedDay.value} 일정만 삭제할까요? ${loss}되돌릴 수 없습니다.`, '삭제')) exclude();
}

async function confirmRemoval() {
  const question = repeats.value ? '반복하는 일정을 지난 것까지 모두 삭제할까요?' : '이 일정을 삭제할까요?';
  if (await confirmDestructive(question, '삭제')) remove();
}

/**
 * The user closing the sheet is refused while a change is being saved, and asked first when there are unsaved edits; the
 * page closing it has no role.
 */
async function canDismiss(_: unknown, role?: string): Promise<boolean> {
  return role === undefined || (!busy.value && (!isEdited() || await confirmDiscard()));
}
</script>

<template>
  <ion-modal ref="modal" :is-open="opened !== null" :can-dismiss="canDismiss" @did-dismiss="emit('close')">
    <ion-header>
      <ion-toolbar>
        <ion-buttons slot="start">
          <ion-button @click="modal?.$el.dismiss(undefined, 'cancel')">닫기</ion-button>
        </ion-buttons>
        <ion-title>일정</ion-title>
        <ion-buttons slot="end">
          <ion-button strong :disabled="!isEventSaveable(form) || busy" @click="save()">저장</ion-button>
        </ion-buttons>
      </ion-toolbar>
    </ion-header>
    <ion-content>
      <ion-note v-if="repeats" class="hint">
        반복 일정입니다. 고치면 지난 회차까지 모두 바뀌고, 시작과 종료는 첫 회차의 것입니다.
      </ion-note>
      <ion-list inset>
        <ion-item>
          <title-field v-model="form.title" label="제목 (필수)" label-placement="stacked" />
        </ion-item>
        <event-time-fields v-model="form" />
      </ion-list>
      <ion-list inset>
        <event-detail-fields v-model="form" :members="members" />
      </ion-list>
      <access-fields v-model:visibility="form.visibility" v-model:allowed-user-ids="form.allowedUserIds" :members="members" />
      <ion-list inset>
        <ion-item v-if="repeats" button :detail="false" :disabled="busy" @click="confirmExclusion">
          <ion-label color="danger">이번만 삭제 · {{ openedDay }}</ion-label>
        </ion-item>
        <ion-item button :detail="false" :disabled="busy" @click="confirmRemoval">
          <ion-label color="danger">{{ repeats ? '전체 삭제' : '삭제' }}</ion-label>
        </ion-item>
      </ion-list>
    </ion-content>
  </ion-modal>
</template>

<style scoped>
.hint { display: block; margin: 16px 20px 0; font-size: 13px; }
</style>
