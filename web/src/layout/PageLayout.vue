<script setup lang="ts">
import { IonButtons, IonContent, IonFooter, IonHeader, IonPage, IonTitle, IonToolbar } from '@ionic/vue';
import { ref } from 'vue';
import AccountButton from './AccountButton.vue';

/**
 * A page with its title in a one-line bar on top, beside the account button. Content goes in the default slot; the
 * actions slot puts the page's own buttons before the account button, and the footer slot stays below the content, such
 * as a message composer.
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
    <ion-content ref="content" class="page-content" fullscreen>
      <slot />
    </ion-content>
    <ion-footer v-if="$slots.footer" class="ion-no-border">
      <slot name="footer" />
    </ion-footer>
  </ion-page>
</template>

<style scoped>
/* Every page's content starts the same distance below the bar, so a page that opens with an inset list drops its margin. */
.page-content {
  --padding-top: 16px;
}
:slotted(.list-inset:first-child) {
  margin-top: 0;
}
</style>
