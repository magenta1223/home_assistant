/**
 * Keeps the app the height of the part of the screen the user can see, given as `--visible-height`, and the page
 * scrolled to its top. An on-screen keyboard then shrinks the app, so the message composer sits on the keyboard and the
 * title stays in view. iOS pans the whole page up to show a focused field, and since the app already fits above the
 * keyboard, that pan is scrolled back.
 */
export function fitAppToVisibleViewport(viewport: VisualViewport | null = window.visualViewport) {
  if (!viewport) return;
  const fit = () => {
    document.documentElement.style.setProperty('--visible-height', `${viewport.height}px`);
    window.scrollTo(0, 0);
  };
  viewport.addEventListener('resize', fit);
  viewport.addEventListener('scroll', fit);
  fit();
}
