// The intent filter of ExportLinkActivity in tools/kakao-android-exporter; the names are repeated there.
const EXPORTER_PACKAGE = 'app.homesecondbrain.kakaoexporter';
const EXPORTER_SCHEME = 'homesecondbrain-kakao-export';
const EXPORTER_HOST = 'start';

/**
 * The link that has the phone's KakaoTalk exporter app export its chosen chat and save it here, or null off Android, where
 * the app cannot run. The app takes nothing from the link. A phone without the app stays on [returnUrl] instead of being
 * sent to the Play Store.
 */
export function kakaoExporterLink(returnUrl: string): string | null {
  if (!navigator.userAgent.includes('Android')) return null;
  return `intent://${EXPORTER_HOST}#Intent;scheme=${EXPORTER_SCHEME};package=${EXPORTER_PACKAGE};`
    + `S.browser_fallback_url=${encodeURIComponent(returnUrl)};end`;
}
