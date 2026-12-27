import { exporterAppLink } from '../../exporterApp';

// The intent filter of ExportLinkActivity in tools/kakao-android-exporter; both names are repeated there.
const KAKAO_EXPORT_SCHEME = 'homesecondbrain-kakao-export';
const ROOM_NAME_PARAMETER = 'room';

/**
 * The link that has the phone's exporter app export the KakaoTalk room named [roomName] and share it here. The app takes
 * nothing else from the link. A phone without the app stays on [returnUrl].
 */
export function kakaoExporterLink(roomName: string, returnUrl: string): string {
  return exporterAppLink(KAKAO_EXPORT_SCHEME, { [ROOM_NAME_PARAMETER]: roomName }, returnUrl);
}
