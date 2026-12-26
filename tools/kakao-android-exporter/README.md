# kakao-android-exporter

Android 카카오톡의 "대화 내용 내보내기"를 접근성 서비스로 대신 눌러, 채팅방 하나의 텍스트 내보내기가
이 앱의 공유 대상까지 오는지 확인하는 시험 앱이다. 받은 내용은 줄 수와 첫 줄만 화면과 앱 전용 로그에 남기고,
나머지는 저장하지 않으며 서버로 보내지 않는다. 서버 빌드(루트 `settings.gradle.kts`)에 포함되지 않는 별도 Gradle 프로젝트다.

## 빌드

Android SDK(platform 37)와 JDK 21이 필요하다. `local.properties`에 `sdk.dir`을 적는다.

```powershell
.\gradlew.bat assembleDebug
```

APK는 `app/build/outputs/apk/debug/app-debug.apk`.

## 사용

1. APK를 폰에 설치한다.
2. Android 13 이상에서 직접 설치한 앱은 접근성 권한이 막혀 있다. 설정 > 애플리케이션 > 카카오 내보내기 시험 >
   오른쪽 위 메뉴 > "제한된 설정 허용"을 먼저 누른다.
3. 앱에서 "접근성 설정 열기"로 서비스를 켠다.
4. 채팅방 이름을 입력하고 "내보내기 시험"을 누른다.
5. 앱으로 돌아오면 로그에 단계별 결과가 남는다. 단계가 멈추면 그 단계와 화면의 노드 트리가 함께 남는다.

카카오톡 화면 문구는 실제 기기에서 확인하지 않았다. 멈춘 단계의 노드 트리를 보고
`KakaoLabels.kt`의 문구만 고친다.
