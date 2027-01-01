/** How much shorter than the full screen the visible screen must be to hold an on-screen keyboard; Ionic uses the same. */
const KEYBOARD_MIN_HEIGHT = 150;

/**
 * Lays the app out around an on-screen keyboard from now on. While one is up, the root element has the `keyboard-open`
 * class, so the tab bar can step aside, and the field being written in is kept in view. `--keyboard-overlap` is how much
 * of the page's bottom the keyboard covers, which theme.css keeps free in a sheet.
 *
 * A keyboard is up when the visible screen is well short of the tallest it has been at this width. It covers nothing
 * where the browser shrinks the page for it (`interactive-widget` in index.html), as Chrome and iPhones since iOS 27.3
 * do; an older iPhone leaves the page under the keyboard.
 */
export function makeRoomForKeyboard() {
  const viewport = window.visualViewport;
  if (!viewport) return;
  let fullScreen = { width: viewport.width, height: viewport.height };
  const isKeyboardOpen = () => fullScreen.height - viewport.height > KEYBOARD_MIN_HEIGHT;
  const mark = () => {
    if (viewport.width !== fullScreen.width || viewport.height > fullScreen.height) {
      fullScreen = { width: viewport.width, height: viewport.height };
    }
    markKeyboard(isKeyboardOpen(), Math.max(0, window.innerHeight - viewport.offsetTop - viewport.height));
  };
  viewport.addEventListener('scroll', mark);
  viewport.addEventListener('resize', () => {
    mark();
    if (isKeyboardOpen()) showFocusedField();
  });
}

function markKeyboard(isOpen: boolean, overlap: number) {
  const { classList, style } = document.documentElement;
  classList.toggle('keyboard-open', isOpen);
  style.setProperty('--keyboard-overlap', `${overlap}px`);
}

function showFocusedField() {
  document.activeElement?.scrollIntoView({ block: 'nearest' });
}
