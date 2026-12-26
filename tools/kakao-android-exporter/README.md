# kakao-android-exporter

Android 카카오톡의 "대화 내용 내보내기"를 접근성 서비스로 대신 눌러, 채팅방 하나의 텍스트 내보내기를
Home(PWA)으로 공유하고 Home의 지식 주입 화면에서 저장까지 누르는 시험 앱이다. Home의 버튼이 링크로 시작한다. Home에 저장한 기록은 지울 수 없다.
Home PWA가 폰에 설치되어 있어야 한다. 서버 빌드(루트 `settings.gradle.kts`)에 포함되지 않는 별도 Gradle 프로젝트다.

## 빌드

Android SDK(platform 37)와 JDK 21이 필요하다. `local.properties`에 `sdk.dir`을 적는다.

```powershell
.\gradlew.bat assembleDebug
```

APK는 `app/build/outputs/apk/debug/app-debug.apk`.

## 사용

1. APK를 폰에 설치한다. 앱 목록에는 이 앱의 화면이 없다.
2. Android 13 이상에서 직접 설치한 앱은 접근성 권한이 막혀 있다. 설정 > 애플리케이션 > 카카오 내보내기 시험 >
   오른쪽 위 메뉴 > "제한된 설정 허용"을 먼저 누른다.
3. 설정 > 접근성 > 설치된 앱 > 카카오 내보내기 시험에서 서비스를 켜고, 같은 화면의 설정으로 이 앱의 설정 화면을 연다.
4. 설정 화면에 채팅 목록에 보이는 채팅방 이름과, Home에서 이 기록을 볼 수 있는 사람(Home 가족 목록의 이름, 쉼표로 구분)을 입력하고
   알림을 허용한다. 볼 수 있는 사람이 비어 있으면 시작하지 않으며, 가족 공개로 저장하지 않는다.
   나와의 채팅은 목록에서 "나, (내 이름)"으로 읽히므로 그대로 입력한다.
5. Home 지식 주입 첫 화면의 "카카오톡에서 가져오기"를 누른다. Home 진행 화면에 "접수됨"이 보이면 성공이다.
   설정이나 접근성 서비스 때문에 시작하지 못하거나 단계가 멈추면 실패 알림이 오고, 누르면 설정 화면의 로그에 단계별 결과와 멈춘 화면의 노드 트리가 보인다.

Home 버튼은 `intent://start#Intent;scheme=homesecondbrain-kakao-export;package=app.homesecondbrain.kakaoexporter;end`
링크를 연다. 이 링크는 어느 웹 페이지에서나 열 수 있지만, 채팅방과 볼 수 있는 사람은 링크가 아니라 이 앱의 설정만 쓰고
대화는 이 폰의 Home으로만 간다.

카카오톡 화면 문구는 카카오톡 26.11.1(Android 17, Galaxy Z Fold)에서 확인했다. 카카오톡이 바뀌어 단계가 멈추면
멈춘 단계의 노드 트리를 보고 `KakaoLabels.kt`의 문구만 고친다. Home 화면 문구는 `HomeLabels.kt`에 있다.
