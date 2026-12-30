<script setup lang="ts">
import { computed } from 'vue';
import MarkdownIt from 'markdown-it';
import cjkFriendly from 'markdown-it-cjk-friendly';

/** Text written in Markdown, shown with its formatting. HTML in the text is shown as text and never run. */
const props = defineProps<{ text: string }>();

// CommonMark leaves the ** of **이름(별명)**은 as they are; the CJK-friendly rules make such text bold.
const markdown = new MarkdownIt({ breaks: true, linkify: true }).use(cjkFriendly);
// An image would load from any address the text names, and so tell that address whatever its URL carries.
markdown.disable('image');
// A link opens beside the app instead of replacing it.
markdown.renderer.rules.link_open = (tokens, index, options, _env, renderer) => {
  tokens[index].attrSet('target', '_blank');
  tokens[index].attrSet('rel', 'noopener noreferrer');
  return renderer.renderToken(tokens, index, options);
};

const html = computed(() => markdown.render(props.text));
</script>

<template>
  <div class="markdown" v-html="html" />
</template>

<style scoped>
.markdown {
  --markdown-fill: color-mix(in srgb, currentColor 10%, transparent);
  white-space: normal;
}
.markdown :deep(> *) { margin: 0 0 8px; }
.markdown :deep(> :last-child) { margin-bottom: 0; }
.markdown :deep(:is(h1, h2, h3, h4, h5, h6)) {
  font-size: 17px;
  font-weight: 600;
}
.markdown :deep(:is(ul, ol)) { padding-left: 22px; }
.markdown :deep(li > :is(p, ul, ol, blockquote)) { margin: 0; }
.markdown :deep(li + li) { margin-top: 4px; }
.markdown :deep(a) { color: var(--ion-color-primary); }
.markdown :deep(blockquote) {
  padding-left: 10px;
  border-left: 3px solid var(--ion-color-medium);
  color: var(--ion-color-medium);
}
.markdown :deep(blockquote > *) { margin: 0; }
.markdown :deep(:is(li, blockquote) > p + p) { margin-top: 8px; }
.markdown :deep(hr) {
  height: 1px;
  background: var(--ion-color-medium);
  opacity: .3;
}
.markdown :deep(code) {
  padding: 1px 5px;
  border-radius: 5px;
  background: var(--markdown-fill);
  font-size: .9em;
}
.markdown :deep(pre) {
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--markdown-fill);
  overflow-x: auto;
}
.markdown :deep(pre code) {
  padding: 0;
  background: none;
}
/* Cells break between words only, and a table still wider than the bubble scrolls inside it. */
.markdown :deep(table) {
  display: block;
  overflow-x: auto;
  border-collapse: collapse;
  font-size: 15px;
}
.markdown :deep(:is(th, td)) {
  padding: 6px 10px;
  border-bottom: 1px solid var(--markdown-fill);
  text-align: start;
  overflow-wrap: normal;
  word-break: keep-all;
}
</style>
