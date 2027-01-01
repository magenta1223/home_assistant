<script setup lang="ts">
import { IonButtons, IonContent, IonFooter, IonHeader, IonPage, IonTitle, IonToolbar } from '@ionic/vue';
import { ref } from 'vue';
import BellButton from '../notifications/BellButton.vue';
import AccountButton from './AccountButton.vue';

/**
 * A page with its title in a one-line bar on top, beside the bell and the account button. Content goes in the default
 * slot; the actions slot puts the page's own buttons before those two, and the footer slot stays below the content, such
 * as a message composer.
 */
defineProps<{ title: string }>();

/** How far from its end, in pixels, the content still counts as scrolled to the end. */
const BOTTOM_MARGIN = 40;

const content = ref<InstanceType<typeof IonContent> | null>(null);
let followsBottom = true;

/** Scrolls the content to its end, such as the newest message. */
function scrollToBottom() {
  followsBottom = true;
  content.value?.$el.scrollToBottom(300);
}

/** Scrolls the content to its start, such as when other content takes its place. */
function scrollToTop() {
  content.value?.$el.scrollToTop();
}

/** Scrolls to the end again after the content grew, unless the user has scrolled up to read. */
function followBottom() {
  if (followsBottom) scrollToBottom();
}

/**
 * Follows the bottom from now on when a scroll stopped there. An on-screen keyboard shrinks the page without scrolling
 * it, so it changes nothing here.
 */
async function noteScrollEnd(event: Event) {
  const { scrollTop, clientHeight, scrollHeight } = await (event.target as HTMLIonContentElement).getScrollElement();
  followsBottom = scrollHeight - scrollTop - clientHeight <= BOTTOM_MARGIN;
}

defineExpose({ scrollToTop, scrollToBottom, followBottom });
</script>

<template>
  <ion-page>
    <ion-header translucent>
      <ion-toolbar>
        <ion-title>{{ title }}</ion-title>
        <ion-buttons slot="end">
          <slot name="actions" />
          <bell-button />
          <account-button />
        </ion-buttons>
      </ion-toolbar>
    </ion-header>
    <ion-content ref="content" class="page-content" fullscreen scroll-events @ion-scroll-end="noteScrollEnd">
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
