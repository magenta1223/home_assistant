<script setup lang="ts">
import { computed, nextTick, ref } from 'vue';
import { IonItem, IonTextarea } from '@ionic/vue';
import MarkdownText from '../../layout/MarkdownText.vue';

/**
 * The row for a longer text in Markdown, such as a todo's description. It shows the text with its formatting until
 * the user taps it, and the Markdown itself while they write it. An empty one is ready to be written.
 */
defineProps<{ label: string }>();
const text = defineModel<string>({ required: true });

const field = ref<InstanceType<typeof IonTextarea> | null>(null);
const writing = ref(false);
const showsFormatted = computed(() => !writing.value && text.value.trim() !== '');

/** Opens the text to be written on from its end. */
async function write() {
  writing.value = true;
  await nextTick();
  const area: HTMLTextAreaElement = await field.value!.$el.getInputElement();
  area.focus();
  area.setSelectionRange(area.value.length, area.value.length);
}

/** Opens the text the user taps, unless they tap a link in it, which opens the link. */
function writeUnlessLink({ target }: MouseEvent) {
  if (!(target as Element).closest('a')) write();
}

/**
 * Keeps the focus where it is until the tap itself moves it to the field. Pressing the label, the space around the field or
 * the formatted text would take it off another field first, and the on-screen keyboard would close and open again.
 */
function keepKeyboard(event: MouseEvent) {
  if (!(event.target instanceof HTMLTextAreaElement)) event.preventDefault();
}

/** Ends writing once the user moves on to something else in the app; the field keeps the focus while they are in another app. */
function finishWriting({ target }: FocusEvent) {
  writing.value = document.activeElement === target;
}
</script>

<template>
  <ion-item @mousedown="keepKeyboard">
    <div v-show="showsFormatted" class="formatted" tabindex="0" @click="writeUnlessLink" @keydown.enter.self.prevent="write">
      <div class="label">{{ label }}</div>
      <markdown-text :text="text" />
    </div>
    <!-- Hidden rather than removed, so that it can take the focus, and open the keyboard, as soon as it shows. -->
    <ion-textarea
      v-show="!showsFormatted"
      ref="field"
      v-model="text"
      :label="label"
      label-placement="stacked"
      :maxlength="4000"
      auto-grow
      @focusin="writing = true"
      @focusout="finishWriting"
    />
  </ion-item>
</template>

<style scoped>
.formatted {
  width: 100%;
  min-width: 0;
  padding: 10px 0 12px;
  cursor: text;
  overflow-wrap: anywhere;
  line-height: 1.4;
}
.label {
  margin-bottom: 4px;
  font-size: 12px;
}
</style>
