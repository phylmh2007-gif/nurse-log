# 말로 양호일지 — 안드로이드 앱 (`com.park.nurselog`)

「말로 양호일지」 웹앱(v1.0.3)을 **WebView 안에 내장**해 여는 안드로이드 전용 앱이다.
안드로이드 크롬(PWA)이 막혀 있는 **`.hwpx` 파일 자체를 카톡·문자 공유 창에 첨부**하는 것과,
Android WebView에 없는 **마이크 받아쓰기(`webkitSpeechRecognition`)** 를 기기의 `SpeechRecognizer`로 돌리는 것이 목적이다.

- 앱 이름: `말로 양호일지` · 패키지: `com.park.nurselog` · versionName `1.0` (code 1) · minSdk 26 (Android 8.0) · targetSdk 34
- 배포: GitHub Release `v1.0-android` → `nurse-log-v1.0.apk`
- 직접 내려받기: `https://github.com/phylmh2007-gif/nurse-log/releases/download/v1.0-android/nurse-log-v1.0.apk`

## 구조

```
android/
  settings.gradle.kts, build.gradle.kts, gradle.properties, gradlew + gradle/wrapper/
  sync-web-assets.sh                      ../index.html 등 웹 파일을 app/src/main/assets/www 로 복사
  github-workflows/build-apk.yml          GitHub Actions 자동 빌드 템플릿(.github/workflows/ 로 복사해서 씀)
  app/build.gradle.kts                    AGP 8.5.2 / Kotlin 1.9.24 / compileSdk 34 / androidx.webkit 1.12.1
  app/src/main/AndroidManifest.xml        권한: INTERNET, RECORD_AUDIO · FileProvider · <queries>(음성인식·카메라·공유)
  app/src/main/java/com/park/nurselog/
    MainActivity.kt                       WebViewAssetLoader·WebView 설정(라이트 고정)·파일 선택·뒤로가기
    NativeBridge.kt                       window.NurseNative (@JavascriptInterface) — 웹↔네이티브 계약
    FileExports.kt                        .hwpx 공유(FileProvider+ACTION_SEND) / Downloads 저장(MediaStore)
    SpeechBridge.kt                       SpeechRecognizer(ko-KR, 연속 재시작) → window.__nurseSpeechEvent
  app/src/main/assets/www/                웹앱 내장본 (index.html·hwpx.js·fonts·icons·manifest·sw)
  app/src/main/res/
    layout/activity_main.xml              전체 화면 WebView
    values/{strings,colors,themes}.xml    앱 이름 색·밝은 라이트 테마 고정(values-night 없음)
    xml/file_paths.xml                    FileProvider 경로(cache/share, cache/camera)
    mipmap-*/ic_launcher.png, ic_launcher_foreground.png, mipmap-anydpi-v26/ic_launcher.xml (적응형 아이콘)
  app/src/test/java/com/park/nurselog/    Robolectric·JUnit 테스트 (21개)
```

## 화면·동작

- **웹 자산 내장 + 오프라인**: `WebViewAssetLoader`가 `https://appassets.androidplatform.net/assets/www/index.html`로 `assets/www`를 읽는다.
  https 출처이므로 localStorage·IndexedDB(처방전 사진)가 웹과 똑같이 동작하고, 인터넷 없이도 열린다.
  (처방전 OCR Tesseract.js CDN과 메일 발송기만 인터넷 사용 — `INTERNET` 권한.)
- **`.hwpx` 카톡으로 보내기**: 저장 시트의 `한글 파일(.hwpx) 카톡으로 보내기` → `makeHwpx → Base64 → NurseNative.shareHwpx(name, b64)`
  → 캐시 `share/`에 저장 → `FileProvider` `content://com.park.nurselog.fileprovider/share/…` → `Intent.ACTION_SEND`
  (`type = application/hwp+zip`, `EXTRA_STREAM`, `FLAG_GRANT_READ_URI_PERMISSION`, `ClipData`, `Intent.createChooser`).
