<script setup lang="ts">
import { ref } from 'vue';
import {
  IonButton, IonButtons, IonContent, IonFooter, IonHeader, IonIcon, IonInput, IonItem, IonList, IonModal, IonNote, IonTitle, IonToolbar,
} from '@ionic/vue';
import { downloadOutline } from 'ionicons/icons';
import { exporterAppLink } from '../../exporterApp';

// The intent filter of the Banksalad export in tools/kakao-android-exporter; its names are repeated there.
const BANKSALAD_EXPORT_SCHEME = 'homesecondbrain-banksalad-export';
const MAIL_ADDRESS_PARAMETER = 'mail';
const FILE_PASSWORD_PARAMETER = 'password';

const LAST_MAIL_ADDRESS_KEY = 'banksalad-import-mail-address';
const LAST_FILE_PASSWORD_KEY = 'banksalad-import-file-password';

/** The sheet that asks where Banksalad mails its export and how it locks the file, then opens the phone's exporter app. */
defineProps<{ open: boolean }>();
const emit = defineEmits<{ close: [] }>();

const modal = ref<InstanceType<typeof IonModal> | null>(null);
/** The address that receives Banksalad's export, kept on this device for the next time. */
const mailAddress = ref(localStorage.getItem(LAST_MAIL_ADDRESS_KEY) ?? '');
/** The four digits Banksalad locks the exported file with, kept on this device for the next time. */
const filePassword = ref(localStorage.getItem(LAST_FILE_PASSWORD_KEY) ?? '');

/** Opens the phone's exporter app, which has Banksalad mail its export, locked with the password, to the address. */
function importNow() {
  localStorage.setItem(LAST_MAIL_ADDRESS_KEY, mailAddress.value);
  localStorage.setItem(LAST_FILE_PASSWORD_KEY, filePassword.value);
  location.assign(exporterAppLink(
    BANKSALAD_EXPORT_SCHEME,
    { [MAIL_ADDRESS_PARAMETER]: mailAddress.value, [FILE_PASSWORD_PARAMETER]: filePassword.value },
    location.origin + location.pathname,
  ));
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
        <ion-title>뱅크샐러드에서 가져오기</ion-title>
      </ion-toolbar>
    </ion-header>
    <ion-content>
      <form id="banksalad-import" @submit.prevent="importNow">
        <ion-list inset class="flush">
          <ion-item>
            <ion-input v-model="mailAddress" label="내보내기를 받을 메일 주소" label-placement="stacked" type="email" autocomplete="email" placeholder="예: name@gmail.com" required />
          </ion-item>
          <ion-item>
            <ion-input v-model="filePassword" label="받을 파일의 비밀번호 (숫자 4자리)" label-placement="stacked" type="password" inputmode="numeric" pattern="[0-9]{4}" :maxlength="4" autocomplete="off" required />
          </ion-item>
        </ion-list>
      </form>
      <ion-note>최근 1년 내역을 이 주소로 보내요. 지문은 직접 대 주세요.</ion-note>
    </ion-content>
    <ion-footer>
      <ion-toolbar class="cta">
        <ion-button type="submit" form="banksalad-import" expand="block">
          <ion-icon slot="start" :icon="downloadOutline" />
          가져오기
        </ion-button>
      </ion-toolbar>
    </ion-footer>
  </ion-modal>
</template>

<style scoped>
/* The same side margin as the KakaoTalk sheet; the app loads no Ionic padding utilities. */
ion-content { --padding-top: 16px; --padding-start: 20px; --padding-end: 20px; --padding-bottom: 24px; }
/* Outranks Ionic's .list-ios.list-inset margin, which the built app loads after this component's styles. */
ion-list.flush { margin-inline: 0; }
.cta { padding: 4px 12px; }
</style>
