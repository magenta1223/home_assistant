/** The VirtualKeyboard API of Chromium, which TypeScript does not know yet. */
interface VirtualKeyboard extends EventTarget {
  overlaysContent: boolean;
  readonly boundingRect: DOMRect;
}

/** How much shorter than the full screen the visible screen must be to hold an on-screen keyboard; Ionic uses the same. */
const KEYBOARD_MIN_HEIGHT = 150;

/**
 * Lays the app out around an on-screen keyboard from now on. While one is up, the root element has the `keyboard-open`
 * class, so the tab bar can step aside, and the field being written in is kept in view. `--keyboard-overlap` is how much
 * of the page's bottom the keyboard covers, which theme.css keeps free.
 */
export function makeRoomForKeyboard() {
  const keyboard = (navigator as { virtualKeyboard?: VirtualKeyboard }).virtualKeyboard;
  if (keyboard) layKeyboardOverPage(keyboard);
  else if (window.visualViewport) followVisibleScreen(window.visualViewport);
}

/**
 * Has Chrome on Android slide the keyboard over the page. By default it shrinks the page before the keyboard has risen,
 * and the black behind the page shows until the keyboard covers it.
 */
function layKeyboardOverPage(keyboard: VirtualKeyboard) {
  keyboard.overlaysContent = true;
  keyboard.addEventListener('geometrychange', () => {
    const { height } = keyboard.boundingRect;
    markKeyboard(height > 0, height);
    if (height > 0) showFocusedField();
  });
}

/**
 * Reads the keyboard from the visible screen in other browsers, where it is up when that is well short of the tallest it
 * has been at this width. An iPhone before iOS 27.3 leaves the page under the keyboard; a later one shrinks the page for
 * it (`interactive-widget` in index.html), so nothing is covered.
 */
function followVisibleScreen(viewport: VisualViewport) {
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
