// The application id of tools/kakao-android-exporter.
const EXPORTER_PACKAGE = 'app.homesecondbrain.kakaoexporter';
// The host of the links the app takes, repeated in its manifest.
const EXPORTER_HOST = 'start';

/** Whether this device can run the exporter app, which exists for Android only. */
export function isExporterAppAvailable(): boolean {
  return navigator.userAgent.includes('Android');
}

/**
 * The link that has the phone's exporter app start the export registered for [scheme] with [parameters]. A phone without
 * the app stays on [returnUrl] instead of being sent to the Play Store.
 */
export function exporterAppLink(scheme: string, parameters: Record<string, string>, returnUrl: string): string {
  return `intent://${EXPORTER_HOST}?${new URLSearchParams(parameters)}#Intent;scheme=${scheme};package=${EXPORTER_PACKAGE};`
    + `S.browser_fallback_url=${encodeURIComponent(returnUrl)};end`;
}
