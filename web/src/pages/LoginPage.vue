<script setup lang="ts">
import { ref } from 'vue';
import { useMutation } from '@tanstack/vue-query';
import { IonButton, IonContent, IonHeader, IonInput, IonItem, IonList, IonNote, IonPage, IonTitle, IonToolbar } from '@ionic/vue';
import PageStatus from '../layout/PageStatus.vue';
import { login, signUp } from '../api/auth';
import { failureMessage } from '../format';

const name = ref('');
const password = ref('');

const FAILURES: Record<number, string> = {
  400: '이름을 넣고, 비밀번호는 8자 이상으로 정하세요.',
  401: '이름 또는 비밀번호가 올바르지 않습니다.',
  409: '이미 쓰고 있는 이름입니다.',
};

/** Logs in or signs up with the name and password, then starts the app over, which opens the page that asked for login. */
const { mutate: enter, isPending: submitting, error } = useMutation({
  mutationFn: (submit: typeof login) => submit(name.value, password.value),
  onSuccess: () => window.location.reload(),
});
</script>

<template>
  <ion-page>
    <ion-header translucent>
      <ion-toolbar>
        <ion-title>로그인</ion-title>
      </ion-toolbar>
    </ion-header>
    <ion-content fullscreen>
      <ion-header collapse="condense">
        <ion-toolbar>
          <ion-title size="large">Home Second Brain</ion-title>
        </ion-toolbar>
      </ion-header>
      <form @submit.prevent="enter(login)">
        <ion-list inset>
          <ion-item>
            <ion-input v-model="name" label="이름" label-placement="stacked" autocomplete="username" :maxlength="50" />
          </ion-item>
          <ion-item>
            <ion-input v-model="password" label="비밀번호" label-placement="stacked" type="password" autocomplete="current-password" />
          </ion-item>
        </ion-list>
        <ion-note class="hint">처음이면 이름과 8자 이상의 비밀번호로 가입하세요. 이 기기에 한 번 로그인하면 이후에는 자동으로 연결됩니다.</ion-note>
        <page-status tone="error" :message="error ? failureMessage(error, FAILURES) : ''" />
        <div class="actions">
          <ion-button type="submit" expand="block" :disabled="submitting">로그인</ion-button>
          <ion-button fill="clear" expand="block" :disabled="submitting" @click="enter(signUp)">가입</ion-button>
        </div>
      </form>
    </ion-content>
  </ion-page>
</template>

<style scoped>
.hint {
  display: block;
  margin: 0 20px 16px;
  font-size: 13px;
}
.actions {
  margin: 0 16px;
}
</style>
