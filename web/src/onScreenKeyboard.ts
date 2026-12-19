/** How much shorter than the full screen the visible screen must be to hold an on-screen keyboard; Ionic uses the same. */
const KEYBOARD_MIN_HEIGHT = 150;

/**
 * Fits the app above an on-screen keyboard: the app takes the height of the part of the screen the user can see, given
 * as `--visible-height`, and the root element has the `keyboard-open` class while a keyboard is up, so the tab bar can
 * step aside. A keyboard is up when the visible screen is well short of the tallest it has been at this width, so a
 * browser that shrinks the window along with the keyboard is read the same as one that does not. iOS pans the whole
 * page up to show a focused field; once the keyboard's height is known the app fits above it, so the pan is scrolled
 * back in the same step and the page moves once.
 */
export function fitAppAboveOnScreenKeyboard(viewport: VisualViewport | null = window.visualViewport) {
  if (!viewport) return;
  const root = document.documentElement;
  let fullScreen = { width: viewport.width, height: viewport.height };
  const fit = () => {
    if (viewport.width !== fullScreen.width || viewport.height > fullScreen.height) {
      fullScreen = { width: viewport.width, height: viewport.height };
    }
    const keyboardOpen = fullScreen.height - viewport.height > KEYBOARD_MIN_HEIGHT;
    root.style.setProperty('--visible-height', `${viewport.height}px`);
    root.classList.toggle('keyboard-open', keyboardOpen);
    if (keyboardOpen) window.scrollTo(0, 0);
  };
  viewport.addEventListener('resize', fit);
  viewport.addEventListener('scroll', fit);
  fit();
}
