// The intent filter of ExportLinkActivity in tools/kakao-android-exporter; the names are repeated there.
const EXPORTER_PACKAGE = 'app.homesecondbrain.kakaoexporter';
const EXPORTER_SCHEME = 'homesecondbrain-kakao-export';
const EXPORTER_HOST = 'start';
const ROOM_NAME_PARAMETER = 'room';

/** Whether this device can run the KakaoTalk exporter app, which exists for Android only. */
export function isKakaoExporterAvailable(): boolean {
  return navigator.userAgent.includes('Android');
}

/**
 * The link that has the phone's KakaoTalk exporter app export the room named [roomName] and share it here. The app takes
 * nothing else from the link. A phone without the app stays on [returnUrl] instead of being sent to the Play Store.
 */
export function kakaoExporterLink(roomName: string, returnUrl: string): string {
  return `intent://${EXPORTER_HOST}?${ROOM_NAME_PARAMETER}=${encodeURIComponent(roomName)}`
    + `#Intent;scheme=${EXPORTER_SCHEME};package=${EXPORTER_PACKAGE};S.browser_fallback_url=${encodeURIComponent(returnUrl)};end`;
}
