# kakao-android-exporter

Android 카카오톡의 "대화 내용 내보내기"를 접근성 서비스로 대신 눌러, 채팅방 하나의 텍스트 내보내기를
Home(PWA)으로 공유하는 시험 앱이다. Home은 받은 파일을 고른 채로 지식 추가 화면을 열고, 저장은 그 화면에서 사람이 한다.
Home PWA가 폰에 설치되어 있어야 한다. 서버 빌드(루트 `settings.gradle.kts`)에 포함되지 않는 별도 Gradle 프로젝트다.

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
4. 채팅 목록에 보이는 채팅방 이름을 입력하고 "내보내기 시험"을 누른다. 채팅방은 채팅 목록 첫 화면에 보여야 한다.
   나와의 채팅은 목록에서 "나, (내 이름)"으로 읽히므로 그대로 입력한다.
5. Home의 지식 추가 화면이 열리면 성공이다. 이 앱으로 돌아오면 로그에 단계별 결과가 남는다. 단계가 멈추면 그 단계와 화면의 노드 트리가 함께 남는다.

카카오톡 화면 문구는 카카오톡 26.11.1(Android 17, Galaxy Z Fold)에서 확인했다. 카카오톡이 바뀌어 단계가 멈추면
멈춘 단계의 노드 트리를 보고 `KakaoLabels.kt`의 문구만 고친다.
