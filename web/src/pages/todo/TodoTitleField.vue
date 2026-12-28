<script setup lang="ts">
import { IonTextarea } from '@ionic/vue';

/**
 * The one-line field for a todo's title. It is a text area because Chrome on Android puts a row of saved passwords, cards
 * and addresses above the keyboard for a text input, and never for a text area.
 */
const title = defineModel<string>({ required: true });

/** Enter submits the form the field is in, if any. A touch keyboard may not name the key it sends, but always the edit. */
function submitOnEnter(event: InputEvent) {
  if (event.inputType !== 'insertLineBreak') return;
  event.preventDefault();
  (event.target as HTMLTextAreaElement).form?.requestSubmit();
}

/** Turns the line breaks of pasted text into spaces, before the field reports what it holds. */
function joinLines({ target }: Event) {
  const field = target as HTMLTextAreaElement;
  if (!field.value.includes('\n')) return;
  const caret = field.selectionEnd;
  field.value = field.value.replaceAll('\n', ' ');
  field.setSelectionRange(caret, caret);
}

/** Shows a long title from its start again once the user leaves the field, as a text input does. */
function showStart({ target }: FocusEvent) {
  (target as HTMLTextAreaElement).scrollLeft = 0;
}
</script>

<template>
  <ion-textarea
    v-model="title"
    :rows="1"
    :maxlength="200"
    @beforeinput="submitOnEnter"
    @input.capture="joinLines"
    @focusout="showStart"
  />
</template>

<style scoped>
/* A long title scrolls sideways on its one line, as in a text input. */
ion-textarea :deep(textarea.native-textarea) { overflow: hidden; white-space: pre; }
/* Without a label above it, the title sits in the middle of its row, level with the button beside it. */
ion-textarea.textarea-label-placement-start { --padding-top: 13px; }
</style>
