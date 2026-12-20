/** How much shorter than the full screen the visible screen must be to hold an on-screen keyboard; Ionic uses the same. */
const KEYBOARD_MIN_HEIGHT = 150;

/**
 * Marks the root element with the `keyboard-open` class while an on-screen keyboard is up, so the tab bar can step
 * aside. The browser itself shrinks the page for the keyboard (`interactive-widget=resizes-content` in index.html); a
 * keyboard is up when the visible screen is well short of the tallest it has been at this width.
 */
export function markOnScreenKeyboard(viewport: VisualViewport | null = window.visualViewport) {
  if (!viewport) return;
  let fullScreen = { width: viewport.width, height: viewport.height };
  const mark = () => {
    if (viewport.width !== fullScreen.width || viewport.height > fullScreen.height) {
      fullScreen = { width: viewport.width, height: viewport.height };
    }
    document.documentElement.classList.toggle('keyboard-open', fullScreen.height - viewport.height > KEYBOARD_MIN_HEIGHT);
  };
  viewport.addEventListener('resize', mark);
  mark();
}
