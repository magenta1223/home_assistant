<script setup lang="ts">
import { IonButtons, IonContent, IonFooter, IonHeader, IonPage, IonTitle, IonToolbar } from '@ionic/vue';
import { ref } from 'vue';
import AccountButton from './AccountButton.vue';

/**
 * A page with a large title that shrinks into the bar on top as the content scrolls, and the account button. Content goes
 * in the default slot; the actions slot puts the page's own buttons before the account button, and the footer slot stays
 * below the content, such as a message composer.
 */
defineProps<{ title: string }>();

const content = ref<InstanceType<typeof IonContent> | null>(null);

/** Scrolls the content to its end, such as the newest message. */
function scrollToBottom() {
  content.value?.$el.scrollToBottom(300);
}

defineExpose({ scrollToBottom });
</script>

<template>
  <ion-page>
    <ion-header translucent>
      <ion-toolbar>
        <ion-title>{{ title }}</ion-title>
        <ion-buttons slot="end">
          <slot name="actions" />
          <account-button />
        </ion-buttons>
      </ion-toolbar>
    </ion-header>
    <ion-content ref="content" fullscreen>
      <ion-header collapse="condense">
        <ion-toolbar>
          <ion-title size="large">{{ title }}</ion-title>
        </ion-toolbar>
      </ion-header>
      <slot />
    </ion-content>
    <ion-footer v-if="$slots.footer" class="ion-no-border">
      <slot name="footer" />
    </ion-footer>
  </ion-page>
</template>
