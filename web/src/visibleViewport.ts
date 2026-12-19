/**
 * Keeps the app the size and place of the part of the screen the user can see, given as `--visible-height` and
 * `--visible-top`. An on-screen keyboard then shrinks the app, so the message composer sits on the keyboard and the
 * title stays in view; iOS Safari would otherwise pan the whole page up to show the focused field.
 */
export function fitAppToVisibleViewport(viewport: VisualViewport | null = window.visualViewport) {
  if (!viewport) return;
  const root = document.documentElement.style;
  const fit = () => {
    root.setProperty('--visible-height', `${viewport.height}px`);
    root.setProperty('--visible-top', `${viewport.offsetTop}px`);
  };
  viewport.addEventListener('resize', fit);
  viewport.addEventListener('scroll', fit);
  fit();
}