- **`.hwpx` 저장**: `NurseNative.saveHwpx(name, b64)` → Android 10+ `MediaStore.Downloads`(`내 파일 → 다운로드`)에 직접 저장.
  Android 8·9는 저장소 권한 없이 앱 전용 다운로드 폴더(`getExternalFilesDir(DIRECTORY_DOWNLOADS)`)에 저장한다.
  백업 `.json`도 `saveFile(name, b64, mime)`로 같은 길을 쓴다. 저장 후 토스트 `저장 완료 (내 파일 → 다운로드)`.
- **말 받아쓰기**: 웹앱은 `window.NurseNative`가 있으면 `SR`을 `NativeSpeechRecognition`으로 바꾼다.
  마이크를 누르면 `startSpeech()` → `RECORD_AUDIO` 런타임 권한 요청 → `SpeechRecognizer`(ko-KR, partial results).
  결과는 `onPartialResults`(중간)·`onResults`(최종)를 `window.__nurseSpeechEvent('result', text, isFinal)`로 넘기고,
  무음(`ERROR_NO_MATCH`·`ERROR_SPEECH_TIMEOUT`)이면 오류로 세지 않고 120ms 뒤 스스로 다시 듣는다(끊기지 않는 연속 인식).
  `stopSpeech()` → `stopListening()`으로 마지막 문장까지 결과로 넘긴 뒤 `end`. 오류 코드는
  `not-allowed` / `network` / `audio-capture` / `unknown`으로 옮겨 웹의 오류 안내를 그대로 쓴다.
- **파일 선택(`onShowFileChooser`)**: `accept`에 `image/`가 있으면(처방전 사진) **갤러리(ACTION_GET_CONTENT) + 카메라 촬영(ACTION_IMAGE_CAPTURE, FileProvider 출력)** 선택 창,
  그 밖(명단·백업 `.json`)은 `ACTION_OPEN_DOCUMENT`(`*/*` — `.json`이 `application/octet-stream`으로 보이는 기기 대비).
  `ActivityResultLauncher`로 결과 Uri를 WebView에 돌려준다(취소하면 `null`).
- **뒤로가기**: `OnBackPressedCallback` → `window.handleAndroidBack()`이 확대 뷰어 → 시트 → 확인 바 → 치과 모드 순으로 닫고,
  닫을 게 없으면(`false`) 앱을 닫는다.
- **라이트 테마 고정**: `AppCompatDelegate.MODE_NIGHT_NO` + `Theme.Material3.Light.NoActionBar` + `values-night` 없음 +
  WebView `setAlgorithmicDarkeningAllowed(false)`(이전 WebView는 `FORCE_DARK_OFF`). 상태 바·내비게이션 바는 밝은 배경에 어두운 아이콘.
- **개인정보**: 앱 안에는 웹 자산만 들어 있다 — 아동 명단·기록·사진은 기기에만 저장되고, `allowBackup=false`, 명단 JSON은 앱에 내장하지 않는다.

## 웹 ↔ 네이티브 계약 (window.NurseNative)

| 메서드 | 인자 | 반환 | 하는 일 |
| --- | --- | --- | --- |
| `startSpeech()` | — | `true`/`false` | 듣기 시작 또는 마이크 권한 요청 접수. `false`면 인식 서비스 없음(웹이 3번 재시도 후 안내) |
| `stopSpeech()` | — | — | 마지막 문장까지 결과로 보내고 `end` |
| `abortSpeech()` | — | — | 결과 버리고 끊기 |
| `shareHwpx(name, b64)` | 파일 이름, Base64 | `""` 성공 / 오류 문구 | `.hwpx` 파일을 공유 창에 첨부 |
| `saveHwpx(name, b64)` | 파일 이름, Base64 | `""` 성공 / 오류 문구 | `.hwpx`를 다운로드 폴더에 저장 |
| `saveFile(name, b64, mime)` | 이름, Base64, MIME | `""` 성공 / 오류 문구 | 백업 `.json` 등을 다운로드 폴더에 저장 |
| `appVersion()` | — | `"1.0"` | 앱 버전 |

