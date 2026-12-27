<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useQuery } from '@tanstack/vue-query';
import {
  IonButton, IonButtons, IonContent, IonFooter, IonHeader, IonIcon, IonInput, IonItem, IonLabel, IonList, IonListHeader,
  IonModal, IonTitle, IonToolbar,
} from '@ionic/vue';
import { downloadOutline } from 'ionicons/icons';
import { membersQuery } from '../../queries';
import AudienceChoice from './AudienceChoice.vue';
import { isAudienceChosen, type Audience } from './audience';
import { kakaoExporterLink } from './kakaoExporterLink';
import { awaitKakaoImport, lastKakaoImportRequest } from './kakaoImportRequest';

/**
 * The sheet that asks which KakaoTalk room to import and who may see it, then opens the phone's exporter app on that room.
 * It opens with the last room and the last ticked members who are still in the household; the record is never
 * household-visible unless the user picks it on this sheet. The request is remembered, so the export the app shares back is saved for these viewers.
 */
const props = defineProps<{ open: boolean }>();
const emit = defineEmits<{ close: [] }>();

const modal = ref<InstanceType<typeof IonModal> | null>(null);
const roomName = ref('');
const audience = ref<Audience>('restricted');
const allowedUserIds = ref<string[]>([]);
const { data: members } = useQuery(membersQuery);

// Filled once the sheet is open and the members are known, so a viewer who left the household is dropped.
watch(() => props.open && members.value !== undefined, (ready) => {
  if (ready) fillFromLastRequest();
});

const complete = computed(() => roomName.value.trim() !== '' && isAudienceChosen(audience.value, allowedUserIds.value));

function fillFromLastRequest() {
  const last = lastKakaoImportRequest();
  const memberIds = new Set((members.value ?? []).map((member) => member.userId));
  roomName.value = last?.roomName ?? '';
  audience.value = 'restricted';
  allowedUserIds.value = (last?.allowedUserIds ?? []).filter((userId) => memberIds.has(userId));
}

function importNow() {
  const request = { roomName: roomName.value.trim(), audience: audience.value, allowedUserIds: allowedUserIds.value };
  awaitKakaoImport(request);
  location.assign(kakaoExporterLink(request.roomName, location.origin + location.pathname));
  modal.value?.$el.dismiss();
}
</script>

<template>
  <ion-modal ref="modal" :is-open="open" @did-dismiss="emit('close')">
    <ion-header>
      <ion-toolbar>
        <ion-buttons slot="start">
          <ion-button @click="modal?.$el.dismiss()">닫기</ion-button>
        </ion-buttons>
        <ion-title>카카오톡에서 가져오기</ion-title>
      </ion-toolbar>
    </ion-header>
    <ion-content>
      <ion-list inset class="flush">
        <ion-item class="room">
          <ion-input
            v-model="roomName"
            label="채팅방 이름"
            label-placement="stacked"
            placeholder="예: 가족방"
            :maxlength="200"
            helper-text="카카오톡 목록에 보이는 이름 그대로 적어 주세요. 나와의 채팅은 이렇게 보여요: 나, 홍길동"
          />
        </ion-item>
      </ion-list>
      <ion-list-header class="audience-header"><ion-label>누가 볼 수 있나요?</ion-label></ion-list-header>
      <audience-choice v-model:audience="audience" v-model:allowed-user-ids="allowedUserIds" />
    </ion-content>
    <ion-footer>
      <ion-toolbar class="cta">
        <ion-button expand="block" :disabled="!complete" @click="importNow">
          <ion-icon slot="start" :icon="downloadOutline" />
          가져오기
        </ion-button>
      </ion-toolbar>
    </ion-footer>
  </ion-modal>
</template>

<style scoped>
/* The same side margin as the Banksalad sheet; the app loads no Ionic padding utilities. */
ion-content { --padding-top: 16px; --padding-start: 20px; --padding-end: 20px; --padding-bottom: 24px; }
/* Outranks Ionic's .list-ios.list-inset margin, which the built app loads after this component's styles. */
ion-list.flush { margin-inline: 0; }
.room { --inner-padding-bottom: 10px; }
.audience-header { padding-inline: 0; }
.cta { padding: 4px 12px; }
</style>