네이티브 → 웹: `window.__nurseSpeechEvent(type, text, isFinal)` (`type` = `start`·`result`·`error`·`end`).
웹 → 네이티브(뒤로가기): `window.handleAndroidBack()` → `true`면 닫음, `false`면 앱 종료.

## 빌드

```bash
# 웹 파일을 고쳤다면 먼저 내장본을 맞춘다
./sync-web-assets.sh

# 이 작업 환경에는 JDK 17 · Gradle 8.7 · Android SDK 34 가 캐시 폴더에 세팅돼 있다
export ANDROID_HOME=<android-sdk>  # platforms/android-34, build-tools/34.0.0
gradle --no-daemon :app:testDebugUnitTest :app:assembleRelease
```

- release APK(`app/build/outputs/apk/release/app-release-unsigned.apk`)를 `zipalign -p 4` → `apksigner sign`(v2·v3)으로 서명해 `nurse-log-v1.0.apk`를 만든다.
- 서명키(`nurse-log-release.jks`, alias `nurselog`)와 비밀번호는 저장소 밖 안전한 폴더(600 권한)에만 둔다 — **커밋 금지**. 같은 키로 다시 빌드하면 덮어쓰기 업데이트된다.
- GitHub 연결 토큰에 `workflows` 권한이 없으면 `.github/workflows/build-apk.yml`을 푸시할 수 없어,
  템플릿을 `github-workflows/build-apk.yml`에 둔다(`android/**` 바뀔 때·수동 실행 시 APK 아티팩트).

## 검증

- **단위 테스트 21개** (`:app:testDebugUnitTest`, Robolectric 4.13):
  `ManifestGuardTest`(패키지·버전·앱 이름·권한 — INTERNET·RECORD_AUDIO만, 저장소/연락처/위치/카메라 권한 없음 · FileProvider · allowBackup=false · minSdk 26/targetSdk 34),
  `AssetsGuardTest`(내장 자산 목록·`index.html` v1.0.3과 브리지 훅 10종·`sw.js` 캐시 버전·www에 명단/백업 JSON 없음),
  `BridgeContractTest`(`@JavascriptInterface` 메서드 이름·인자·반환형), `FileExportsTest`(파일 이름 정리 — 경로문자 제거·한글 유지·100자·확장자 보존),
  `SpeechErrorsTest`(SpeechRecognizer 오류 코드 → 웹 error 이름), `MainActivitySmokeTest`(활동 실행 → WebView가 내장 주소를 열고 `NurseNative` 브리지를 붙임).
- **APK 검사** (`apksigner verify`, `aapt2 dump badging`, `unzip -l`/자산 스캔): 서명·패키지·버전·권한·내장 자산·개인정보 0건 확인 결과는 Release 노트 참고.
- **실기기 확인은 아직 전**: 삼성 폰에서 `SpeechRecognizer` 연속 동작, 카톡 `.hwpx` 실수신, 카메라/갤러리 선택 창, 뒤로가기는
  실기기에서 마지막 확인이 필요하다. 문제가 보이면 이 README의 계약(메서드 이름·이벤트)만 유지하고 안쪽을 고치면 된다.

## 설치 (배포 APK)

1. 위 주소로 `nurse-log-v1.0.apk`를 내려받아 설치한다.
2. Play 프로텍트가 “기기 보호를 위해 앱 차단됨”으로 막으면 `Play 프로텍트 → 톱니 → Play 프로텍트로 앱 검사`를 잠시 끄고 설치한 뒤 다시 켠다.
3. 스토어 밖 서명 APK라 처음 설치할 때만 막힌다. 같은 서명키로 다시 빌드하면 덮어쓰기 업데이트된다.
