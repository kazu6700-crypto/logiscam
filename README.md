# 린캠 (LIN CAM) — 시험본 v0.10.0 (배포 · 2027-01-02)

브린웍스(BRINWORKS)의 물류센터용 카메라 앱 시험본입니다. 패키지명은 `com.brinworks.logiscam`입니다.

**사진 한 장으로 치수가 나옵니다.** 날짜·워터마크 사진(주소 스탬프), **동영상 타임스탬프 녹화(v0.5.0)+0.6× 초광각(v0.5.2)**, 사진 측정(카드·A4 4모서리 + 내 손 빠른 측정)을 한 화면에서 씁니다. 하단 모드는 `동영상 | 날짜 | 사진 측정` 3탭입니다(v0.6.0에서 AR 줄자 제거). **v0.6.1에서 뒤로가기로 촬영 목록을 즉시 비우고, v0.6.2부터 날짜(워터마크) 사진은 갤러리에 워터마크본 1장만 저장합니다.** **v0.6.3에서 날짜 촬영 직후 촬영 결과 시트가 저절로 열리지 않게 했고, v0.6.4에서 중국어(간체) 지원과 상단바 언어 선택 칩(한국어 · EN · 中文)을 더했습니다.** **v0.6.5에서 PRO 구독 게이트(상단 PRO 배지·PRO 안내 시트·PDF/ZIP/CSV/전·후 비교·자동 폴더 잠금)를 로컬로 넣었고(결제 SDK 없음, Google Play Billing 미연동), v0.6.6에서 스탬프 주소를 앱에서 고른 언어로 받아오게 고쳤습니다(Geocoder 앱 언어 로캘·캐시 언어 태그·중국어/영어 주소 포맷·EN 하단 탭 `Measure`).** **v0.6.7에서 몽골어(`Монгол`)를 4번째 언어로 더하고(각 언어 288키), 중국어(zh-CN)·몽골어(mn) 화면에서 Google Geocoder가 영문 로마자만 돌려줄 때 무료 OpenStreetMap Nominatim 역지오코딩을 보조로 부르며, 영문 주소를 큰 단위부터(`Gyeonggi-do, Icheon, Baeksa-myeon, Mojeon-ri`) 찍도록 고쳤습니다.** **v0.7.0에서 워터마크 편집 시트(6칸 템플릿 격자·항목 토글 6개·스탬프 크기 5단계)·6종 템플릿(입고검수·작업완료·불량기록·출퇴근·학습기록·일상·식단)·4개 언어 310키·온디바이스 AI 스마트 보정(끄기·자연스럽게·선명하게·화사하게, 원본↔보정 비교, 촬영 분석 안내)을 더했습니다.** **v0.8.0에서 자동 파일명·넘버링(`현장명_001_점검자.jpg`, 필 탭 1초 수정)·`DCIM/LINCAM/{분류}` 자동 폴더 정리·현장보드(표) 오버레이·볼륨키 촬영·터치 잠금·촬영 번호 TTS·공유 EXIF GPS 제거(기본 ON)·100장 분할 안내를 더했습니다.** **v0.9.0에서 출근온 스타일 첫 화면 인트로(`intro_hero.jpg` 720×720, 최초 1회 노출·더보기에서 `인트로 다시 보기`)·`Google로 시작하기`/`로그인 없이 바로 촬영하기`·구글 로그인(`drive.file` 최소 권한·PKCE·state 검증, 외부 SDK 없음)·구글 드라이브 특정 폴더 연동(폴더 선택·새 폴더 만들기·현장별/날짜별/단일 폴더·Wi-Fi에서만 업로드·자동 백업·지금 동기화·오프라인 안전 큐)을 더했습니다. **v0.9.1에서 Google Cloud Console(`BRINWORKS LIN CAM` 프로젝트)에 Android OAuth 클라이언트를 등록해 `DriveConfig.OAUTH_CLIENT_ID`를 채웠고(이제 `Google로 시작하기`가 실제 구글 로그인을 엶), 인트로 일러스트를 안전모·안전조끼 없는 차니·라니 남매로 교체했습니다.** **v0.9.2에서 Google 로그인 `400 invalid_request`를 고쳤습니다 — Console Android OAuth 클라이언트에 `커스텀 URI 스킴 사용 설정`을 켜고 매니페스트 `OAuthRedirectActivity` `<data>`를 `android:path="/oauth2redirect"`로 수정. 촬영 결과 시트 미리보기 사진은 왼쪽으로 드래그하면 직전 사진, 오른쪽으로 드래그하면 다음 사진으로 넘어가며 우상단에 `3 / 3` 위치 배지가 보입니다.** **v0.10.0에서 사진 측정 화면에 `AI 자동 분석` 버튼을 더했습니다 — 온디바이스 무료 AI(MediaPipe `Hand Landmarker` 손 21관절 + `EfficientDet-Lite0` 사물 감지)가 기준선과 사물 박스를 찾아 가로·세로 치수를 자동으로 계산하고, 에지 보정(`BoxEdgeRefiner`)과 점 끌기 보정을 거쳐 기존 수동 2탭·네 모서리 흐름으로 그대로 돌아갈 수 있습니다. 모델 2개(12.4MB)와 MediaPipe JNI(21.0MB)가 들어가 APK는 80,195,804바이트(+36.2MB)이며, 추론은 기기 안에서만 하고 사진을 서버로 보내지 않습니다.**

- 설치 페이지: https://kazu6700-crypto.github.io/logiscam/ (배포본 v0.10.0)
- APK(배포본): https://kazu6700-crypto.github.io/logiscam/logiscam-v0.10.0.apk
- SHA-256(배포본): `2593a4e22fab3bbfe7c79e8c8dbb1c6640bbc8dfebd52166af0b2e44cc2b26ed` (80,195,804바이트, versionCode 30)
- 배포 APK: `app/build/outputs/apk/debug/app-debug.apk` = `docs/logiscam-v0.10.0.apk` — 80,195,804바이트, SHA-256 `2593a4e22fab3bbfe7c79e8c8dbb1c6640bbc8dfebd52166af0b2e44cc2b26ed`, versionCode 30 / versionName 0.10.0
- 미리보기 PNG: `work/lincam/tmp/v053_robolectric/` (v0.5.3), `work/lincam/tmp/v060_01~05*.jpg` (v0.6.0 브린폰 스크린샷), `work/lincam/v067_preview/` (v0.6.7 몽골어 상단바·언어 시트), `work/lincam/v070_preview/` (v0.7.0 스탬프 편집 시트·AI 보정 시트·워터마크 전체 항목·보정 전후), `work/logiscam/app/build/v080_preview/` (v0.8.0 현장 촬영 설정 시트·현장보드 표·현장 필; `browser/lincam-v080_01~03*.png`), `work/logiscam/app/build/v090_preview/` (v0.9.0 인트로·구글 드라이브 연동 시트; `browser/lincam-v090_01_intro_ko.png`·`browser/lincam-v090_02_drive_sheet_ko.png`), `work/logiscam/app/build/v091_preview/` (v0.9.1 차니·라니 인트로; `browser/lincam-v091_01_intro_ko.png`), `work/logiscam/app/build/v010_preview/` (v0.10.0 AI 자동 분석 성공·로딩·실패·4개 언어; `browser/lincam-v010_01_ai_measure_ko.png`·`lincam-v010_02_ai_loading_ko.png`·`lincam-v010_03_ai_fail_ko.png`·`lincam-v010_04~06_ai_measure_en/zh/mn.png`)
- 이전 배포본은 v0.9.2(`docs/logiscam-v0.9.2.apk`, 44,012,797바이트, SHA-256 `bb4dea0abacd47944a2efeae22e3a145ab927ced36cf4bf22d422187b9001b2d`, versionCode 29)입니다. 그 전은 v0.9.1(`docs/logiscam-v0.9.1.apk`, 43,995,845바이트, SHA-256 `f2c96e2465260db959348563ef86fdaabd7df557d64e8e95e2a49f3d03cac52b`, versionCode 28)입니다. 그 전은 v0.9.0(`docs/logiscam-v0.9.0.apk`, 43,996,629바이트, SHA-256 `3bb6ea9532c9271bf0ce75ee5a3ebbc9da1e032981d1f1d42ee1d4e6b246917e`, versionCode 27)입니다. 그 전은 v0.8.0(`docs/logiscam-v0.8.0.apk`, 43,837,578바이트, SHA-256 `0175b2ca75e84391c1da1db692a09f5c5e23a5c59323f6c656a066308abb7c1f`, versionCode 26)입니다. 그 전은 v0.7.0(`docs/logiscam-v0.7.0.apk`, 43,768,652바이트, SHA-256 `73631c032223b511607321526ca060da6076496d0d5879534a9d13e5deb62486`, versionCode 25)입니다. 그 전은 v0.6.7(`docs/logiscam-v0.6.7.apk`, 43,719,400바이트, SHA-256 `685af43daa2f532b7203ca6217bf99037b25c7dec5d0036a8090428ba2fcca62`, versionCode 24)입니다. 그 전은 v0.6.6(`docs/logiscam-v0.6.6.apk`, 43,678,132바이트, SHA-256 `320e23acb4691fb13febe0b2cdb9f34ae27e794a25a98ff823f3b8df233fb079`, versionCode 23)입니다. 그 전은 v0.6.4(`docs/logiscam-v0.6.4.apk`, 43,643,040바이트, SHA-256 `1a291bb97d81106f1437bcc90e917f2eebd57f7f86aea08423bf2dc1a8b4c6eb`)입니다. 그 전은 v0.6.2(`docs/logiscam-v0.6.2.apk`, 43,622,465바이트, SHA-256 `2703421bb581b9aada0796859c0e76324d31bb059614682818cf29f26b1ffd40`), 그 전은 v0.6.0(`docs/logiscam-v0.6.0.apk`, 43,621,385바이트, SHA-256 `3130f489066752660a88ded77069643b2d6a765498ac1df79ca6be28582efafc`), 그 전은 v0.5.3(`docs/logiscam-v0.5.3.apk`, 44,331,703바이트, SHA-256 `9bf7cf9598b0bf055656eede390cdf62a31f520a2f70e53bbc2231a76cbc12b2`).
- 이전 로컬 빌드 v0.5.4(미배포, v0.6.0에 포함): 44,191,125바이트, SHA-256 `4352924b2a636e55793b3df6aedf92782131488c56317605fb053b580f9e24f0`, versionCode 16 / versionName 0.5.4.

## v0.10.0에서 달라진 점 — 온디바이스 AI 자동 측정(MediaPipe 손 21관절·EfficientDet-Lite0 사물 감지, 자동 치수·에지 보정, 4개 언어 안내) (배포 · versionCode 30)

대표님 승인에 따라 v0.10.0을 빌드·배포했습니다. 코드 커밋 `c032e3b`, 백업 브랜치 `backup/pre-v010-ai-measure`(`4ffdeb2`, v0.9.2 배포 지점).

### 1. 온디바이스 AI 자동 측정 — `AI 자동 분석` 버튼
- 사진 측정 화면(`MeasureActivity`) 실행 줄 왼쪽에 `AI 자동 분석` 버튼을 더했습니다(주 버튼 `다음`·`치수 확정 · 저장`과 52dp 한 줄, 360dp 폭 autoSize). 누르면 `Dispatchers.Default`에서 `AiMeasureService.analyze` → `MediaPipeAiEngine`이 CPU로 추론합니다. 분석 중에는 사진 위 가운데 로딩 칩 `AI 분석 중…`(터치 비차단)이 뜨고 버튼은 비활성으로 바뀌며, 분석 중 기준물을 바꾸거나 단계를 옮기면 늦게 온 결과는 버립니다.
- **손 21관절 `Hand Landmarker`** (`assets/hand_landmarker.task`, float16 7,819,105 B, SHA-256 `fbc2a30080c3c557093b5ddfc334698132eb341044ccee322ccf8bcf3607cde1`, Apache 2.0): `내 손(검지)`는 검지 MCP(5)→TIP(8), `내 손(한 뼘)`은 엄지 TIP(4)→새끼 TIP(20)을 기준선으로 씁니다. 손 판별 신뢰도 0.5 미만이면 수동 2탭을 안내하고, 손 길이(cm)가 없으면 AI를 돌리지 않고 손 길이 입력 시트를 엽니다.
- **사물 감지 `EfficientDet-Lite0`** (`assets/efficientdet_lite0.tflite`, int8 4,602,795 B, SHA-256 `0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb`, Apache 2.0): 점수 0.30 이상 박스 최대 8개 중 손·기준물과 IoU 30% 초과 박스를 버리고, 사진 면적 0.8%~80%·가운데 가깝고 면적이 알맞은 1개를 `AiMeasureAnalyzer`(순수 Kotlin)가 고릅니다. `BoxEdgeRefiner`가 고른 박스 네 변을 ±4%(최대 24px) 안에서 사진 밝기 경계에 맞춰 다듬습니다. 카드·A4·운송장은 기존 OpenCV 네 모서리 검출 + AI 사물 감지 조합입니다.
- 성공하면 `MeasureFlow.applyAiHand`/`applyAiCard`로 3단계(측정)에 바로 들어가 가로·세로 값이 채워지고, 초록(`#3DDC97`) 사물 박스·`AI가 기준물과 사물을 찾았어요 · 점을 끌어 보정할 수 있습니다` 안내(원근감이 의심되면 `손과 사물을 같은 거리에 두면 오차가 줄어듭니다`)가 보입니다. 점을 끌면 값과 박스가 함께 다시 계산되고 되돌리기·저장은 수동 흐름과 같습니다. 실패 8가지(손 없음·신뢰도 미달·손 길이 없음·기준선 너무 짧음·사물 없음·크기 계산 실패·기준물 네 모서리 못 찾음·모델 로드 실패)는 4개 언어 정직한 안내를 띄우고 기존 수동 2탭·네 모서리 흐름을 그대로 둡니다.
- 분석용으로 긴 변을 최대 1024px로 줄여 추론하고 좌표는 원본 사진 기준으로 되돌립니다. 모델 고지: `assets/AI_MODELS_NOTICE.txt`. 무료·오프라인이며 사진을 서버로 보내지 않습니다.

### 2. 테스트·버전 (v0.10.0)
- `./gradlew :app:testDebugUnitTest --offline` → **601/601 통과(실패 0, 66개 클래스)** — v0.9.2의 550개에 `V0100AiMeasureTest` 17개, `AiMeasureAnalyzerTest` 27개, `BoxEdgeRefinerTest` 7개를 더했습니다(가짜 AI 엔진으로 화면 흐름, 실제 로직으로 분석·치수·에지 보정 검증, JVM에서 실제 MediaPipe는 크래시 없이 정직하게 실패).
- 4개 언어(ko/en/zh-rCN/mn) **430키**(AI 안내 키 12개, 몽골어 `measure_approx_prefix` → `ойролц.`). `versionCode 30` / `versionName 0.10.0`, `OsmAddress.USER_AGENT` 0.10.0, 패키지 `com.brinworks.logiscam`, 같은 debug 서명. 새 의존성은 `com.google.mediapipe:tasks-vision:0.10.21`(Apache 2.0) 하나이며 광고·추적·결제 SDK 없음, 권한 변화 없음.
- APK **80,195,804바이트**(v0.9.2 44,012,797바이트보다 +36.2MB = 모델 2개 12.4MB + `libmediapipe_tasks_vision_jni.so` 2개 21.0MB + 코드), SHA-256 `2593a4e22fab3bbfe7c79e8c8dbb1c6640bbc8dfebd52166af0b2e44cc2b26ed`.
- **미확인**: 브린폰(갤럭시 A33 5G) 실기기에서의 모델 로딩·AI 추론 속도(사진 한 장당 시간)·손 21관절 인식률·사물 감지 정확도·원근감(손과 사물이 같은 거리가 아닐 때) 오차·저사양 기기 메모리, 그리고 80.2MB APK의 설치·실행 시간은 아직 미검증입니다. v0.9.2의 구글 로그인·드라이브 업로드·가로 스와이프도 여전히 실기기 미검증입니다.
- 미리보기 렌더: `work/logiscam/app/build/v010_preview/` (`browser/lincam-v010_01_ai_measure_ko.png`·`lincam-v010_02_ai_loading_ko.png`·`lincam-v010_03_ai_fail_ko.png`·`lincam-v010_04~06_ai_measure_en/zh/mn.png`).

## v0.9.2에서 달라진 점 — Google 로그인 400 invalid_request 수정, 촬영 결과 시트 사진 스와이프 (배포 · versionCode 29)

대표님 승인("Cloud Console에서 맞춤 URI 스킴 켜고 AndroidManifest path 수정해서 v0.9.2 배포해 주세요." + 추가 요청 "이화면에서 사진을 왼쪽으로 드래그하면 찍었던 전 사진이 나오게")에 따라 v0.9.2를 빌드·배포했습니다. 백업 브랜치 `backup/pre-v092-oauth-redirect`(`5052192`, v0.9.1 배포 지점).

### 1. 문제 → 원인 → 해결 (Google 로그인 `400 invalid_request`)

- **문제**: v0.9.1 실기기에서 `Google로 시작하기`를 누르면 `accounts.google.com`에 "액세스 차단됨: LIN CAM의 요청이 잘못되었습니다 / 400 오류: invalid_request"가 표시됨(`kazu6700@gmail.com`).
- **원인**: ① Google Cloud Console에서 2023년 10월 이후 신규 Android OAuth 클라이언트의 `Enable custom URI scheme`(커스텀 URI 스킴 사용)이 기본 OFF라 `com.brinworks.logiscam:/oauth2redirect` 리다이렉트를 거부 — `400 invalid_request` 직접 원인. ② `core/DriveConfig.kt`의 `REDIRECT_URI = "com.brinworks.logiscam:/oauth2redirect"`(host 없이 path)인데 `AndroidManifest.xml`의 `OAuthRedirectActivity` `<data>`는 `android:host="oauth2redirect"`로 받아 승인 뒤 앱 복귀 실패.
- **해결**: ① Google Cloud Console(볼트 `accounts.google.com` · `kazu6700@gmail.com`, 프로젝트 `BRINWORKS LIN CAM` = `brinworks-lin-cam`) → Android OAuth 클라이언트 `LIN CAM Android Debug`(`1078212389439-fe72mt4kb9384boh3bmgbr9j8qpge5b5`) → 고급 설정 → **커스텀 URI 스킴 사용 설정** 체크 → 확인 대화상자 '예' → 저장 → 페이지를 새로 불러온 뒤에도 `checked=true` 유지 확인(스크린샷 `browser/gconsole-lincam-custom-scheme.png`). 브라우저에 먼저 로그인돼 있던 `apdlwl8083@gmail.com` 계정은 Console 계정 전환 링크로만 지나갔고 그 계정·다른 프로젝트·결제 설정은 건드리지 않음. ② `app/src/main/AndroidManifest.xml`의 `OAuthRedirectActivity` `<data>`를 `android:scheme="com.brinworks.logiscam"` + `android:path="/oauth2redirect"`로 수정(host 제거). `DriveConfig`의 이름만 `REDIRECT_HOST` → `REDIRECT_PATH = "/oauth2redirect"`로 정리(값 동일, `OAUTH_CLIENT_ID` 유지). `GoogleAuthManager.buildAuthUrl`·`exchangeCode`·`OAuthRedirectActivity` 점검 결과 파라미터 누락·`redirect_uri` 불일치 없음(`response_type=code`, `code_challenge_method=S256`, `state`, `drive.file` 하나, `client_secret` 없음).

### 2. 촬영 결과 시트 사진 가로 스와이프 (`core/SwipeNavigator.kt` 신규)

- **왼쪽 드래그**(손가락 오른쪽→왼쪽, `dx < 0`) → 직전에 찍은 **이전 사진**(`index - 1`, `session.all()`의 더 오래된 사진). **오른쪽 드래그**(`dx > 0`) → **다음 사진**(`index + 1`, 더 최근 사진). 첫 사진·마지막 사진에서는 제자리(무한 순환 없음).
- `SwipeNavigator`(순수 Kotlin): 48dp 임계값(`THRESHOLD_DP`), 세로 드래그 무시(`|dy| >= |dx|`), 짧은 탭·미세 이동 무시, 빠른 가로 플링(≥1,500px/s, 임계값 1/4 이상 이동) 허용, 1장 이하 무시.
- `MainActivity.openExportSheet`: `previewFrame`에 `OnTouchListener` — 가로 이동이 확인(`|dx| > touchSlop && |dx| > |dy|`)되면 `v.parent?.requestDisallowInterceptTouchEvent(true)`로 `NestedScrollView`/`BottomSheetDialog`의 가로채기를 막고, UP에서 `false`로 해제. 사진을 넘기면 `previewId`를 바꾸고 기존 `refresh()`를 호출해 선택 상태·원본/워터마크본 탭·측정값 줄·하단 썸네일 하이라이트가 함께 맞춰짐. `busy == true`이면 스와이프 무시.
- **미리보기 렌더**: `browser/lincam-v092_01_export_swipe_badge_ko.png`(384dp 결과 시트, 좌상단 `워터마크본` 태그와 대칭인 우상단 `3 / 3` 배지; 원본 `work/logiscam/app/build/v092_preview/`).
- **위치 배지**: `sheet_export.xml`의 `previewFrame` 우상단 `tvSheetPosition`(좌상단 `워터마크본` 태그와 같은 `bg_tag_pill`, `top|end`, 기본 `gone`). 2장 이상일 때만 `getString(R.string.sheet_preview_position, i, total)` = `3 / 3`. 4개 언어에 새 키 `sheet_preview_position`(`%1$d / %2$d`) → 각 **418키**.

### 3. 테스트·버전 (v0.9.2)

- `./gradlew :app:testDebugUnitTest --offline` → **550/550 통과(실패 0, 63개 클래스)**. v0.9.1의 533개에 `V092OAuthSwipeTest` **17개** 신규: 매니페스트 `OAuthRedirectActivity` `<data>`가 scheme=`com.brinworks.logiscam`·path=`/oauth2redirect`이고 `android:host` 없음 + `DriveConfig.REDIRECT_URI`(URI 파싱 scheme/path, host null)와 일치, `com.brinworks.logiscam:/oauth2redirect` 인텐트가 `OAuthRedirectActivity`로 열림, 인증 URL 필수 파라미터·`client_secret` 없음, `SwipeNavigator`(왼쪽→이전·오른쪽→다음·경계 유지·세로 무시·짧은 탭 무시·빠른 플링·1장 이하·NaN), 위치 배지 레이아웃·4개 언어, Robolectric 실제 시트에서 스와이프 전환(`3 / 3`→`2 / 3`→`1 / 3`→`2 / 3`→`3 / 3`)·세로/짧은 탭 무시·1장이면 배지 숨김.
- `versionCode 29` / `versionName 0.9.2`, `OsmAddress.USER_AGENT` 0.9.2, 패키지 `com.brinworks.logiscam`, 같은 debug 서명(SHA-256 `d9eb63cd296572cb160ae47272fe36066748da59feb5fa0cf4e365f2a5a52466`, SHA-1 `1bb8257e726ac436cca38079c253f2ed8b6e57c0`). APK **44,012,797바이트**, SHA-256 `bb4dea0abacd47944a2efeae22e3a145ab927ced36cf4bf22d422187b9001b2d`. 권한 변화 없음.
- **미확인**: 브린폰(갤럭시 A33 5G) 실기기에서 실제 구글 로그인·동의·`com.brinworks.logiscam:/oauth2redirect` 복귀·드라이브 업로드는 아직 미검증. Console 설정 반영에 수 분~수 시간 소요 가능. 실기기 스와이프 감도·세로 스크롤 충돌·`3 / 3` 배지 렌더 미확인. 정식 Play 스토어 출시 전에는 맞춤 URI 스킴 대신 Google Play 서비스 Authorization API(Android OAuth SDK) 전환 권장.

## v0.9.1에서 달라진 점 — OAuth 클라이언트 ID 등록(실제 구글 로그인), 차니·라니 인트로 일러스트 (배포 · versionCode 28)

대표님 승인(2027-01-01, v0.9.1 재배포 + 추가 피드백 "인트로에 안전모는 별로"·"차니라니 캐릭으로")에 따라 v0.9.1을 빌드·배포했습니다. 코드 커밋 `e2b9e3e`, 백업 브랜치 `backup/pre-v091-oauth`(`2c9e585`, v0.9.0 배포 지점).

### 1. Google Cloud Console 설정 (계정 kazu6700@gmail.com · 1회)

- 새 무료 프로젝트 **BRINWORKS LIN CAM** (프로젝트 ID `brinworks-lin-cam`, 결제 계정 연결 없음). 기존 lincam/logiscam/brinworks 프로젝트는 없었습니다.
- **Google Drive API**(`drive.googleapis.com`) 사용 설정.
- **Google 인증 플랫폼 OAuth 동의 화면**: 앱 이름 `LIN CAM`, 사용자 지원 이메일·개발자 연락처 `kazu6700@gmail.com`, 대상 **External(외부)**, 게시 상태 **테스트 중**, 데이터 액세스 `https://www.googleapis.com/auth/drive.file` **하나만**, 테스트 사용자 `kazu6700@gmail.com` 1명.
- **Android OAuth 클라이언트**: 이름 `LIN CAM Android Debug`, 패키지 `com.brinworks.logiscam`, SHA-1 `1B:B8:25:7E:72:6A:C4:36:CC:A3:80:79:C2:53:F2:ED:8B:6E:57:C0`.
  - 발급 클라이언트 ID(공개 식별자, 시크릿 없음): `1078212389439-fe72mt4kb9384boh3bmgbr9j8qpge5b5.apps.googleusercontent.com` → `core/DriveConfig.kt`의 `OAUTH_CLIENT_ID`에 반영.
  - 참고: 처음 인계받은 세션의 `apdlwl8083@gmail.com` 계정은 2단계 인증이 꺼져 있어 Console이 차단됐고, 대표님 선택으로 `kazu6700@gmail.com` 계정으로 전환해 새 프로젝트로 진행했습니다(`apdlwl8083` 설정은 건드리지 않음).

### 2. 코드 변경 (v0.9.1)

- `core/DriveConfig.kt`: `OAUTH_CLIENT_ID`를 등록된 Android 클라이언트 ID로 채움. `isConfigured("")` 같은 빈 ID 인자를 넘기면 예전처럼 미등록으로 봅니다(가짜 로그인 없음).
- `IntroActivity.kt`: `onGoogleClicked()`가 `clientIdOverride ?: DriveConfig.OAUTH_CLIENT_ID`로 판단하고 `GoogleSignInFlow.start(this, clientId)`에 넘깁니다. 테스트에서 빈 ID(미등록) 상태를 재현할 수 있는 `internal var clientIdOverride` 추가(실제 앱에서는 항상 null). 버전 문자열 기본값 0.9.1.
- `util/GoogleAuthManager.kt`: `GoogleSignInFlow.start(activity, clientId = DriveConfig.OAUTH_CLIENT_ID)`로 클라이언트 ID를 인자로 받게 확장.
- `app/build.gradle.kts`: `versionCode 28` / `versionName 0.9.1`, `OsmAddress.USER_AGENT`도 0.9.1. 패키지·서명·권한 변화 없음.

### 3. 인트로 일러스트 교체 — 차니·라니 남매 (`res/drawable-nodpi/intro_hero.jpg`)

- 대표님 피드백 "인트로에 안전모는 별로" → "차니라니 캐릭으로" 반영. 레퍼런스는 `attachments/2026-12-25/`의 차니·라니 이미지 2장.
- 짙은 네이비 머리에 **주황색 브릿지**, 밝은 미소, **민트색 캐주얼 맨투맨**을 입은 차니·라니 남매가 나란히 서서, 차니가 스마트폰(뷰파인더 프레임)으로 가볍게 촬영하는 모습. 주변에 구름 업로드 아이콘·겹친 사진 카드·작은 시계·반짝이.
- **안전모·안전조끼·공사장/창고 요소·로봇 강아지 없음, 글자 0건**(4개 언어 공용).
- 원본 `downloads/lincam-intro-hero-v091-chani-rani.png`(1024×1024) → **720×720 JPEG 58,220 B**(이전 59,002 B와 비슷한 크기), 해시 `c4579d4f7c13db4d724e2d82dc0c23e6f30f1ab13057ae551009800f8bec1ac4` = APK 안 `res/drawable-nodpi-v4/intro_hero.jpg`와 일치.
- 인트로 미리보기: `browser/lincam-v091_01_intro_ko.png`(913,172 B, 384dp 전체 화면, v0.9.1 표기·새 일러스트 확인).

### 4. 테스트·버전 (v0.9.1)

- `./gradlew :app:testDebugUnitTest --offline` → **533/533 통과(실패 0, 62개 클래스)**. v0.9.0의 532개에 "클라이언트 ID 등록 상태에서 Google 버튼이 표준 브라우저(PKCE·`drive.file`·`client_secret` 없음)를 열고 로그인 완료로 꾸미지 않음" 테스트 1개 추가.
- 기본 `OAUTH_CLIENT_ID`가 비어 있지 않고 `*.apps.googleusercontent.com`으로 끝남, 빈 ID 인자는 미등록으로 동작, 새 `intro_hero.jpg`가 720×720 JPEG 20,000~85,000 B임을 단언.
- 4개 언어 ko/en/zh-rCN/mn 각 **417키** 그대로. `versionCode 28` / `versionName 0.9.1`, 같은 debug 서명(SHA-256 `d9eb63cd296572cb160ae47272fe36066748da59feb5fa0cf4e365f2a5a52466`, SHA-1 `1bb8257e726ac436cca38079c253f2ed8b6e57c0`).
- **미확인**: 브린폰(갤럭시 A33 5G) 실기기 테스트 미실행. **실제 구글 로그인·동의·리다이렉트 복귀(`com.brinworks.logiscam:/oauth2redirect`)·드라이브 폴더 목록·새 폴더 만들기·업로드·하위 폴더 캐시·토큰 갱신은 실기기에서 미검증**(단위 테스트는 JVM·Robolectric, OAuth 요청·응답은 가짜 전송 어댑터로 검증). 게시 상태가 '테스트 중'이라 테스트 사용자 `kazu6700@gmail.com`만 로그인 가능하며, Console 설정 적용에 몇 분~몇 시간이 걸릴 수 있음. 실기기에서 새 일러스트 둥근 모서리 클리핑·4개 언어 폰트 렌더도 미확인.

## v0.9.0에서 달라진 점 — 출근온 스타일 인트로, 구글 로그인, 구글 드라이브 특정 폴더 연동 (배포 · versionCode 27)

대표님이 승인(2027-01-01 19:56, 피클 앱 승인 버튼)한 v0.9.0(출근온 스타일 친근한 인트로 + 구글 로그인·구글 드라이브 특정 폴더 연동)을 GitHub Pages에 배포했습니다. 앱 이름은 `린캠` 그대로입니다. 로컬 구현 커밋 `7a573cd`, 백업 브랜치 `backup/pre-v090-intro-drive`(`943a3d4`, v0.8.0 배포 지점).

### 1. 첫 화면 인트로 (`IntroActivity.kt` 신규, `layout/activity_intro.xml`, `res/drawable-nodpi/intro_hero.jpg`)
- `IntroActivity`가 런처(`MAIN`/`LAUNCHER`)가 되고 `MainActivity`는 `exported=false`로 내부 화면이 됩니다.
- 딥 블루 그라데이션 배경(`#1E3A6E`~`#25477F`), 상단 캡슐 배지 `현장 기록 · 자동 백업`, 2줄 슬로건 `찍으면 정리되고, 드라이브에 쏙.`, 앱 이름 `@string/app_name`, 1줄 부제, 둥근 네모 일러스트 `intro_hero.jpg`(720×720 JPEG 59,002 B, 글자 없는 1:1 따뜻한 일러스트), `Google로 시작하기`(화이트 버튼 + `ic_google_g` 벡터), `로그인 없이 바로 촬영하기`(반투명 아웃라인), 하단 `v0.9.0`.
- 최초 실행에만 노출 → 로그인/건너뛰기 완료 시 `SharedPreferences("logiscam").intro_seen = true` → 다음 실행부터 곧바로 카메라(`MainActivity`)로 진입.
- 더보기 시트(`sheet_more.xml`)에 `rowMoreDrive`(구글 드라이브 연동)·`rowMoreIntro`(인트로 다시 보기 — `EXTRA_FORCE` + `EXTRA_RETURN_TO_CALLER`로 기존 카메라 화면으로 복귀) 추가. 4개 언어 문구.

### 2. 구글 로그인 — `drive.file` 최소 권한·PKCE·외부 SDK 없음 (`core/DriveConfig.kt`, `util/GoogleAuthManager.kt`, `OAuthRedirectActivity.kt` 신규)
- Gradle 캐시에 `play-services-auth`가 없어 의존성을 더하지 않고 표준 Android/Java + `HttpURLConnection` 어댑터로 구현(오프라인 빌드 안전).
- `DriveConfig`: `OAUTH_CLIENT_ID = ""`(미등록), 요청 범위는 `https://www.googleapis.com/auth/drive.file` **하나뿐**, 리다이렉트 `com.brinworks.logiscam:/oauth2redirect`, 상수만 두고 시크릿·토큰 저장 없음.
- `GoogleAuthManager`: PKCE S256·`state` 생성, 인증 URL 조립, 코드→토큰 교환, 액세스 토큰 갱신(`refreshIfNeeded`), `GoogleSignInFlow.parseRedirect`/`completeSignIn`, `HttpURLFormTransport`.
- `OAuthRedirectActivity`(투명·`singleTask`·`noHistory`): `com.brinworks.logiscam:/oauth2redirect` 리다이렉트를 받아 state 검증 → 코드 교환 → 계정 이메일 조회 → 연결 상태 저장.
- **클라이언트 ID가 비어 있으면** 어떤 요청도 시작하지 않고 “Google Cloud Console 설정이 필요합니다(클라이언트 ID 미등록)” 안내 대화상자만 띄웁니다. 가짜 로그인 성공을 만들지 않습니다.

### 3. 구글 드라이브 특정 폴더 연동 (`util/GoogleDriveRestClient.kt`, `core/DriveFolderPolicy.kt`, `core/DriveSyncQueue.kt`, `util/DriveSyncWorker.kt` 신규)
- `GoogleDriveRestClient`: about(계정 이메일), files.list(앱이 만든 폴더), files.create(폴더 생성), 업로드 `multipart/related` + Bearer 헤더, 401은 `DriveApiException(statusCode)`.
- `DriveFolderPolicy`: 하위 정리 `DriveSubfolderMode` — 현장별(기본)·날짜별(`YYYYMMDD`)·단일 폴더, 폴더 이름 안전 처리·48자 제한, `DriveSettingsStore` 기본값 `folderId=root`·`wifiOnly=true`·`autoBackup=true`, `DriveSubfolderCache`.
- `DriveSyncQueue`: SharedPreferences `drive_queue_v1`에 JSON 영속, 중복 방지, `attempts`·`lastError`·`nextAttemptAtMs` 백오프 1→2→4→8→16분(최대 30분), 최대 5회 뒤 포기, `waitingCount`/`failedCount`/`readyItems`.
- `DriveSyncWorker`: `NetworkInfo`/`AndroidNetworkInfo` — 미등록·미연결·오프라인·Wi-Fi 전용인데 요금 연결·로그인 만료면 건너뛰기, 하위 폴더 확보·캐시, 성공 시 큐에서 제거·실패 시 기록, 401이면 중단, `DriveFileReader`, `DriveSyncCoordinator.enqueuePhoto/enqueueVideo/sync`.
- `MainActivity`: 사진(`handleDateCapture` 저장 성공 직후)·동영상(`handleVideoRecordingFinished`) 저장 뒤 대기열에 넣고 `maybeAutoSyncDrive()`로 조건이 맞을 때만 조용히 동기화.

### 4. 구글 드라이브 연동 시트 (`layout/sheet_drive.xml`, `ui/DriveSheetUi.kt` 신규)
- 연결 상태(`미연결`/`연결됨: 이메일`), `Google로 시작하기`/`연결 해제`, 클라이언트 ID 미등록 안내 카드.
- 저장 폴더: 현재 폴더·경로 미리보기, 폴더 목록(내 드라이브 + 앱이 만든 폴더), `새 폴더 만들기` 입력 대화상자, `폴더 목록 새로고침`.
- 하위 정리 칩 3개(현장별·날짜별·단일 폴더), `Wi-Fi에서만 업로드`·`자동 백업` 스위치, `대기 N건 · 실패 M건`·마지막 오류, `지금 동기화`.

### 5. 테스트·버전 (v0.9.0)
- `./gradlew testDebugUnitTest` **532/532 통과(실패 0, 62개 클래스)** — v0.8.0의 512개에 새 `V090IntroDriveTest` 20개를 더했습니다(DriveConfig 미등록·범위, 폴더 정책·이름 안전·표시 경로, 설정 기본값·저장, 큐 영속·중복·실패/백오프/포기·깨진 JSON, 작업자 건너뛰기·Wi-Fi 제한·업로드·날짜 폴더 캐시·단일 폴더·실패 기록·401 중단, PKCE RFC 벡터·인증 URL 최소 범위·토큰 교환/갱신·리다이렉트 state·연결 저장, REST about/files/create/multipart·401 예외, 시트 UI 바인딩·콜백·상태 전환, 384dp 4개 언어 레이아웃, 인트로 최초·재실행·다시 보기·미등록 안내(가짜 로그인 없음), 더보기→드라이브 시트·인트로 다시 보기, 대기열 자동 백업 설정·미등록 동기화, 4개 언어 417키, 미리보기 PNG 2장, 소스 계약(권한 7개 그대로·외부 SDK 없음·시크릿/토큰 로그 없음)). 기존 5개 테스트는 버전·키 수 단언만 갱신했습니다.
- 4개 언어 ko/en/zh-rCN/mn 각 **417키**(356 + 신규 61), `versionCode 27` / `versionName 0.9.0`, 패키지 `com.brinworks.logiscam`, 같은 debug 서명(SHA-256 `d9eb63cd296572cb160ae47272fe36066748da59feb5fa0cf4e365f2a5a52466`). 권한·SDK 변화 없음. `OsmAddress.USER_AGENT` 0.9.0.
- 배포 APK: `docs/logiscam-v0.9.0.apk` — **43,996,629바이트**, SHA-256 `3bb6ea9532c9271bf0ce75ee5a3ebbc9da1e032981d1f1d42ee1d4e6b246917e`, versionCode 27 / versionName 0.9.0.
- **미확인**: 브린폰(갤럭시 A33 5G) 실기기 테스트 미실행. **OAuth 클라이언트 ID가 미등록**이라 실제 구글 로그인·드라이브 API 업로드·폴더 목록·새 폴더 만들기·하위 폴더 캐시·토큰 갱신은 실행 불가(지금은 안내창만 표시), 실기기 인트로 일러스트 둥근 모서리 클리핑·크롭, 4개 언어 인트로·시트 폰트 렌더(몽골어 키릴 포함), 브라우저 리다이렉트 복귀, Wi-Fi 전용·자동 백업의 실제 네트워크 동작도 미검증입니다. 단위 테스트(JVM·Robolectric 532/532)까지만 확인했습니다.
- **실기기 Google 로그인·업로드를 위해 대표님이 할 1회 설정**: ① Google Cloud Console에서 `Google Drive API` 사용 설정 ② `OAuth 동의 화면`(External, 테스트 사용자에 본인 Gmail 추가) ③ `사용자 인증 정보 만들기 → Android OAuth 클라이언트`(패키지 `com.brinworks.logiscam`, SHA-1 `1B:B8:25:7E:72:6A:C4:36:CC:A3:80:79:C2:53:F2:ED:8B:6E:57:C0`) → 생성된 클라이언트 ID를 `core/DriveConfig.kt`의 `OAUTH_CLIENT_ID`에 넣고 재빌드.
- **배포 완료(2027-01-01)**: `docs/logiscam-v0.9.0.apk`·`.sha256`·`docs/index.html`·README를 v0.9.0으로 갱신하고 GitHub Pages에 올렸습니다.

## v0.8.0에서 달라진 점 — 현장카메라 3종 벤치마킹: 자동 파일명·번호, DCIM/LINCAM 분류, 현장보드 표, 볼륨키 촬영·터치 잠금·번호 TTS, 안심 공유 (배포 · versionCode 26)

대표님이 승인한 v0.8.0 설계안(Google Play 현장카메라 3종 — 오토코인 `현장카메라`·Hesed Soft `현장카메라`·삼일기술공사 `필드스냅` 벤치마킹)을 구현하고 GitHub Pages에 배포했습니다. 앱 이름은 `린캠` 그대로입니다. 로컬 구현 커밋 `6538189`, 백업 브랜치 `backup/pre-v080-fieldcam`(`4d29098`, v0.7.0 배포 지점).

### 1. 자동 파일명·넘버링 (`core/FieldNaming.kt`·`core/FieldSettings.kt` 신규)
- `현장명_001_점검자.jpg` — 빈 값은 깔끔히 생략(`001.jpg`·`현장명_001.jpg`·`001_점검자.jpg`), 3자리 `%03d`, 쓸 수 없는 문자 `/ \ : * ? " < > |`·제어문자는 `_`로 치환, 공백·`_` 합침, 앞뒤 `_`·`.` 제거, 현장명 24자·점검자 16자·파일명 96자 제한.
- `FieldCounter`(SharedPreferences `field_counter_{scope}`) — 1부터 자동 증가, 저장 성공 시 +1, 사용자가 번호를 고치면 그 번호부터 이어서 증가, 그 사이 사용자가 바꾼 번호는 덮어쓰지 않음, 현장마다 새로 시작(기본)/전체 하나 선택, 1~999999 범위 보정.
- 메인 왼쪽의 작은 현장 필 `도립리 창고 · No.007`을 누르면 숫자 키패드 대화상자(`dialog_field_number.xml`)로 1초 수정(상단바 버튼 수 증가 없음, 384dp 상단바 자식 8개 유지).

### 2. 현장·폴더 자동 분류 (`util/PhotoStore.kt`, `core/FieldNaming.kt`)
- `PhotoStore.saveDateStamp(..., fileName, relativeDir)` 선택 인자 추가(기존 `subFolder`·평면 저장 계약 유지).
- 분류 기준 현장별(기본)·날짜별·점검자별·기본 앨범 → `DCIM/LINCAM/{분류}` (기본 앨범 = 기존 `Pictures/LogiScam`, 이때만 PRO 자동 폴더 정리 동작).
- `safeFileName`·`safeRelativeDir`로 `..`·경로 구분자·예약 문자·임의 루트 거부 시 기존 `LOGISCAM_<uuid>_stamp.jpg`·`Pictures/LogiScam`으로 폴백. Android 10+ MediaStore `RELATIVE_PATH`·9 이하 파일 저장 모두 지원.
- `현재 주소로 현장명 채우기` — 역지오코딩 주소 끝 토막(예: `도립리`)을 안전한 현장명으로 채움, 주소 없으면 안내.

### 3. 현장보드(표) 오버레이 (`core/FieldBoard.kt` 신규, `WatermarkConfig.showFieldBoard`, `WatermarkRenderer.drawFieldBoard`, `ui/WatermarkEditSheetUi.kt`)
- 스탬프 편집 시트 `현장보드(표)` 토글(`rowWmBoard`/`swWmBoard`, `wm_show_board`, 기본 OFF).
- `현장명 · 위치 · 내용 · 일자` 4줄(위치←주소/위경도 폴백, 내용←메모/템플릿 이름, 일자←`2027.01.04 (월)`, 빈 값 `-`, 4개 언어 라벨), 위쪽 가운데 반투명 다크 카드·얇은 흰 테두리·구분선, 사진 폭 비례·최대 높이 52% 자동 축소.
- `원본 보정 → 워터마크(보드 포함) 마지막 합성` 순서 유지, 미리보기 WYSIWYG. 기존 항목 토글 6개·`keyCode()` 6비트는 그대로 두어 v0.7.0 계약 유지, 동영상 `stampKey`에 보드 플래그 포함.

### 4. 현장 편의 3종 (`MainActivity.kt`, `util/FieldTts.kt`·`core/FieldTtsScript.kt` 신규, `ui/FieldSheetUi.kt`·`layout/sheet_field.xml` 신규)
- **볼륨키 촬영** — `dispatchKeyEvent`의 `KEYCODE_VOLUME_UP/DOWN`, 설정 기본 ON. 날짜 모드 + 시트 닫힘 + 터치 잠금 아님일 때만 키를 소비(동영상 모드·시트 열림·잠금 시 일반 볼륨 동작).
- **터치 잠금** — 오른쪽 스택 자물쇠 버튼(`ic_lock.xml`) → 전체 화면 오버레이 `길게 눌러 잠금 해제`(길게 누르면 해제, 잠금 중 볼륨키 촬영·뒤로가기 차단).
- **촬영 번호 TTS** — 설정 기본 OFF. 저장 성공 직후 앱 언어로 `촬영 번호 1` / `Photo number 1` / `拍摄编号 1` / `Зураг 1`. TTS가 언어를 지원하지 않으면(몽골어 등) 숫자만 fallback, init 실패는 조용히 무시, `onDestroy`에서 shutdown. Android 11+ 대비 매니페스트 `<queries>`에 `android.intent.action.TTS_SERVICE` 선언(권한 아님).

### 5. 안심 공유 (`core/ExifGpsSanitizer.kt`·`core/ShareSplit.kt` 신규, `util/ShareHelper.kt`)
- **EXIF GPS 제거(기본 ON)** — 공유 사본에서만 IFD0 GPS IFD 포인터(`0x8825`) 제거 + GPS IFD 표·값 0으로 삭제, 위치 태그가 있는 XMP APP1 구간 삭제. 리틀/빅 엔디언·비Exif·손상 입력 안전, 원본 배열 불변. 공유 사본만 캐시에 새로 써서 보내고 원본 저장 사진은 보존. 결과 시트 안내 1줄(`tvShareSafeNote`).
- **100장 분할 안내** — 100장 초과 시 `ceil(n/100)` 묶음, 100장 경계 정렬. 카톡 공유를 누르면 `100장씩 나누어 공유` 대화상자 → 현재 묶음(`N/M묶음, a–b장`) 안내 → 성공 시 다음 묶음 위치를 기억해 다시 누르면 이어서 전송, 마지막 묶음 후 초기화.
- GPS 제거는 다른 IFD 오프셋을 지키려고 TIFF 길이를 그대로 두고 GPS 값만 0으로 덮는 방식이라 파일 크기는 줄지 않음(좌표 데이터 자체는 제거). 위치 태그가 든 XMP 구간은 통째로 빠져 줄어듦.

### 6. 테스트·버전 (v0.8.0)
- `./gradlew testDebugUnitTest` **512/512 통과(실패 0, 61개 클래스)** — v0.7.0의 487개에 새 `V080FieldCamTest` 25개를 더했습니다(파일명·특수문자·길이·번호 파싱·분류 경로·주소→현장명, 카운터 증가·수정·범위, 설정 기본값·저장, 현장보드 4개 언어·빈 값, 보드 토글·stampKey, 렌더러 보드 픽셀·미리보기 일치, 편집 시트 보드 토글, PhotoStore 파일명·DCIM 분류·안전 폴백, TTS 문구, 현장 필·번호 수정 대화상자, 터치 잠금·볼륨키 소비, 더보기→현장 설정 저장, 384dp 4개 언어 칩 맞춤·상단바 유지, EXIF GPS 제거 LE/BE·XMP·손상 입력, ShareSplit·100장 분할 대화상자, 4개 언어 356키, 소스 계약). 기존 5개 테스트는 버전·키 수·저장 호출 인자만 갱신했습니다.
- 4개 언어 ko/en/zh-rCN/mn 각 **356키**(310 + 신규 46), `versionCode 26` / `versionName 0.8.0`, 패키지 `com.brinworks.logiscam`, 같은 debug 서명(SHA-256 `d9eb63cd296572cb160ae47272fe36066748da59feb5fa0cf4e365f2a5a52466`). 권한·SDK 변화 없음.
- 배포 APK: `docs/logiscam-v0.8.0.apk` — **43,837,578바이트**, SHA-256 `0175b2ca75e84391c1da1db692a09f5c5e23a5c59323f6c656a066308abb7c1f`, versionCode 26 / versionName 0.8.0.
- **미확인**: 브린폰(갤럭시 A33 5G) 실기기 테스트 미실행 — 실제 볼륨키 촬영·시트 열림 중 볼륨 동작, TTS 실제 발음·몽골어 숫자 fallback, 터치 잠금 길게 누르기 제스처(장갑·빗방울 환경), 실제 카톡 공유 EXIF GPS 제거·100장 분할 전송, MediaStore `DCIM/LINCAM/{분류}` 저장 위치·갤러리 표시, 고화질 12MP 현장보드 합성 속도·OOM, 4개 언어 보드 폰트 렌더(몽골어 키릴 포함). 단위 테스트(JVM·Robolectric 512/512)까지만 확인했습니다.
- **배포 완료(2027-01-01)**: `docs/logiscam-v0.8.0.apk`·`.sha256`·`docs/index.html`·README를 v0.8.0으로 갱신하고 GitHub Pages에 올렸습니다.

## v0.7.0에서 달라진 점 — 워터마크 편집 시트·항목 토글 6개·6종 템플릿·온디바이스 AI 스마트 보정 (배포 · versionCode 25)

대표님 승인(`"린캠 v0.7.0 GitHub Pages 배포랑 #마이카메라개발 슬랙 보고 진행해 주세요."`)으로 v0.7.0을 GitHub Pages에 배포했습니다. 앱 이름은 `린캠` 그대로입니다.

### 1. 워터마크 편집 시트 — 6칸 템플릿 격자·항목 토글 6개 (`core/WatermarkConfig.kt`·`ui/WatermarkEditSheetUi.kt` 신규, `layout/sheet_stamp.xml`, `util/WatermarkRenderer.kt`, `util/DateStampRenderer.kt`, `MainActivity.kt`)
- **항목 토글 6개**: `WatermarkItem` 6종(`LOGO`·`MEMO`·`DATE_TIME`·`SITE`·`ADDRESS`·`COORDINATES`) + `WatermarkConfig`(기본값은 v0.6.7과 동일: 메모·날짜/시간·현장명·주소 켜짐, 로고·좌표 꺼짐) + `WatermarkConfigStore`(SharedPreferences `wm_show_*` 6개 저장·로드).
- **편집 시트 개편**: 제목 `스탬프 편집`(4개 언어), 2열×3행 6칸 템플릿 격자, 항목 토글 6행(행 아무 곳이나 누르면 스위치 토글, 콜백 1회), 스탬프 크기 5단계, 메모·현장명 입력칸·미리보기·기존 ID 유지. 토글 변경 즉시 저장되고 뷰파인더 미리보기·시트 미리보기·동영상 녹화 스냅샷(`recConfig`)·날짜 촬영(`shotConfig`)에 반영됩니다.
- **렌더**: 로고는 `● LIN CAM`을 맨 위에 그리고(`WatermarkLayout.LOGO_RATIO=0.042`), 좌표는 따로 켰을 때만 주소 아래 한 줄(주소 폴백과 같은 문구면 중복 안 함). 블록 높이·자동 축소에 로고·좌표를 포함하며, 모두 끄면 아무것도 그리지 않습니다. 기본값은 v0.6.7과 픽셀 동일하고 `WatermarkPreviewView`는 저장본과 같은 `WatermarkRenderer.draw()`를 그대로 씁니다(WYSIWYG).

### 2. 6종 템플릿·4개 언어 310키 (`core/WatermarkTemplate.kt`, `values*/strings.xml`)
- 기존 `INBOUND_CHECK`(입고검수)·`WORK_DONE`(작업완료)·`DEFECT`(불량기록) 유지 + `COMMUTE`(출퇴근 / Clock in-out / 上下班 / Ирсэн·явсан)·`STUDY`(학습기록 / Study log / 学习记录 / Суралцсан бүртгэл)·`DAILY_MEAL`(일상·식단 / Daily & meal / 日常·饮食 / Өдөр тутам·хоол). `fromId()` 하위 호환 유지.
- ko/en/zh-rCN/mn에 새 키 22개를 같은 순서로 추가 → **4개 언어 모두 310키**(키 개수·순서·형식 지정자·`\n` 수 일치, 몽골어 새 키에 한글 0). `core/OsmAddress.kt` User-Agent 버전 표기 `LinCam-TimestampCamera/0.7.0`.

### 3. 온디바이스 AI 스마트 보정 (`core/PhotoEnhance.kt`·`util/PhotoEnhancer.kt`·`ui/EnhanceSheetUi.kt` 신규, `layout/sheet_export.xml`, `MainActivity.kt`)
- **모드 4종**: `OFF`(끄기)·`NATURAL`(자연스럽게)·`CRISP_DOC`(선명하게)·`VIVID_FOOD`(화사하게) — 4개 언어 라벨, `enhance_mode` 저장 키, 기본 OFF. 고른 모드는 저장되어 **다음 촬영부터** 적용됩니다.
- **분석**: 촬영 직후 256px 축소 사본으로 평균 밝기·어두운/밝은 비율·가운데/가장자리 밝기·역광 판정·권장 강도를 계산해 결과 시트에 안내합니다(역광/어두움/밝음/고름 + 평균 밝기·권장 강도).
- **보정**: 그레이월드 화이트밸런스(0.80~1.25 제한) → 채널 룩업(WB·노출·대비) → 채도 → 3×3 언샤프(행 단위) 순수 Kotlin 처리, 0~255 클램프, 검정·흰색·1×1·빈 배열 안전. 외부 통신·클라우드 생성형 AI 없음.
- **처리 순서**: `원본 분석 → 원본 보정 → 워터마크 마지막 → JPEG → 저장`(글자 번짐·왜곡 차단). OFF는 원본 그대로, 예외·OOM 시 원본 안전 반환.
- **결과 시트**: `AI 스마트 보정 · 온디바이스 · 오프라인` 라벨, 모드 칩 4개(누르면 저장·다음 촬영부터 적용 안내), `원본 ↔ 보정 비교` 스위치(원본 바이트 없으면 안내 후 꺼짐, 측정 사진에서는 숨김), 정직 문구(`클라우드 생성형 AI 아님`, `사진은 외부로 전송되지 않습니다`, `오프라인`, `온디바이스`).

### 4. 테스트·버전 (v0.7.0)
- `./gradlew testDebugUnitTest` **487/487 통과(실패 0, 60개 클래스)** — v0.6.7의 466개에 새 `V070WatermarkAiTest` 21개(토글 기본값·저장, 6종 템플릿 4개 언어, 4개 언어 310키, composer 토글·좌표 줄, 토글별 렌더러 픽셀·모두 끄면 원본 동일, 편집 시트 UI·384dp 4개 언어 라벨 맞춤, 보정 4모드 라벨·분석(역광/어두움/밝음)·WB·노출/대비/채도·극단 입력 안전, Bitmap 보정, 결과 시트 칩·비교 스위치·모드 저장, 384dp 상단바, 소스 계약)을 더했습니다.
- `versionCode = 25`, `versionName = "0.7.0"`, 패키지 `com.brinworks.logiscam`, 같은 debug 서명(SHA-256 `d9eb63cd296572cb160ae47272fe36066748da59feb5fa0cf4e365f2a5a52466`) — v0.6.7 위에 덮어쓰기 설치됩니다. 권한·SDK 변화 없음(광고·추적·결제 SDK 없음).
- 배포 APK: `docs/logiscam-v0.7.0.apk` — **43,768,652바이트**, SHA-256 `73631c032223b511607321526ca060da6076496d0d5879534a9d13e5deb62486`, versionCode 25 / versionName 0.7.0.
- **미확인**: 브린폰(갤럭시 A33 5G) 실기기 테스트 미실행 — 실제 카메라에서 6칸 템플릿·항목 토글 6개·미리보기 일치, 고화질 12MP에서 스마트 보정 처리 속도(3×3 언샤프 포함)·실제 OOM 여부, 보정 후 사진 화질·색감 현장 검수, 4개 언어 실기기 폰트 렌더(특히 몽골어 키릴 긴 라벨)는 미확인. 실제 Google Play Billing 미연동(PRO 안내 시트·미리보기 스위치뿐). 단위 테스트(JVM·Robolectric 487/487)까지만 확인했습니다.
- **배포 완료(2027-01-01)**: `docs/logiscam-v0.7.0.apk`·`.sha256`·`docs/index.html`·README를 v0.7.0으로 갱신하고 GitHub Pages에 올렸습니다.

## v0.6.7에서 달라진 점 — 몽골어(Монгол) 4번째 언어, zh-CN/mn OSM 주소 보완, 영문 주소 순서 수정 (배포 · versionCode 24)

대표님 승인(`"린캠 v0.6.7 GitHub Pages 배포랑 슬랙 보고 진행해 주세요."`)으로 v0.6.7을 GitHub Pages에 배포했습니다. 앱 이름은 `린캠` 그대로입니다.

### 1. 몽골어(`Монгол`) 4번째 언어 (`core/AppLanguage.kt`, `util/LocaleHelper.kt`, `ui/LanguageSheetUi.kt`, `layout/sheet_language.xml`, `values-mn/strings.xml` 신규)
- `AppLanguage.MONGOLIAN("mn", "Монгол", "MN")` 추가 — 상단바 언어 칩은 `한국어 / EN / 中文 / MN`, 언어 선택 시트는 4개 행(`한국어 · English · 中文 (简体) · Монгол`)이고 언어 전환 순환도 한→영→중→몽→한입니다.
- `values-mn/strings.xml` **288키** — ko/en/zh-rCN과 키 개수·순서·형식 지정자·줄바꿈이 모두 일치합니다. 화면 문구뿐 아니라 워터마크 3종·요일(`Даваа`…`Ням`/`Да`…`Ня`), 현장·시간 출처, 화질(`Өндөр`/`Стандарт`/`Хэмнэлттэй`), 기준물·내 손(`долоовор хуруу`/`алд`), 측정 변(`Өргөн`/`Гүн`/`Өндөр`), 모서리, PDF·CSV·ZIP·전·후 비교, 동영상 캡션, 카카오톡 공유 확인, 앱 이름, 안내 그림 라벨까지 몽골어로 바뀝니다.
- `LocaleHelper.localeFor(MONGOLIAN)`은 `mn-MN`을 쓰고, 언어를 바꿔도 촬영 목록·모드는 `retainedForLanguage`로 유지됩니다. 384dp 좁은 화면 상단바 여유는 ko 58.7dp · en 32.3dp · zh 20.7dp · **mn 23.3dp**(겹침 없음).

### 2. zh-CN·mn 무료 OSM Nominatim 보조 주소 조회 (`core/OsmAddress.kt`·`util/NominatimReverseFallback.kt` 신규, `util/LocationAddressProvider.kt`)
- **배경**: 실기기 zh-CN 화면에서 Google Geocoder가 한국 주소를 한자로 주지 않고 영문 로마자만 돌려주는 것을 확인했습니다.
- **동작**: `ko`·`en`은 기존 Google Geocoder만 씁니다(보조 조회 안 함). `zh-CN`은 Google 결과에 한자가 없을 때, `mn`은 키릴이 없을 때만 무료 OpenStreetMap Nominatim 역지오코딩을 한 번 더 부릅니다.
- **요청**: `https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=…&lon=…&accept-language=zh-CN|mn&zoom=14`, User-Agent `LinCam-TimestampCamera/0.6.7 (Android; contact: brinworks.dev)`(다른 서비스·제품 브랜드 이름 없음), 최소 간격 2초(공유 AtomicLong), 연결·읽기 타임아웃 각 3.5초. 외부 JSON 라이브러리 없이 순수 Kotlin 파서(`OsmAddress`)로 `address` 객체를 읽습니다.
- **폴백**: Nominatim 결과가 목표 문자(한자·키릴)를 담으면 채택, 실패·타임아웃·오프라인이면 기존 Google 결과, 둘 다 없으면 현재 언어 위경도(`Өргөрөг …, Уртраг …` / `纬度 …, 经度 …`)를 유지합니다. 캐시 키는 `mn-MN`입니다.
- **실제 OSM 응답 한계**: 공개 API로 모전리 좌표(37.30498, 127.47102)를 직접 조회 결과, `zh-CN`은 `京畿道 利川市 栢沙面 모전리`, `mn`은 `Кёнги аймаг, Ичонь, 백사면, 모전리`처럼 작은 단위(면·리)에 한국어 지명이 섞여 나옵니다. OSM에 해당 언어 지명이 없어서 생기는 데이터 한계이며, 코드로 번역을 지어내지 않습니다.

### 3. 영문 주소 순서 수정 (`core/AddressFormat.kt`)
- **증상**: zh-CN 실기기 화면에서 `Gyeonggi-do Icheon Mojeon-ri Baeksa-myeon`처럼 리가 면보다 먼저 찍힘.
- **원인**: `getAddressLine(0)` 영문 주소 한 줄은 서양식이라 작은 단위부터(`Mojeon-ri, Baeksa-myeon, Icheon-si, Gyeonggi-do`) 오는데, 순서 그대로 뒤에 붙임.
- **수정**: `AddressFormat.hierarchyRank`(도 0 · 시/군 1 · 구 2 · 읍/면 3 · 동/리 4 · 가 5)로 주소 한 줄 조각을 정렬하고 구성 요소 사이에도 제 자리에 끼워 넣음 → `Gyeonggi-do Icheon Baeksa-myeon Mojeon-ri`(중국어, 공백) / `Gyeonggi-do, Icheon, Baeksa-myeon, Mojeon-ri`(영어·몽골어, 쉼표). 한국어·중국어 기존 동작 회귀 없음.

### 4. 테스트·버전 (v0.6.7)
- `./gradlew testDebugUnitTest` **466/466 통과(실패 0, 59개 클래스)** — v0.6.6의 431개에 `V067MongolianAndOsmTest` 34개 + `AppLanguageTest` 1개를 더했습니다.
- `versionCode = 24`, `versionName = "0.6.7"`, 패키지 `com.brinworks.logiscam`, 같은 debug 서명(SHA-256 `d9eb63cd296572cb160ae47272fe36066748da59feb5fa0cf4e365f2a5a52466`) — v0.6.6 위에 덮어쓰기 설치됩니다. 권한 변화 없음(광고·추적·결제 SDK 없음).
- 배포 APK: `docs/logiscam-v0.6.7.apk` — **43,719,400바이트**, SHA-256 `685af43daa2f532b7203ca6217bf99037b25c7dec5d0036a8090428ba2fcca62`, versionCode 24 / versionName 0.6.7.
- **미확인**: 브린폰(갤럭시 A33 5G) 실기기 테스트 미실행, 실제 기기의 Google Geocoder가 zh-CN·mn 로캘로 주소를 한자·키릴로 돌려주는지 미확인(단위 테스트는 가짜 Geocoder 응답), 실기기에서 Nominatim 보조 조회 호출·표시 품질 미확인, 실제 OSM 응답의 면·리 한국어 혼재, 몽골어 현장 어휘 원어민 검수 미실행, 실제 Google Play Billing 미연동(PRO 안내 시트·미리보기 스위치뿐). 단위 테스트(JVM·Robolectric 466/466)까지만 확인했습니다.
- **배포 완료(2027-01-01)**: `docs/logiscam-v0.6.7.apk`·`.sha256`·`docs/index.html`·README를 v0.6.7으로 갱신하고 GitHub Pages에 올렸습니다.

## v0.6.6에서 달라진 점 — v0.6.5 PRO 구독 게이트, v0.6.6 주소 언어 불일치 수정 (배포 · versionCode 23)

대표님 승인(`"린캠 v0.6.5·v0.6.6 묶어서 GitHub Pages 배포랑 슬랙 보고 진행해 주세요."`)으로 v0.6.5·v0.6.6을 묶어 v0.6.6 단일 APK로 배포했습니다. 앱 이름은 `린캠` 그대로입니다.

### 1. v0.6.5 — PRO 구독 게이트 (`core/ProEntitlement.kt`·`ui/ProSheetUi.kt`·`layout/sheet_pro.xml` 신규, `MainActivity.kt`, `util/PhotoStore.kt`, `core/ExportPlan.kt`)
- **PRO 권한 모델**: `ProEntitlement` 인터페이스(`isPro`·`autoFolderEnabled`·`setTestPro`) + `LocalProEntitlement`(SharedPreferences `pro_preview` 기본 `false` = 무료, `pro_auto_folder` 기본 `true`). 결제·계정·서버 호출은 없습니다. 나중에 Google Play Billing을 붙일 때 이 구현만 교체합니다.
- **잠금 대상 5기능** `ProFeature`: `PDF_REPORT`(PDF 보고서) · `ZIP_BUNDLE`(ZIP 일괄 저장) · `CSV_EXPORT`(CSV 내보내기) · `BEFORE_AFTER`(전·후 비교 합성) · `AUTO_FOLDER`(자동 폴더 정리). `ProGate.allows/isLocked/guard`가 화면과 테스트의 단일 판정입니다.
- **상단 PRO 배지**: 언어 칩 오른쪽에 앰버 `PRO` 알약(`proBadgeSlot`·`tvProBadge`, 24dp·10sp, `bg_pro_pill.xml`). 누르면 PRO 안내 시트가 열립니다(무료·PRO 모두). 384dp 겹침 없음 — 제목·칩 여백 압축(패딩 12dp·칩 여백 6dp·마진 4/3/2dp), 오른쪽 아이콘 터치 영역 48→44dp, 3개 언어 실측 여유 ko 58.7dp · en 32.3dp · zh 20.7dp.
- **PRO 안내 시트**: 무료 vs PRO 2단 요약(무료: 날짜·시간·주소 스탬프 촬영, 언어 전환, 화질 3단계, 동영상 녹화, 기본 사진 측정, 촬영 목록 보기와 개별 공유 / PRO: 자동 폴더 정리, PDF 보고서, ZIP 일괄 저장, CSV 내보내기, 전·후 비교 합성), 월 `2,900원` · 연 `19,000원` · `7일 무료체험`, `출시 예정입니다. 지금은 Google Play 결제가 연동되지 않았습니다.`, 구독 버튼은 `Google Play 결제 연동 준비 중` 스낵만, 검수·실기기 테스트용 **PRO 상태 미리보기** 스위치(켜고 끄면 상단 배지·열린 결과 시트 배지 즉시 갱신).
- **무료 잠금 동작**: 촬영 결과 시트의 PDF·ZIP·CSV·전·후 비교 버튼 글자 끝에 작은 `PRO` 배지(`ProSheetUi.label`) → 누르면 실행 대신 이유 한 줄(`pro_gate_*`)이 적힌 PRO 안내 시트가 열립니다. PRO이면 배지 없이 기존과 같이 실행하고, 새 **CSV 저장** 버튼(`ExportPlan.csvName` + `SessionExportPlan.manifestCsv` → `Download/LogiScam/LINCAM_yyyyMMdd_HHmmss.csv`, MIME `text/csv`)이 동작합니다.
- **더보기 시트**: `PRO` 행 → PRO 안내 시트, `자동 폴더 정리` 행(무료면 `PRO` 표시와 함께 PRO 시트로, PRO면 스위치로 켜고 끔).
- **자동 폴더 정리(`ProFolderPolicy`)**: PRO이면 날짜 사진을 `Pictures/LogiScam/{yyyyMMdd}_{현장명}` 하위 폴더에 저장합니다(현장명이 없으면 `{yyyyMMdd}`, 경로 문자·예약 문자·제어 문자 제거, 공백은 `_`, 앞뒤 `_ . 공백` 제거, 최대 24자, `..`/`.` 같은 이름 불가). 무료이거나 스위치를 끄면 기존처럼 `Pictures/LogiScam` 평면 저장입니다.
- **문구**: 한국어·English·중국어 간체에 PRO 문자열 추가(같은 키 순서).

### 2. v0.6.6 — 주소 언어 불일치 수정 (`core/AddressFormat.kt`, `util/LocationAddressProvider.kt`, `MainActivity.kt`, `values-en/strings.xml`)
- **증상**: 상단 `EN`·시간·날짜는 영어인데 스탬프 주소만 `경기도 이천시 백사면 모전리` 한글로 나옴.
- **원인**: ① `LocationAddressProvider.geocodeSync`가 `Geocoder(appContext, Locale.getDefault())`로 기기 시스템 언어(ko_KR)를 사용 ② 캐시·재사용 조건(`canReuseCachedAddress`, `lastGeocoded*`, SharedPreferences)에 언어 구분이 없어 언어를 바꿔도 이전 언어 주소를 재사용 ③ `AddressFormat`이 중국어 간체 주소 조각을 버림.
- **수정**: ① `LocationAddressProvider(context, language)`가 `LocaleHelper.localeFor(language)` 로캘(`ko`/`en`/`zh-CN`)로 `Geocoder` 생성, 주소 다듬기도 같은 `language` 사용 ② 캐시에 언어 태그(`Snapshot.languageTag`, SharedPreferences `loc_lang_v1`) 저장 — 같은 언어·100m·10분일 때만 재사용, 언어가 다르거나 옛 캐시(태그 없음)면 주소를 버리고(좌표는 유지, 현재 언어 위경도 폴백) 새 언어로 다시 역지오코딩 ③ `AddressFormat` 중국어 간체(道·市·郡·区·省 / 面·邑·洞·里·街·村)·로마자 혼용 지원, 번호 붙임(`毛田里93`) 분리, 국가명 `韩国` 제거 ④ `MainActivity.ensureLocationStarted()`가 현재 앱 언어를 넘기고 언어가 다른 공급자는 `shutdown()` 후 재생성, 앱 언어 전환(`recreate()`) 뒤 `onResume`에서 새 언어로 즉시 재조회 ⑤ English 하단 탭 `mode_photo` `Photo measure` → `Measure`(도움말 머리말 포함)로 384dp 잘림 해소.

### 3. 테스트·버전 (v0.6.6)
- `./gradlew testDebugUnitTest` **431/431 통과(실패 0, 58개 클래스)** — v0.6.4의 406개에 `V065ProGateTest` 14개 + `V066AddressLocaleTest` 11개를 더했습니다.
- `versionCode = 23`, `versionName = "0.6.6"`, 패키지 `com.brinworks.logiscam`, 같은 debug 서명(SHA-256 `d9eb63cd296572cb160ae47272fe36066748da59feb5fa0cf4e365f2a5a52466`) — v0.6.4 위에 덮어쓰기 설치됩니다. 권한 변화 없음(광고·추적·결제 SDK 없음).
- 로컬 APK: `app/build/outputs/apk/debug/app-debug.apk` — **43,678,132바이트**, SHA-256 `320e23acb4691fb13febe0b2cdb9f34ae27e794a25a98ff823f3b8df233fb079`, versionCode 23 / versionName 0.6.6.
- **미확인**: 브린폰(갤럭시 A33 5G) 실기기 테스트 미실행, 실제 기기의 Google Geocoder가 English·zh-CN 로캘로 주소를 돌려주는지 미확인(단위 테스트는 가짜 Geocoder 응답), 실제 Google Play Billing 미연동(PRO 안내 시트·미리보기 스위치뿐), 중국어 현장 어휘 검수 미실행. 단위 테스트(JVM·Robolectric 431/431)까지만 확인했습니다.
- **배포 완료(2026-12-31)**: `docs/logiscam-v0.6.6.apk`·`.sha256`·`docs/index.html`·README를 v0.6.6으로 갱신하고 GitHub Pages에 올렸습니다.

## v0.6.4에서 달라진 점 — 중국어 간체·상단바 언어 선택 칩, 날짜 촬영 직후 결과 시트 자동 열림 제거 (배포 · versionCode 21)

대표님 지시로 v0.6.3(자동 열림 제거)과 v0.6.4(중국어 간체·언어 칩)를 묶어 v0.6.4 단일 APK로 배포했습니다. 앱 이름은 `린캠` 그대로입니다.

### 1. v0.6.3 — 날짜 촬영 직후 촬영 결과 시트 자동 열림 제거 (`MainActivity.kt`)
- 날짜 모드로 촬영한 뒤 `openExportSheet(focusShotId)`를 부르지 않고, 저장에 성공하면 스낵 `사진을 저장했습니다. 썸네일이나 장수 배지를 누르면 촬영 결과를 엽니다.`(`date_saved`)만 띄웁니다.
- 결과 시트는 썸네일(`btnThumb`)·장수 배지(`btnCountBadge`)를 눌렀을 때만 열립니다.
- 도움말 `help_usage_body`의 날짜 단락도 "썸네일이나 장수 배지를 누르면 열리는 촬영 결과 시트"로 고쳤습니다(한/영/중).
- 신규 테스트 `V063NoAutoExportTest` 5개.

### 2. v0.6.4 — 중국어(간체) 지원 (`values-zh-rCN/strings.xml` 신규, `core/AppLanguage.kt`, `util/LocaleHelper.kt`)
- 지원 언어가 `한국어` · `English` · `中文 (简体)` 3개가 됐습니다. 중국어 문자열은 한국어와 같은 키 **260개**를 모두 채웠고(형식 자리표시자·줄바꿈 수 일치, `language_option_ko`만 원어 표기), 워터마크의 요일·날짜·현장 줄, 기준물 이름·치수, 사진 측정 안내, CSV·공유 문구까지 중국어로 바뀝니다.
- `AppLanguage.CHINESE`(`zh`)는 `zh-CN`·`zh-Hans`·`zh-SG` 태그를 모두 중국어로 묶고, `LocaleHelper`가 `zh-rCN` 리소스를 씁니다. 저장한 언어가 있으면 시스템 언어보다 우선하고, 없으면 시스템 언어 → 한국어 순으로 고릅니다.
- 워터마크·내보내기·측정 요약 등 `language`를 받는 순수 Kotlin 함수들(`WatermarkTemplate`·`ExportPlan`·`PhotoMeasurement`·`ReferenceSpec`·`ShareConfirm` 등)에 중국어 분기를 더했습니다.

### 3. v0.6.4 — 상단바 언어 선택 칩 (`activity_main.xml` `btnLanguage`, `ui/LanguageSheetUi.kt`, `layout/sheet_language.xml` 신규)
- 화질 칩 바로 오른쪽에 현재 언어를 짧게 보여 주는 유리 필 칩(`한국어` / `EN` / `中文`)을 두었습니다. 누르면 언어 선택 시트(한국어 · English · 中文 (简体))가 열리고, 고르면 `LocaleHelper.save` 뒤 Activity만 다시 만들어 적용하며 **촬영 목록·미리보기 캐시·모드는 `retainedForLanguage`로 이어 갑니다**.
- 녹화·촬영 중(`isCaptureBusy`)에는 시트를 열지 않고 `녹화·촬영이 끝난 뒤에 언어를 바꿀 수 있습니다.` 안내만 띄웁니다.
- 384dp 좁은 화면에서 제목·화질 칩·언어 칩·오른쪽 아이콘 3개가 겹치지 않도록 영어 화질 칩은 `Quality`를 뺀 짧은 표기(`photo_quality_chip_compact` = `%1$s`)로 보여 줍니다(한국어·중국어는 `화질 %s`·`画质 %s` 그대로).
- 신규 `V064LanguageTest` 13개, `AppLanguageTest` 5→7개.

### 4. 테스트·버전 (v0.6.4)
- `./gradlew testDebugUnitTest` **406/406 통과(실패 0, 56개 클래스)** — v0.6.2 386개 + `V063NoAutoExportTest` 5 + `V064LanguageTest` 13 + `AppLanguageTest` 2.
- `versionCode = 21`, `versionName = "0.6.4"`, 패키지 `com.brinworks.logiscam`, 같은 debug 서명(SHA-256 `d9eb63cd296572cb160ae47272fe36066748da59feb5fa0cf4e365f2a5a52466`) — v0.6.2 위에 덮어쓰기 설치됩니다. 권한 변화 없음.
- 로컬 APK: `app/build/outputs/apk/debug/app-debug.apk` — **43,643,040바이트**, SHA-256 `1a291bb97d81106f1437bcc90e917f2eebd57f7f86aea08423bf2dc1a8b4c6eb`, versionCode 21 / versionName 0.6.4.
- **미확인**: 브린폰(갤럭시 A33 5G) 실기기 테스트 미실행, 중국어 현장 어휘 검수 미실행. 단위 테스트(JVM·Robolectric 406/406)까지만 확인했습니다.
- **배포 완료(2026-12-31)**: `docs/logiscam-v0.6.4.apk`·`.sha256`·`docs/index.html`·README를 v0.6.4로 갱신하고 GitHub Pages에 올렸습니다.

## v0.6.2에서 달라진 점 — 뒤로가기로 촬영 목록 초기화(v0.6.1), 워터마크 사진 1장만 저장 (배포 · versionCode 19)

### 1. v0.6.1 — 뒤로가기 = 촬영 목록 즉시 초기화 (`MainActivity.registerBackToResetCallback`, `core/BackResetPolicy.kt` 신규)
- 촬영 목록(이번 세션에 찍은 사진 묶음)이 있을 때 뒤로가기를 누르면 **확인 팝업 없이 목록을 즉시 비웁니다.** 스낵바 `촬영 목록을 초기화했어요. 기기 사진은 유지됩니다.` 안내. 기기에 이미 저장된 사진 파일(`Pictures/LogiScam`)은 그대로 두고, 앱도 종료하지 않습니다.
- 촬영·저장·녹화가 진행 중이면(`isCaptureBusy`) 작업을 보호하려고 뒤로가기를 무시하고 `촬영·저장이 끝난 뒤 다시 눌러 주세요.` 안내만 띄웁니다.
- 목록이 비어 있을 때만 기본 뒤로가기(앱 종료)로 넘어갑니다.
- 순수 Kotlin 정책 `BackResetPolicy.decide(busy, sessionEmpty)` → `IGNORE_BUSY` / `CLEAR_SESSION` / `EXIT`. `목록 초기화` 버튼(v0.5.2)과 같은 `clearCurrentSession()`을 씁니다.
- 문자열 추가(한/영): `back_reset_cleared`, `back_reset_busy`.
- 신규 테스트 `V061BackResetTest` 9개: 정책 3분기·진행 중 보호·빈 목록 종료·목록 초기화·문자열 계약.

### 2. v0.6.2 — 날짜(워터마크) 사진은 갤러리에 1장만 저장 (`util/PhotoStore.kt`, `MainActivity.kt`)
- 날짜 모드 촬영 시 갤러리(`Pictures/LogiScam`)에 **워터마크를 구운 사진 1장(`LOGISCAM_<UUID>_stamp.jpg`)만** 저장합니다. `PhotoStore.saveDatePair` → `PhotoStore.saveDateStamp`로 바꿔 원본 파일(`_original.jpg`)은 아예 만들지 않습니다(Android 10+ MediaStore·Android 9 이하 파일 경로 둘 다 1장).
- 원본 미리보기용 바이트는 앱 메모리(`originalBytes`)에만 두고, `SessionShot.hasOriginal = false`(결과 시트의 원본은 기기 파일이 아님).
- 저장 실패 안내: `원본과 사본을 모두 저장하지 못했습니다…` → `워터마크 사진을 저장하지 못했습니다. 저장 공간을 확인한 뒤 다시 시도해 주세요.`(영문 동일 취지).
- 신규 테스트 `V062StampOnlyTest` 5개: 워터마크 1장만 저장(`_stamp.jpg`)·원본 미저장·파일 이름·실패 안내 계약.

### 3. 테스트·버전 (v0.6.2)
- `./gradlew testDebugUnitTest` **386/386 통과(실패 0, 54개 클래스)** — v0.6.0 372개 + `V061BackResetTest` 9 + `V062StampOnlyTest` 5.
- `versionCode = 19`, `versionName = "0.6.2"`, 패키지 `com.brinworks.logiscam`, 같은 debug 서명 — v0.6.0 위에 덮어쓰기 설치됩니다. 권한 변화 없음.
- 로컬 APK: `app/build/outputs/apk/debug/app-debug.apk` — **43,622,465바이트**, SHA-256 `2703421bb581b9aada0796859c0e76324d31bb059614682818cf29f26b1ffd40`, versionCode 19 / versionName 0.6.2.
- **브린폰 실기기 미검증**: v0.6.1 뒤로가기 목록 초기화·진행 중 안내·빈 목록 종료, v0.6.2 갤러리에 `_stamp.jpg` 1장만 생기는지·원본 미리보기·결과 시트(PDF·ZIP·카톡)는 브린폰(갤럭시 A33 5G)에서 아직 실행하지 않았습니다.
- **배포 완료(2026-12-31)**: `docs/` 설치 페이지·GitHub Pages를 v0.6.2로 갱신했습니다(`docs/logiscam-v0.6.2.apk`·`.sha256`·`docs/index.html`).

## v0.6.0에서 달라진 점 — 위치 ON 크래시 수정(v0.5.4 포함), AR 줄자 모드 제거 (배포 · versionCode 17)

대표님 지시 `"AI 줄자는 접어. 삭제하고."`에 따라 린캠에서 AR 줄자 모드를 일체 삭제했습니다. v0.5.4의 위치 서비스 크래시 수정도 이 버전에 포함됩니다.

### 1. 삭제한 파일 (15개)
- 소스: `ARMeasureActivity.kt`, `ui/ArMeasureView.kt`(ArOverlayPainter 포함), `util/ArBackgroundRenderer.kt`, `util/ArSnapshot.kt`, `core/ArMeasure.kt`, `core/ArTrackingPolicy.kt`
- 리소스: `res/layout/activity_ar_measure.xml`, AR 전용 drawable 5종(`bg_ar_state_card`·`bg_ar_tool`·`bg_ar_tool_primary`·`bg_ar_unsupported_card`·`bg_ar_value`), `Theme.LogiScam.Ar`, `color/bg_ar`, AR 전용 문자열(`mode_ar`, `ar_*` 한/영 전부, `ar_help_title`·`ar_help_body` 포함)
- 테스트: `ArMeasureTest.kt`, `core/ArTrackingPolicyTest.kt`, `ArMeasureActivityLayoutTest.kt`

### 2. 메인 화면·도움말 (`MainActivity.kt`, `activity_main.xml`, `strings.xml`·`values-en/strings.xml`)
- 하단 모드 세그먼트를 **`동영상 | 날짜 | 사진 측정` 3탭**으로 정리합니다(세 탭 같은 가중치 1). `btnModeAr`·`openArRuler()`·`arLauncher`·`RESULT_SWITCH_TO_PHOTO` 처리·`styleSegmentButton(btnModeAr, …)`를 제거했습니다.
- `help_usage_body`(도움말 · 사용법)에서 AR 단락을 빼고 `날짜 / 동영상 / 사진 측정` 세 단락만 남겼습니다. 기준물 안내·첫 실행 안내 문구에는 원래 AR 언급이 없어 그대로입니다.

### 3. 매니페스트·의존성 (`AndroidManifest.xml`, `app/build.gradle.kts`, `themes.xml`, `colors.xml`)
- 삭제: `<uses-feature android.hardware.camera.ar required=false>`, v0.4.3에서 ARCore 권장으로 넣었던 `glEsVersion 0x00020000 required=true`, `<meta-data com.google.ar.core value="optional">`, `.ARMeasureActivity` 선언, `Theme.LogiScam.Ar`, `color/bg_ar`.
- `implementation("com.google.ar:core:1.45.0")` 제거. 다른 사용처가 없어 APK에서 ARCore 자바 라이브러리와 관련 dex가 빠졌습니다(확인: APK 엔트리·dex 7개에 `com/google/ar/core`·`ARMeasureActivity` 없음). **APK 44,191,125 → 43,621,385바이트(−569,740바이트, 약 556KB 감소).**
- 권한 변화 없음(`CAMERA`, `RECORD_AUDIO`, `WRITE_EXTERNAL_STORAGE(maxSdk 28)`, `ACCESS_NETWORK_STATE`, `INTERNET`, `ACCESS_COARSE_LOCATION`·`ACCESS_FINE_LOCATION` 그대로). 서명도 같은 `debug.keystore`(SHA-256 `d9eb63cd296572cb160ae47272fe36066748da59feb5fa0cf4e365f2a5a52466`)로 덮어쓰기 업데이트됩니다.

### 4. 테스트·버전 (v0.6.0)
- `./gradlew testDebugUnitTest --offline` **372/372 통과(실패 0, 52개 클래스)** — v0.5.4 395개에서 AR 테스트 27개 삭제(`ArMeasureTest` 13·`ArTrackingPolicyTest` 8·`ArMeasureActivityLayoutTest` 4·`UiLayoutContractTest`에서 AR 레이아웃 계약 2) + 신규 `V060RemoveArTest` 4개.
- 갱신: `V050VideoLayoutTest` — 3탭 순서·가중치·384dp 폭 글자 맞춤 테스트 이름/기대값, 버전 `0.6.0`·`versionCode 17`. `UiLayoutContractTest`·`MainActivitySmokeTest`·`V052PreviewTest`·`V050VideoPreviewTest`에서 `btnModeAr` 참조 제거.
- 신규 `V060RemoveArTest`(4개): ① 3탭만 존재·AR 탭 없음 ② AR 문자열·레이아웃 리소스 `getIdentifier == 0` ③ 매니페스트에 `ARMeasureActivity`·`com.google.ar.core` 메타데이터 없음, 권한 유지 ④ `help_usage_body`에 AR·줄자 없음.
- `versionCode = 17`, `versionName = "0.6.0"`.
- 로컬 APK: `app/build/outputs/apk/debug/app-debug.apk` — **43,621,385바이트**, SHA-256 `3130f489066752660a88ded77069643b2d6a765498ac1df79ca6be28582efafc`, versionCode 17 / versionName 0.6.0.
- **브린폰(갤럭시 A33 5G · SM-A336N · Android 16) 실기기 검증**: v0.5.4 위에 v0.6.0 덮어쓰기 설치(Drive 경유, `logiscam-v0.6.0.apk`) → `더보기`에 `앱 정보 v0.6.0` 확인. ① 하단 모드 탭 3개(`동영상`·`날짜`·`사진 측정`)만 표시, AR 탭 없음 ② `날짜` 모드 촬영 → `촬영 결과` 시트(워터마크본·PDF/ZIP/카톡) 정상 ③ `사진 측정` 모드 → 촬영 후 `사이즈 측정` 화면(1·2·3단계·기준물 칩) 정상 ④ `동영상` 모드 → 촬영 00:06 → `동영상 저장 완료`(`LINCAM_20261230_195500.mp4`, 0.2MB, `Movies/LogiScam`) 정상 ⑤ `도움말 · 사용법` 본문에 AR 언급 없음. (야간·천장 촬영이라 미리보기 화면은 어둡게 보임 — v0.5.4 검증 때와 같은 조건)
- 스크린샷: `work/lincam/tmp/v060_01_date.jpg`(날짜·3탭), `v060_02_photo.jpg`(사진 측정), `v060_03_video.jpg`(동영상), `v060_04_help.jpg`(사용법 시트), `v060_05_final.jpg`(최종 날짜 화면).
- **배포 완료(2026-12-30)**: `docs/` 설치 페이지·GitHub Pages를 v0.6.0으로 갱신했습니다(`docs/logiscam-v0.6.0.apk`·`.sha256`·`docs/index.html`).

## v0.5.4에서 달라진 점 — 위치 서비스가 켜진 기기의 실행 직후 크래시 수정 (v0.6.0에 포함 배포 · versionCode 16)

### 원인 (브린폰 실기기 스택으로 확정)
- 위치 서비스(설정의 `위치` 스위치)가 **켜진** 기기에서 린캠을 열면 10~30초 뒤 앱이 종료됐습니다. 삼성 대화상자: `린캠의 캐시 파일을 삭제할까요? 린캠에 버그가 있어 앱을 종료했습니다.`
- 스택: `java.lang.NullPointerException: Parameter specified as non-null is null: method com.brinworks.logiscam.util.LocationAddressProvider$requestSingleUpdate$1.accept, parameter location` → `LocationAddressProvider.kt:209` → `android.location.LocationManager$GetCurrentLocationTransport$1.operate` → `ActivityThread.main`(메인 스레드).
- `LocationManager.getCurrentLocation(...)`은 위치를 받지 못하면(시간 초과·공급자 꺼짐) **`Consumer.accept(null)`을 부릅니다.** v0.5.3은 `override fun accept(location: Location)`으로 널 불가 타입을 받아, Kotlin이 넣는 널 검사에서 NPE가 나 메인 스레드가 종료됐습니다. 위치 스위치가 꺼진 기기(브린폰 초기 상태)에서는 위치 공급자를 시작하지 않아 이 콜백이 오지 않았습니다.

### 수정 (`util/LocationAddressProvider.kt`, `util/CurrentLocationConsumer.java` 신규)
- `getCurrentLocation` 콜백을 **Java**로 둔 `CurrentLocationConsumer`(`Consumer<Location>`, `accept(Location)`에서 `null`이면 조용히 무시)로 바꿔 Kotlin 널 검사 NPE를 없앴습니다.
- 위치가 있을 때만 `LocationAddressProvider.onCurrentLocation(location)`(내부 try/catch) → `handleLocation`으로 넘깁니다.
- 함께: `Geocoder.GeocodeListener.onGeocode(addresses)`(바인더 스레드 콜백)도 try/catch로 감싸 예외가 새지 않게 했습니다.
- 회귀 테스트 `util/V054CrashFixTest`(3개): ① `Consumer.accept(null)` 예외 없음 ② `onCurrentLocation(null)` 무시 ③ 실제 위치는 스냅샷 갱신.

### 테스트·버전 (v0.5.4)
- `./gradlew testDebugUnitTest --offline` **395/395 통과** (v0.5.3 392 + 신규 3).
- `versionCode = 16`, `versionName = "0.5.4"`, 같은 debug 서명 — v0.5.3 위에 덮어쓰기 업데이트됩니다. 패키지명·권한 변화 없음.
- 로컬 APK: `app/build/outputs/apk/debug/app-debug.apk` — **44,191,125바이트**, SHA-256 `4352924b2a636e55793b3df6aedf92782131488c56317605fb053b580f9e24f0`, versionCode 16 / versionName 0.5.4. (`docs/` 설치 페이지·GitHub Pages는 그때 v0.5.3 그대로였고, 이후 v0.6.0에 포함해 배포)
- 브린폰 실기기 검증: 위치 서비스 ON 상태에서 v0.5.4 설치·실행 크래시 없음, 첫 화면·날짜/사진 측정/동영상/AR 전환·촬영·화질 시트 정상.

## v0.5.3에서 달라진 점 — 뷰파인더·스탬프 1:1 일치, 도립리 주소, 사진 화질 3단계 (커밋 `aa27252`, versionCode 15)

### 1. 뷰파인더 = 저장 사진 비율·화각 1:1 (`core/PhotoFrame.kt`, `layout/activity_main.xml`, `MainActivity.applyViewfinderFrame`)
- 저장 사진(ImageCapture 4:3 → 세로 3:4)과 같은 비율의 뷰파인더 프레임을 상단바와 하단 독 사이에 가장 크게 가운데 정렬합니다. 프레임 밖은 검은 여백입니다.
- 미리보기(`Preview`)와 촬영(`ImageCapture`) 모두 `AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY`로 4:3 센서 프레임을 씁니다. 이전에는 화면 전체를 `FILL_CENTER`로 채워 중앙 부분만 확대돼 보였습니다.
- 격자·수평계·사진 측정 네 모서리 브래킷(`CameraOverlayView.frameRect`)도 같은 프레임 안에 그립니다.

### 2. 스탬프 미리보기 = 저장 스탬프 1:1 (`WatermarkPreviewView` 배치)
- 스탬프 미리보기 뷰를 같은 3:4 프레임 크기·위치로 맞춰 `WatermarkRenderer.draw`가 저장 사진과 같은 비율(폭·높이) 기준으로 그려집니다. 왼쪽 3.5% 여백, 아래 3.5% 여백, 큰 시계 11.5% W, 파란 세로바 0.5% W, 주소 줄 3.0% W가 프리뷰와 저장 사진에서 같은 정규화 좌표로 겹칩니다(Robolectric 비교 테스트 ±1% 이내).
- 동영상 모드 미리보기는 기존처럼 전체 화면 TextureView + 하단 독 높이 여백을 유지합니다.

### 3. 주소에 리(도립리)까지 (`core/AddressFormat.kt`, `util/LocationAddressProvider.kt`)
- `Geocoder.getAddressLine(0)` 원문을 `AddressFormat.Parts.addressLine`으로 함께 받아, 구성 요소에 리가 빠졌을 때(예: `subLocality=백사면`, `thoroughfare=이여로`) 주소 한 줄에서 읍·면·동·리 조각만 보탭니다. 예: `대한민국 경기도 이천시 백사면 도립리 93` → `경기도 이천시 백사면 도립리`.
- 번지·도로명·우편번호·국가명·`A동` 같은 동·호수 조각은 버리고, 도로명 조각(`도립리길`)은 리로 착각하지 않습니다. 구성 요소가 모두 비어도 주소 한 줄만으로 시·도·시·군·구·읍·면·동·리까지 만듭니다.
- 주석의 `도림리` 오타를 `도립리`로 고쳤습니다.

### 4. 사진 화질 3단계 (`core/PhotoQuality.kt`, `util/PhotoEncoder.kt`, `layout/sheet_photo_quality.xml`, `ui/PhotoQualitySheetUi.kt`)
- **고화질** 원본 해상도(카메라 최대 4:3) · JPEG 95 / **표준**(기본) 최대 2560px · JPEG 85 / **절약** 최대 1920px · JPEG 72.
- 상단바 앱 이름 옆 유리 칩에 현재 화질(`화질 표준`)이 짧게 보이고, 누르면 화질 선택 시트가 열립니다. `⋮` 더보기 시트에도 `사진 화질` 행을 넣었습니다. 선택값은 `SharedPreferences("logiscam")`의 `photo_quality`에 이름(HIGH/STANDARD/ECONOMY)으로 저장됩니다.
- 촬영 해상도는 ImageCapture에 `8000×6000`(고화질·기기 최대)/`2560×1920`(표준)/`1600×1200`(절약) 4:3을 요청하고, 그래도 상한을 넘으면 저장 전에 비율을 유지해 줄입니다. JPEG 품질은 저장본·워터마크 없는 원본 모두 95/85/72로 맞춥니다(고화질 원본은 카메라가 준 JPEG 바이트 그대로).
- 화질을 바꾸면 카메라를 다시 붙이며 직전 줌 배율을 이어 갑니다. 사진 측정 모드에도 같은 촬영 화질이 쓰입니다(절약도 이전 기본 1600×1200 요청과 같은 수준이라 정확도가 낮아지지 않음).

### 5. 테스트·버전 (v0.5.3)
- `./gradlew testDebugUnitTest --offline` **392/392 통과(실패 0, 53개 클래스)** — v0.5.2 366개 + 신규 26개(`PhotoFrameTest` 5·`PhotoQualityTest` 5·`AddressFormatTest` +4·`V053FeaturesTest` 7·`V053PreviewTest` 5).
- `versionCode = 15`, `versionName = "0.5.3"`, 같은 debug 서명(`CN=Android Debug`, SHA-256 `d9eb63cd296572cb160ae47272fe36066748da59feb5fa0cf4e365f2a5a52466`) — v0.5.2 위에 덮어쓰기 업데이트됩니다. 패키지명·권한 변화 없음(광고·추적·결제 SDK 없음).
- 배포 APK: `app/build/outputs/apk/debug/app-debug.apk` = `docs/logiscam-v0.5.3.apk` — **44,331,703바이트**, SHA-256 `9bf7cf9598b0bf055656eede390cdf62a31f520a2f70e53bbc2231a76cbc12b2`, versionCode 15 / versionName 0.5.3. (`docs/index.html` 설치 페이지·GitHub Pages 갱신, `docs/logiscam-v0.5.3.apk.sha256` 포함)
- 미리보기 PNG(`work/lincam/tmp/v053_robolectric/`): `v053_01_preview_frame.png`(3:4 뷰파인더 + 스탬프 미리보기 + `화질 표준` 칩), `v053_02_saved_photo_dorip.png`(1368×1824 저장 사진, `경기도 이천시 백사면 도립리`), `v053_03_compare_preview_saved.png`(프리뷰 vs 저장 1:1 비교), `v053_04_photo_quality_sheet_standard.png`·`v053_05_photo_quality_sheet_economy.png`(화질 선택 시트), `v053_06_preview_high_quality_chip.png`(`화질 고화질` 칩).
- **실기기 미검증**: 실제 카메라 Preview가 4:3으로 열려 3:4 프레임에 크롭 없이 꽉 차는지, `PreviewView`(SurfaceView)를 작은 프레임으로 옮겼을 때 미리보기·줌·촬영 구도가 저장 사진과 1:1인지, 우측 줌 스택·격자·수평계가 프레임과 겹치지 않는지, Geocoder `getAddressLine(0)` 원문에서 `도립리`가 실제로 붙는지, 고화질(1200만 화소급) 촬영 뒤 저장 속도·메모리(앱이 죽지 않는지), 화질을 바꿀 때 카메라 재연결·줌 유지, 화질별 실제 파일 용량은 브린폰·대표님 폰 실기기 확인이 필요합니다.

## v0.5.1 · v0.5.2에서 달라진 점 — 주소 스탬프·목록 초기화·동영상 0.6× 초광각·측정 3단계 컨트롤 개편

### v0.5.2 — 스탬프 주소, 목록 초기화, 동영상 0.6× (커밋 `a6ab190`, versionCode 14)

#### 1. 사진·동영상 스탬프 맨 아래 — 시간 기준 줄 제거, 주소 표시 (`core/AddressFormat.kt`·`WatermarkTemplate.kt`·`WatermarkLayout.kt`, `util/LocationAddressProvider.kt`)
- 스탬프 맨 아래의 초록색 `● 시간 기준 · …` 줄을 빼고 그 자리에 **행정구역 주소**를 찍습니다. 번지·도로명 없이 시·군·구 + 읍·면·동·리까지만 남긴 `경기도 이천시 백사면 도림리` 꼴(영어 `Icheon-si, Baeksa-myeon, Dorim-ri` 꼴)입니다.
- 위치는 `LocationAddressProvider`가 받아 `Geocoder`로 역지오코딩합니다. 위치 최대 5분 신선도, 주소 캐시 30분, 같은 동네 100m 이내·10분 안이면 직전 역지오코딩 결과 재사용, 실패 후 30초 재시도 제한.
- 인터넷이 없거나 역지오코딩이 실패하면 위경도 폴백(`위도 37.40712, 경도 127.53959`), 위치가 없으면 주소 줄을 아예 그리지 않습니다.
- 시간 출처(`timeSource`)·시계 경고는 화면 스탬프 줄에서만 빠지고 **PDF·CSV의 `시간 출처` 열과 AR 측정 사진 푸터에는 그대로** 남습니다.
- 권한 추가(`AndroidManifest.xml`): `INTERNET`(Geocoder 역지오코딩 전용), `ACCESS_COARSE_LOCATION`·`ACCESS_FINE_LOCATION`(주소 스탬프 전용). 위치를 거부해도 촬영·저장은 정상이고 주소 줄만 빠집니다. 광고·추적·결제 SDK 없음.

#### 2. 촬영 결과 시트 — `목록 초기화` (`sheet_export.xml`, `MainActivity.kt`)
- 헤더에 `목록 초기화` 버튼. 확인 다이얼로그 `현재 촬영 목록 N장을 비우시겠습니까? 기기에 이미 저장된 사진 파일은 삭제되지 않습니다.` → `비우기`/`취소`.
- 비운 뒤 스낵바 `촬영 목록을 비웠습니다. 저장된 사진 파일은 그대로 남아 있습니다.` **갤러리(기기)에 이미 저장된 파일은 삭제하지 않습니다.**

#### 3. 동영상 `0.6×` 초광각 (`core/VideoZoomModel.kt`, `util/VideoModeController.kt`)
- ① 논리 멀티카메라 배율(Android 11+, `CONTROL_ZOOM_RATIO_RANGE` 최솟값 < 1): 같은 카메라에서 `CONTROL_ZOOM_RATIO=0.6` — **녹화 중에도 전환**.
- ② 초광각 물리 카메라가 따로 있는 기기: `0.6×` 탭 시 초광각 카메라를 다시 엶 — **대기 중에만 전환**, 녹화 중에는 `녹화 중에는 0.6×와 1× 사이에서 카메라를 바꿀 수 없습니다.` 안내.
- ③ 둘 다 없으면 `0.6×` 칩을 숨기고 1×~크롭 줌만 사용.

#### 4. 테스트·버전 (v0.5.2)
- `./gradlew testDebugUnitTest` **366/366 통과(실패 0, 49개 클래스)** — v0.5.1 339개 + v0.5.2 신규 27개(`AddressFormatTest` 7·`VideoZoomModelTest` 6·`V052PreviewTest` 6·`V052FeaturesTest` 3·기존 테스트 확장 5).
- `versionCode = 14`, `versionName = "0.5.2"`, 같은 debug 서명(`CN=Android Debug`, SHA-256 `d9eb63cd296572cb160ae47272fe36066748da59feb5fa0cf4e365f2a5a52466`) — v0.5.0 위에 덮어쓰기 업데이트됩니다.
- 배포 APK: `app/build/outputs/apk/debug/app-debug.apk` = `docs/logiscam-v0.5.2.apk` — **44,182,913바이트**, SHA-256 `33486753d8962e62590a6c1bc5c567f770aff0a5a8681f716cc2b0493b3438ef`, versionCode 14 / versionName 0.5.2.
- **실기기 미검증**: GPS/주소 변환 속도와 리 표기 정확도, 갤럭시 실기기 `0.6×` 화각 전환·녹화 중 전환 여부, 삼성 폰트 폭에서 값 칸·알약 배지·기준물 한 줄이 잘리지 않는지, 앱 강제 종료 후 목록 초기화 동작은 브린폰·대표님 폰 실기기 확인이 필요합니다.

### v0.5.1 — 사이즈 측정 3단계 컨트롤 개편 (커밋 `26169fc`, versionCode 13)
- 값 칸(가로/세로/높이) 숫자 누락 버그 수정: `약 16.0`을 한 줄에 넣어 14sp 최소 배율로도 넘어 잘리던 것을 `약`·숫자·단위 분리 + autosize 24→9sp로 바꿔 `123.4 cm`까지 한 줄에 표시.
- 중앙 대형 토스트 제거 → 사진 영역 위쪽 작은 알약 배지(2.6초 자동 숨김, 터치 안 가로챔).
- 3단계 기준물 칩을 `기준 내 손 (검지) · 7.5 cm [변경]` 한 줄로 접고 머리글을 숨김(360×740dp에서 사진 캔버스 207 → 약 312dp).
- 가로/세로/높이 칸 탭 = 활성 축 전환, 한 번 더 탭 = 그 변부터 다시 재기, 높이 건너뜀 상태에서 높이 칸 탭 = 건너뛰기 해제.
- `MeasureView` 핀치 줌 1~6×·두 손가락 패닝·확대 시 한 손가락 패닝·`1×` 리셋, 핸들 터치 44dp, 돋보기 100dp·3배·십자선 가운데 구멍.
- 테스트 317 → 339 (`V051MeasureControlsTest` 8·`MeasureFlowSideFocusTest` 12·`LinearScaleMeasureTest` +2). 권한 목록 변경 없음.

## v0.5.0에서 달라진 점 — 동영상 타임스탬프 녹화

### 1. 하단 모드 4탭 `동영상 | 날짜 | 사진 측정 | AR 줄자` (`layout/activity_main.xml`, `MainActivity`)
- `동영상` 탭을 새로 넣었습니다. 동영상 모드에서는 CameraX 미리보기를 내리고 `TextureView`(Camera2 직접 미리보기) 위에 기존 `WatermarkPreviewView`를 겹쳐 WYSIWYG로 보여 줍니다.
- **빨간 녹화 원 버튼**(`VideoShutterButton`, 72dp) → 녹화 중에는 **빨간 둥근 정지 사각형**으로 바뀝니다. 시작/마무리 중에는 사진 셔터처럼 `#2F6FEB` 270° 아크를 그립니다.
- **일시정지/재개 버튼**(`btnVideoPause`): 녹화 중에는 스탬프 편집 버튼 자리에 일시정지(`∥`) 또는 계속(`▶`) 버튼이 뜹니다. 스탬프는 녹화 시작 시점 값으로 고정되고, 녹화 중에는 편집 버튼이 숨습니다.
- **경과 시간 `MM:SS` 배지**(`tvRecElapsed`, 상단 가운데, 빨간 점 + `00:12`), **화질 칩**(`btnVideoQuality`, 우상단 유리 알약 `540P`/`720P`/`1080P`, 로컬 저장 `video_quality`, 기본 720P). 녹화 중에는 화질 칩이 45%로 흐려지고 탭해도 바꿀 수 없습니다.
- 오른쪽 세로 투명 스택의 줌(동영상은 Camera2 크롭 줌 범위 1x~maxDigitalZoom만 표시), 격자, 손전등, 전/후면 전환은 그대로 공유합니다. 동영상 모드 필터는 없습니다.

### 2. 영상 프레임에 실시간으로 구워지는 스탬프 (`util/VideoRecorderEngine.kt`, `VideoModeController.kt`)
- **파이프라인**: Camera2 세션(출력 2개: TextureView 미리보기 + 엔진 입력 SurfaceTexture) → **SurfaceTexture(OES) → EGL/OpenGL ES 2.0 → MediaCodec 입력 Surface**.
  - 한 GL 패스에서 카메라 텍스처(SurfaceTexture 변환 행렬 적용) 위에 워터마크 텍스처를 `GL_ONE / GL_ONE_MINUS_SRC_ALPHA`로 합성합니다.
  - 워터마크는 `WatermarkTextureLayout`(텍스처 폭 = 프레임 폭, 높이 = 폭의 62%를 프레임 맨 아래에 크롭) + `VideoWatermarkTexture`(캔버스를 `-(H-텍스처높이)`만큼 옮겨 `WatermarkRenderer.draw(canvas, W, H, …)` 그대로 호출)로 사진 스탬프와 같은 위치·비율·색(메모 위 · 큰 시계 + 파란 세로바 + 날짜/요일 두 줄 · 현장명 · 시간 기준 줄 · 초 없음 · 5단계 글자 크기)을 유지합니다. 사진 렌더러와 픽셀이 사실상 같은지 Robolectric NATIVE 테스트로 확인했습니다(샘플링 230,400픽셀 중 1,313개가 알파 블렌딩 반올림으로 1비트 차이).
  - **화질**: 세로 프레임 기준 540P(540×960), 720P(720×1280), 1080P(1080×1920). 카메라 버퍼는 `VideoSizeChooser`가 같은 16:9 후보 중 목표 이상·최소 면적을 고르고, 인코더는 H.264(비트레이트 4/8/16 Mbps, 30fps, I프레임 1초)·AAC-LC 44.1kHz 모노 128kbps로 `MediaMuxer`에 합칩니다.
  - **워터마크 갱신**: 녹화 중 250ms마다 경과 배지를 갱신하고, 스탬프 표시 내용(분·날짜·요일·메모·현장명·시간 기준·크기·언어)을 `WatermarkComposer.stampKey`로 비교해 **분이 넘어갈 때만** 텍스처를 다시 그려 GL에 올립니다. 메모·현장명·글자 크기는 녹화 시작 시점 값 고정입니다.
  - **일시정지/재개**: `RecordingTimeline`(순수 Kotlin 상태기계, IDLE→RECORDING⇄PAUSED→FINISHING)이 일시정지 동안의 시간을 누적 오프셋으로 빼고 경과를 계산합니다. 일시정지 중에는 GL 프레임·소리 샘플을 넣지 않고, PTS는 `eglPresentationTimeANDROID`로 경과 ms × 1,000,000 ns를 넣어 재개할 때 타임스탬프가 건너뛰지 않습니다.
  - **무음 fallback**: `RECORD_AUDIO` 권한이 없거나 `AudioRecord`를 열지 못하면 영상만(무음) 녹화합니다. 처음 한 번만 안내합니다. 마이크 권한 거부는 녹화를 막지 않습니다.
  - **자원 해제**: 정지 시 입력 끝 신호 → 인코더 출력 소진 → 소리 스레드 정지 → muxer 종료 → 인코더·EGL 윈도우 Surface 해제 순서로 정리하고, 모드를 벗어나거나 화면이 사라지면 전용 GL 스레드와 EGL 컨텍스트를 종료합니다. 앱을 벗어나면(`onPause`) 백그라운드 녹화 없이 안전하게 정지·저장합니다.
- **영상은 사진과 같은 스탬프이되, 메모·현장·시간 기준 외에 영상용 별도 필터·로고는 없습니다.**

### 3. 저장·결과 시트·공유 (`util/VideoStore.kt`, `layout/sheet_video_result.xml`)
- 저장 위치: **`Movies/LogiScam/LINCAM_yyyyMMdd_HHmmss.mp4`** (녹화 시작 시각 기준, 로컬 시간대).
  - Android 10+: `MediaStore.Video.Media`(`RELATIVE_PATH=Movies/LogiScam`, `IS_PENDING` 사용). Android 9 이하: `Movies/LogiScam` 폴더에 복사 + 미디어 스캔(+`FileProvider` `movies` 경로 추가).
- 녹화가 끝나면 스낵바(`동영상을 저장했습니다 · Movies/LogiScam/…`)와 **동영상 저장 완료 시트**(`VideoView` 미리보기, 파일 이름, `길이 00:12 · 3.2 MB`, 저장 위치, `공유`·`닫기`)를 보여 줍니다. `공유`는 `video/mp4`와 `린캠 동영상 · 00:12` 문구로 시스템 공유 창을 엽니다.
- 녹화 시작 시각은 `AndroidCaptureClock`(기존 시간 기준 3색 줄과 같은 출처)으로 한 번 읽어 고정하고, 녹화 중 시각은 단조 시계로 이어 갑니다.

### 4. 권한
- **`RECORD_AUDIO` 추가**(동영상 소리 녹음 전용, 거부해도 무음 녹화 가능). `uses-feature android.hardware.microphone`는 `required="false"`입니다.
- **`INTERNET` 없음 유지**, 위치 권한 없음 유지, 광고/결제 SDK 추가 없음, 새 외부 라이브러리 없음.

### 5. 테스트·버전
- `./gradlew testDebugUnitTest` **317/317 통과(실패 0, 43개 클래스)** — 기존 271개 + 신규 46개.
  - 순수 Kotlin 32개: `VideoQualityTest` 5, `RecordingTimelineTest` 7, `VideoExportPlanTest` 6, `VideoSizeChooserTest` 6, `WatermarkTextureLayoutTest` 5(스탬프 갱신 키 포함), `VideoPreviewTransformTest` 3.
  - Robolectric 14개: `V050VideoLayoutTest` 10(4탭 순서·384dp 폭 글자 맞춤·동영상 UI 기본 숨김·컨트롤 상태표·저장 완료 시트·매니페스트 권한/버전), `V050VideoPreviewTest` 3(NATIVE 렌더 미리보기 5장 + 텍스처 합성 픽셀 일치 검증), `MainActivitySmokeTest` +1(동영상 탭 전환).
- `versionCode = 12`, `versionName = "0.5.0"`, `applicationId com.brinworks.logiscam`, 같은 debug 서명(`CN=Android Debug`, SHA-256 `d9eb63cd296572cb160ae47272fe36066748da59feb5fa0cf4e365f2a5a52466`) — v0.4.5 위에 덮어쓰기 업데이트됩니다.
- 배포 APK: `app/build/outputs/apk/debug/app-debug.apk` = `docs/logiscam-v0.5.0.apk` — **44,203,257바이트**, SHA-256 `bfc368ed118fc4c0a50882579540eacef67714f50cba19cc7ec9f32d09783945`, versionCode 12 / versionName 0.5.0.
- 미리보기 PNG(`work/lincam/tmp/v050_robolectric/`): `v050_01_video_idle.png`(대기), `v050_02_video_recording.png`(녹화 중 `00:12`), `v050_02b_video_paused_1080p.png`(일시정지 `01:05`·1080P), `v050_03_stamp_frame_720p.png`·`v050_03b_stamp_frame_1080p.png`(스탬프 합성 프레임).
- **실기기 미검증(이 빌드 환경에는 실기기·에뮬레이터·카메라가 없음)**: 실제 동영상 녹화·재생, 오디오 싱크, 일시정지/재개 시 PTS 연속성, 540P·720P·1080P 화질별 해상도/비트레이트/발열·프레임 드롭, 전/후면 카메라 회전·미러링(SurfaceTexture 변환 행렬), TextureView 미리보기 가로세로 비율, MediaCodec 입력 Surface EGL 호환성, 마이크 권한 거부 시 무음 녹화, Android 9 이하 저장 권한·FileProvider 공유, `VideoView` 미리보기·공유 인텐트는 브린폰 실기기 확인이 필요합니다.

## v0.5.0 이전 — v0.4.5에서 달라진 점 — 1단계 가이드 카드 스크롤(잘림 해결), 하단 독 라벨 대비

### 1. [P2] 사진 측정 1단계 가이드 카드가 좁은 화면에서도 스크롤로 끝까지 보임 (`layout/activity_measure.xml`)
- 브린폰(A33) 실기기 확인에서 내 손 가이드 카드의 본문 2번째 줄이 `…입력하면`에서 끊기고 체크리스트 3줄·`tvGuideMissing` 하단 안내가 화면 밖으로 나가던 문제를 고쳤습니다.
- `stepGuideCard`를 `NestedScrollView`(`fillViewport="true"`, `fadingEdgeLength="18dp"`)로 감싸, 카드 안에서 스크롤해 본문·체크리스트 3줄·하단 안내를 모두 읽을 수 있습니다. 좁은 사진 캔버스(약 225dp)에서 내부 스크롤 여유는 실측 68.3dp입니다.
- 내용이 짧은 화면(세로가 긴 화면)에서는 스크롤 없이 가운데 정렬을 유지합니다.
- 예시 그림은 88dp→72dp로 줄였습니다.

### 2. [P3] 하단 독 라벨 `사진`·`스탬프` 대비 개선 (`drawable/bg_dock_scrim.xml`, `values/colors.xml`, `layout/activity_main.xml`)
- `bg_dock_scrim`을 상향 3단 그라디언트(`#FA0B1220` → `#D90B1220` → `#000B1220`)로 보강해 맨 위는 투명, 약 45%부터 85% 이상으로 짙어집니다.
- 하단 독 라벨은 `dock_label`(`#F2F6FC`, 12sp, 옅은 그림자)로 변경했고, 비활성 모드 세그먼트(`사진 측정`·`AR 줄자`) 글자도 같은 색입니다.
- 흰 타일 위 렌더 실측 대비는 `사진` **11.9:1**, `스탬프` **11.7:1**입니다.

### 3. 테스트·버전
- `./gradlew testDebugUnitTest` **271/271 통과(실패 0, 35개 클래스)** — 기존 264개 + 신규 7개(`V045UiPolishTest` 3: 좁은 화면 내부 스크롤 실측·긴 화면 중앙 정렬·독 라벨 렌더 대비, `UiLayoutContractTest` 3: 가이드 카드 스크롤 컨테이너·독 라벨 색·스크림 방향, `MainActivitySmokeTest` 1: 비활성 세그먼트 색).
- `versionCode = 11`, `versionName = "0.4.5"`, `applicationId com.brinworks.logiscam`, 같은 서명 키(`CN=Android Debug` SHA-256 `d9eb63cd…52466`) — v0.4.4 위에 덮어쓰기 설치됩니다. 권한(`CAMERA`·`WRITE_EXTERNAL_STORAGE(≤28)`·`ACCESS_NETWORK_STATE`뿐, `INTERNET`·위치 없음)은 그대로입니다.
- **실기기 미검증**: v0.4.5는 단위·Robolectric 테스트 271/271과 렌더 미리보기까지만 확인했습니다. 실제 브린폰·대표님 폰에서 1단계 가이드 카드가 잘리지 않고 스크롤로 모두 읽히는지, 하단 독 라벨이 밝은 바닥 위에서도 또렷한지는 실기기 확인이 필요합니다.


> 아직 시험본입니다. 정확도를 보장하지 않으며, 기준물 1개로 추정한 사진 측정 값은 오차 ±1~2cm 정도가 날 수 있습니다. 내 손(검지/한 뼘) 빠른 측정은 비례 추정이라 비스듬히 찍으면 ±5~10% 오차가 날 수 있습니다. AR 줄자는 ARCore를 지원하는 기기에서만 동작합니다.

## v0.4.4에서 달라진 점 — 스탬프 레이어 개편(메모 위·큰 시계·날짜/요일·크기 5단계), 위치 제거, Timemark 벤치마크 UI

### 1. 스탬프 모양 개편 (`core/WatermarkTemplate.kt`, `core/WatermarkLayout.kt`, `util/WatermarkRenderer.kt`)
- 스탬프를 **메모(위) → 큰 시계 + 파란 세로바 + 날짜/요일 두 줄(아래)** 순서로 바꿨습니다. 배경 박스·테두리 없음은 그대로입니다.
  - 예: `입구 검수 완료` (메모, 6.0% W Bold #8CB8FF) / `10:30` (시계 11.5% W Bold 흰색, 1080px 사진에서 124px·400dpi 기기에서 약 50sp) `▌` (파란 세로바 0.5% W) `2026.12.28` · `월요일` (4.8% W 두 줄) / `현장 이천 보세창고 A동` (3.0% W) / `● 시간 기준 · 네트워크 확인` (2.6% W, 신뢰 3색).
  - **초 없음**: 시각은 `10:30`처럼 시:분까지만 찍습니다. 템플릿별 초 표시(입고검수·불량기록 초까지)는 없앴습니다.
  - **요일 항상 표시**: 두 줄 스탬프는 `2026.12.28` + `월요일`(영어 `Monday`), 한 줄 문구는 `2026.12.28 (월) 10:30`(영어 `2026.12.28 (Mon) 10:30`). 워터마크·미리보기·PDF 설명 줄·PDF 생성 줄·CSV 촬영시각·공유 문구·AR 측정 사진 푸터·전/후 비교 캡션까지 같은 형식으로 통일했습니다.
  - 템플릿 이름(입고검수·작업완료·불량기록)은 워터마크 글자로는 찍지 않고, PDF 첫 줄(`01 · 입고검수`)과 ZIP 파일 이름(`01_inbound_check_…jpg`)에 계속 씁니다.
- **글자 크기 5단계** (`core/StampSize.kt`): 아주 작게 72% / 작게 86% / **보통 100%(기본)** / 크게 115% / 아주 크게 132%. `SharedPreferences("logiscam")`의 `wm_text_size`(0~4)에 로컬 저장되며, 미리보기·저장 사진·PDF(구워진 사진)에 모두 반영됩니다.
  - 기본(보통)은 v0.4.0의 날짜 2.6% W(1080px에서 28px)보다 1.8배, 시각 5.2% W(56px)보다 2.2배 큰 **날짜 4.8% W(52px)·시계 11.5% W(124px)**입니다.
  - **넘침 방어**: 시계+날짜 줄이 최대 폭(90% W)을 넘으면 글자를 자동 축소, 메모는 최대 2줄 줄바꿈 후 그래도 넘치면 축소, 블록 전체가 사진 높이를 넘으면 전체 배율을 줄입니다.
- **메모**는 선택 항목이자 직접 입력 항목입니다. 기본값 `이상 없음`을 자동으로 박지 않습니다(v0.4.3 이하에서 저장된 기본 메모 `이상 없음`/`파손 흠집 확인`/영문 기본값은 첫 실행 시 빈 값으로 정리). 비우면 메모 줄이 아예 찍히지 않습니다.
- **위치 제거**: v0.4.2에서 넣었던 GPS 위치 줄(`위치 경기 이천시 백사면`·좌표 폴백)·위치 권한 요청·`LocationTracker`/`LocationFormatter`·지오코딩을 모두 뺐습니다. 매니페스트에서 `ACCESS_FINE_LOCATION`·`ACCESS_COARSE_LOCATION`을 지웠고, CSV의 위도·경도 열과 PDF 설명의 위치 줄도 없앴습니다. 남은 권한은 `CAMERA`, `WRITE_EXTERNAL_STORAGE(≤28)`, `ACCESS_NETWORK_STATE`뿐이며 `INTERNET`은 그대로 없습니다.

### 2. 스탬프 편집 시트(스탬프 레이어) — `layout/sheet_stamp.xml` (`openStampSheet`)
- `스탬프` 버튼이나 오른쪽 스택의 연필 아이콘을 누르면 열립니다(Timemark `Edit Stamp`처럼 즉시 반영, 저장 버튼 없음).
- 구성: **미리보기**(사진에 구워지는 것과 같은 렌더러, WYSIWYG) → **기록 종류** 3칩(입고검수·작업완료·불량기록) → **메모** 입력(최대 40자, 비우면 줄 사라짐 안내) → **현장명(선택)** 입력 → **글자 크기** 5칩.
- 메모·현장명은 타이핑하는 즉시 `SharedPreferences("logiscam")`의 `wm_memo`·`wm_site`에 저장되고 라이브 미리보기에 반영됩니다.
- 첫 화면에 있던 48dp `현장·메모 입력` 행과 별도 `현장·메모` 시트는 없앴습니다(입력은 스탬프 편집 시트 한 곳으로).

### 3. Timemark 벤치마크 인터페이스 (`activity_main.xml`, `MainActivity`)
- **풀블리드 뷰파인더**: 상단바가 뷰파인더를 밀어내지 않고 그 위에 그라데이션 스크림으로 떠 있습니다(뷰파인더 +56dp).
- **오른쪽 여백의 투명 세로 스택** (`rightStack`): 위에서부터 `3x · 2x · 1x · 0.6x`(기기 지원 범위만) → `격자` 토글 → `스탬프 편집(연필)`을 **유리 질감 원형 버튼**(알파 15% 흰색 + 얇은 테두리, 선택 배율만 `#2F6FEB`)으로 배치했습니다. 핀치 중간 배율은 스택 맨 위 라벨에 표시합니다. 예전 뷰파인더 아래 가로 줌 바는 제거했습니다.
- **하단 독**: 그라데이션 스크림 위에 `썸네일(사진) · 셔터 · 스탬프` 줄이 먼저, 모드 세그먼트(`날짜 | 사진 측정 | AR 줄자`)가 맨 아래에 옵니다. 썸네일·스탬프 아이콘 아래에 `사진`·`스탬프` 11sp 라벨을 붙였습니다. 워터마크 미리보기는 하단 독 높이만큼 아래 여백을 코드에서 맞춰 독 위에 뜹니다(`applyBottomDockInset`).
- **투명도**: 상단바 아이콘·스탬프 버튼·오른쪽 스택은 `bg_glass_circle`, 모드 세그먼트 트랙은 알파 30% 유리 트랙, 상·하단은 스크림(`bg_top_scrim`·`bg_dock_scrim`)으로 낮춰 뷰파인더를 가리지 않게 했습니다. 시트·측정 화면 등 안쪽 패널은 가독성을 위해 그대로 둡니다.
- **줌 로직**: 후보 배율(0.6x·1x·2x·3x) 중 기기 `ZoomState` 범위에 들어오는 것만 오른쪽 스택에 표시하고, 선택 배율은 `#2F6FEB` 원으로 강조합니다. 핀치 줌은 같은 범위로 자릅니다(`ZoomControl`).
- Timemark의 Plus 유료 띠·배너·`팀 공간 로그인`·`근태`·`체크리스트` 같은 타사 전용 요소는 넣지 않았습니다. **동영상 녹화는 v0.5.0 범위로 미뤘습니다.**

### 4. 기능 전수 대조표·설계 메모·합성 미리보기
- **Timemark 기능 전수 대조표**: `work/lincam/timemark_feature_audit.md` — 사진 스탬프 36개·동영상 7개·보고서/조직 10개·린캠 고유 7개를 ✅/⚠️/❌/🚫로 정리하고, v0.5.0 동영상 녹화(MediaCodec+EGL 권장안)·권한·저장 경로·테스트 계획을 적었습니다.
- **새 스탬프 합성 미리보기**(확인용): `work/lincam/v044_stamp_preview.png`(대표 예시+메모 없음), `v044_preview_sizes.png`(5단계), `v044_preview_medium/nomemo/english.png`. 생성기 `work/lincam/gen_v044_preview.py`는 `WatermarkLayout` 비율과 같은 수치로 계산합니다.

### 5. 테스트·버전
- `./gradlew testDebugUnitTest` **264/264 통과(실패 0, 34개 클래스)** — 위치 테스트(`LocationFormatterTest` 8)·`MemoPolicyTest` 6 제거, `StampSizeTest` 4 신규, 워터마크·PDF·세션 테스트를 새 형식(요일·초 없음·위치 없음)으로 갱신.
- `versionCode = 10`, `versionName = "0.4.4"`, `applicationId com.brinworks.logiscam`, 같은 서명 키(`CN=Android Debug` SHA-256 `d9eb63cd…52466`) — v0.4.3 위에 덮어쓰기 설치됩니다. `INTERNET`·위치 권한 없음 확인.
- **실기기 미검증**: v0.4.4는 단위·Robolectric 테스트와 합성 미리보기까지만 확인했습니다. 실제 카메라 위 스탬프 배치·글자 크기 5단계 가독성·메모 2줄 줄바꿈, 오른쪽 세로 줌 스택의 터치·배치, 풀블리드 뷰파인더 위 오버레이 여백, 스탬프 편집 시트 키보드 대응은 브린폰 실기기 확인이 필요합니다. "2배 버튼 없음·사진 동작" 피드백은 실제 기기의 CameraX `ZoomState` 범위(0.6x~3x 지원 여부)와 촬영 동작을 브린폰에서 확인해야 합니다(코드상으로는 범위 안의 배율만 표시·적용합니다).

## v0.4.3에서 달라진 점 — 내 손(검지 / 한 뼘) 빠른 측정, AR 오류 원인 점검

### 1. `내 손 (검지)` · `내 손 (한 뼘)` 빠른 측정 (`core/LinearScaleMeasure.kt`, `MeasureFlow`, `MeasureActivity`, `HandLengthSheet`)
- 신용카드·A4·운송장이 없어도 **몸에 있는 검지(또는 한 뼘) 길이를 1회 자로 재서 저장**해 두고, `2탭 + 2탭`으로 빠르게 추정합니다.
  - 기준물 목록(메인 기준물 시트 + 측정 화면 칩)에 `내 손 (검지)` · `내 손 (한 뼘)` 2행 추가. 길이는 `SharedPreferences("logiscam")`의 `hand_len_index_finger` · `hand_len_hand_span`에 로컬 영구 저장합니다.
  - **입력 검증**: `3.0 ~ 30.0 cm` 범위만 허용, 0.1 cm 단위 반올림, 빈 값·문자·범위 밖을 각각 다른 안내로 거절합니다(`HandLengthInput.parse`). 기본 제안값은 없습니다.
  - 길이가 없으면 `내 손` 선택 시 **입력 시트가 바로 열립니다**. 입력 안내: `검지 끝~뿌리 길이를 자로 재서 한 번만 입력해 주세요. (cm)` / 한 뼘은 `엄지 끝~새끼손가락 끝`.
  - 저장돼 있으면 `내 검지 7.8 cm`처럼 표시하고 **`수정` 버튼**으로 언제든 바꿀 수 있습니다(측정 화면 1단계, 기준물 시트 행).
- **흐름 (카드/A4 4모서리 원근 보정 흐름은 그대로 보존)**:
  1. `① 기준물 선택` — `내 손 (검지/한 뼘)` 칩을 고르면 안내 카드가 손가락 예시 그림으로 바뀝니다.
  2. `② 내 손 2탭 (0/2)` — 사진 속 **손가락 시작점 → 끝점 2탭**. 픽셀 거리가 24px 미만이면 두 점을 비우고 `두 점이 너무 가깝습니다. 손가락 시작점과 끝점을 다시 찍어 주세요.`라고 안내합니다. 유효하면 곧바로 3단계로 넘어갑니다.
  3. `③ 물체 재기` — **물체 시작점 → 끝점 2탭** → 즉시 중앙 큰 결과 칩 **`가로 약 24.3 cm`** + 상단 3칸(가로/세로/높이, `약 24.3` + `cm`) + **`추정치 · 비스듬히 찍으면 ±5~10% 오차 가능`** 1줄 안내. 세로·높이도 같은 2탭, `높이 건너뛰기` 지원. 물체 두 점이 8px 미만이면 그 탭을 무시하고 첫 점을 유지합니다.
  - 되돌리기: 물체 점이 없을 때 누르면 손가락 2탭 단계로 돌아갑니다. 손가락 기준 점·물체 점 모두 손가락으로 끌어 조정할 수 있습니다.
  - 저장·PDF·CSV: 기준물 라벨 **`내 검지 기준 (추정) 7.8 cm`**, 오차 **`±5~10%`**, 값 표기 **`가로 약 24.3 cm`**. `PhotoMeasurement`에 `handLengthCm`을 함께 저장합니다.
- 계산은 순수 Kotlin `LinearScaleMeasure`(비례 계산·0/음수/짧은 픽셀 방어·`약 XX.X cm` 포맷·`MeasureFlow` 확장)로 분리해 단위 테스트로 검증합니다.

### 2. AR 측정 오류 원인 점검·수정 (`ARMeasureActivity`, `core/ArTrackingPolicy.kt`, `activity_ar_measure.xml`)
- **확정(코드에서 확인)한 원인들**:
  1. **세션 재개 누락**: `onPause`에서 `glView.onPause()`만 하고, 세션이 살아 있는 채 화면을 벗어났다 돌아오면 `glView.onResume()`을 부르지 않아 GL 스레드가 멈춘 채 프레임이 오지 않던 문제 → `resumeSession()`에서 다시 켭니다.
  2. **정상 초기화(PAUSED)를 곧바로 오류 카드로 표시**: ARCore는 세션 직후 항상 `TrackingState=PAUSED`로 시작합니다. v0.4.2는 첫 프레임부터 중앙에 `추적이 잠시 끊겼습니다` 카드를 띄워 “AR이 에러난다”고 보였습니다 → **유예 시간**(세션 직후 4초, 추적이 끊긴 뒤 1.5초) 동안은 카드 없이 준비 안내만 보여 주고, 유예가 지난 뒤에만 `TrackingFailureReason`별 안내(어두움·무늬 없는 단색·너무 빠른 움직임·카메라 점유·내부 상태)를 띄웁니다.
  3. **`Session.update()` 예외를 조용히 삼킴**: 모든 예외를 catch해 `null`을 돌려주어 화면이 아무 안내 없이 멈추던 문제 → 예외를 `reportFrameFailure`로 올려 카드·원인 코드·`다시 시도`로 안내합니다.
  4. **`setDisplayGeometry` 회전 단위 오류**: `Surface.ROTATION_*`(0~3)을 그대로 넘켜 ARCore가 요구하는 각도(0/90/180/270)와 달라 90° 이상에서 예외가 조용히 무시되고 화면 비율이 어긋나던 문제 → `ArTrackingPolicy.rotationDegrees()`로 변환합니다.
  5. **ARCore 설치를 취소하고 돌아오면 `ARCore를 확인하고 있습니다…`에서 멈춤**: `requestInstall(this, false)`가 `INSTALL_REQUESTED`만 돌려주고 안내가 없던 문제 → 설치 필요 안내 카드 + `다시 시도`.
  6. **카메라 점유 경합**(추측·간헐): MainActivity의 CameraX가 카메라를 잡은 채 AR을 열면 `CameraNotAvailableException` 가능 → AR을 열기 전에 CameraX 카메라를 미리 놓고(`unbindAll`), AR은 250ms 간격으로 최대 6번 `resume`을 재시도하며, 돌아오면 카메라를 다시 붙입니다.
  7. **일시 오류 후 재시도 불가**: 한 번 오류 카드가 뜨면 영구히 재시도가 막히던 문제 → 일시 오류 카드에 **`다시 시도`** 버튼을 둡니다. `UNKNOWN_TIMED_OUT`·`UNKNOWN_ERROR`도 미지원 기기와 구분했습니다.
  8. `Config` 실패 시 가로 평면(`HORIZONTAL`)만으로 재설정, 매니페스트에 `android:glEsVersion="0x00020000"`(OpenGL ES 2.0) 추가.
- **원인 코드 표시**: 오류 카드(중앙 상태 카드·미지원 패널) 맨 아래에 작은 기술 코드를 함께 표시합니다. 예: `원인 코드: CameraNotAvailableException · v0.4.3(9)`, `원인 코드: TrackingState=PAUSED · INSUFFICIENT_FEATURES · v0.4.3(9)`. **실기기 캡처 한 장으로 원인과 설치된 앱 버전이 동시에 특정됩니다.**
- v0.4.1의 `ClassCastException` 수정·방어 처리는 그대로 유지합니다.

### 3. 테스트·버전
- `./gradlew testDebugUnitTest` **270/270 통과(실패 0)** — 기존 212개 + 신규 58개(`LinearScaleMeasureTest` 14, `MeasureFlowHandTest` 14, `PhotoMeasurementHandTest` 9, `ArTrackingPolicyTest` 8, `HandReferenceStoreTest` 4, `ArMeasureActivityLayoutTest` +3, `MeasureActivitySmokeTest` +2, `UiLayoutContractTest` +4).
- `versionCode = 9`, `versionName = "0.4.3"`, `applicationId com.brinworks.logiscam`, 같은 서명 키(`CN=Android Debug` SHA-256 `d9eb63cd…52466`) — v0.4.2 위에 덮어쓰기 설치됩니다. 앱 이름·저장 폴더·파일 접두어·`INTERNET` 권한 없음은 그대로입니다.
- **실기기 미검증**: v0.4.3은 단위·Robolectric 테스트까지만 확인했습니다. ARCore 평면 추적·카메라 영상 렌더링·오류 카드·`다시 시도`, 실제 내 손 길이·실물 오차(±5~10% 체감), 새 측정 화면 여백은 브린폰 실기기 확인이 필요합니다.

## v0.4.2에서 달라진 점 — 망원·줌 바, 사진 측정 3단계 가이드, 위치 자동 스탬프

### 1. 카메라 망원·줌 선택 (`MainActivity`, `core/ZoomControl.kt`)
- 뷰파인더 아래·모드 탭 바로 위 중앙에 반투명 다크 알약 줌 바(`zoomBar`)를 두었습니다. 버튼은 `0.6x / 1x / 2x / 3x`입니다.
- 기기의 CameraX `ZoomState.minZoomRatio`~`maxZoomRatio`를 실시간으로 읽어 **실제 지원하는 배율만 보여 주고** 누르면 즉시 `cameraControl.setZoomRatio()`로 적용합니다. 선택한 배율은 `#2F6FEB` 강조·흰색 볼드입니다.
- 두 손가락 핀치 줌(`ScaleGestureDetector`)도 됩니다. 버튼에 없는 중간 배율은 `1.4x`처럼 라벨에 실시간으로 표시합니다.
- 전후면 카메라를 바꾸면 1x로 돌아가고, 카메라 권한이 없으면 줌 바를 숨깁니다.

### 2. 사진 측정 3단계 가이드 (`MeasureActivity`, `core/MeasureFlow.kt`, `ui/MeasureView.kt`, `ui/ReferenceGuideView.kt`)
- "어떻게 하라는 건지 모르겠고 치수가 안 나온다"던 원인(자동 감지가 돼야만 `측정 시작` 주 버튼이 뜨고, 수동 네 모서리 모드에는 주 버튼이 없으며, 네 점을 찍는 즉시 말없이 측정 단계로 넘어가 값이 `—`로 남던 문제)을 고치고 흐름을 세 단계로 나눴습니다.
- 상단 고정 3단계 배너: **`① 기준물 선택` → `② 네 모서리 (0/4)` → `③ 물체 재기`**.
  - **1단계**: 예시 벡터 그림(`ReferenceGuideView`: 상자 옆 기준물, 네 모서리 ①②③④) + 안내문 "상자 옆 바닥에 신용카드(또는 A4·운송장)를 나란히 놓고 수직으로 찍어 주세요" + 체크리스트 카드.
  - **2단계**: `2단계 · 기준물 네 모서리 찍기 (0/4)`, 지금 찍을 꼭짓점 `① 왼쪽 위 → ② 오른쪽 위 → ③ 오른쪽 아래 → ④ 왼쪽 아래` 표시, 손가락 확대경(2.6배 돋보기), 큰 `되돌리기`.
  - **3단계**: 물체 끝~끝을 두 번 탭하면 값이 즉시 화면 중앙의 큰 결과 칩(`가로 24.5 cm`)과 상단 3칸(가로/세로/높이)에 뜹니다. 세로·높이도 같은 2탭 흐름이고 `높이 건너뛰기`를 지원합니다.
- 방어: 네 모서리는 `orderQuad`로 자동 시계 방향 정렬하고 최소 넓이·변 길이를 검사합니다. 겹치거나 너무 가까우면 "네 모서리가 너무 가깝거나 겹쳤어요. 다시 찍어 주세요."라고 알려 주고 0/4로 되돌립니다.
- 현재 단계에 맞는 큰 주 버튼 1개: `다음: 네 모서리 찍기` → `다음: 물체 가로 재기` → `치수 확정 · 저장`. 메인 화면 사진 측정 모드에는 뷰파인더 위 한 줄 pill `① 상자 옆에 카드/A4를 놓고 촬영하세요`가 뜹니다.

### 3. AR 측정 방어 안내 (`ARMeasureActivity`, `strings.xml`)
- v0.4.1의 `ClassCastException` 수정·방어 처리를 그대로 유지했습니다(기존 AR 진입 크래시 회귀 테스트 통과).
- ARCore 미지원·미설치/거절·세션 실패·프레임 실패·카메라 점유(`CameraNotAvailableException`)일 때 안내 카드 제목을 **`이 기기에서 AR 측정을 열 수 없어요`** + 이유 한 줄 + `사진 측정으로 전환` 버튼으로 통일했습니다. 앱이 종료되지 않습니다.

### 4. 스탬프 기본값 = 날짜·시간·GPS 현재 위치 자동 (`util/LocationTracker.kt`, `core/LocationFormatter.kt`, 워터마크·PDF)
- 매니페스트에 `ACCESS_FINE_LOCATION`·`ACCESS_COARSE_LOCATION`을 추가했습니다(`INTERNET` 권한은 그대로 없습니다).
- 카메라 권한을 얻은 뒤 위치 권한을 **한 번만** 묻습니다(`loc_asked_v1`). 거부해도 앱·촬영은 정상 동작합니다.
- 위치 줄은 역지오코딩 주소 우선(예 `위치 경기 이천시 백사면`), 주소를 못 받거나 오프라인이면 좌표 폴백(`위치 37.27, 127.49`), 위치를 받기 전에는 `위치 확인 중`, 권한이 없으면 `위치 권한 필요`입니다. `Geocoder`는 백그라운드 스레드 + 2.5초 타임아웃, `LocationManager`는 3초 간격으로 갱신합니다.
- 현장명을 직접 입력하면 기존 `현장 …` 줄이 함께 표시됩니다. 라이브 미리보기·실제 저장본(`WatermarkRenderer`)·세션 기록·PDF 설명 줄(`ExportPlan.captionLines`)이 같은 `locationText`를 씁니다(CSV 헤더는 기존 그대로).

### 5. 테스트·버전
- `./gradlew testDebugUnitTest` **212/212 통과(실패 0)** — 기존 182개 + 신규 30개(`ZoomControlTest` 5, `MeasureFlowTest` 14, `LocationFormatterTest` 8, `MeasureActivitySmokeTest` 1, `UiLayoutContractTest` +2).
- `versionCode = 8`, `versionName = "0.4.2"`, `applicationId com.brinworks.logiscam`, 같은 서명 키(`CN=Android Debug` SHA-256 `d9eb63cd…52466`) — v0.4.1 위에 덮어쓰기 설치됩니다. 앱 이름·저장 폴더·파일 접두어·`INTERNET` 권한 없음은 그대로입니다.
- **실기기 미검증**: v0.4.2는 단위 테스트와 Robolectric 화면 계약 테스트까지만 확인했습니다. 실제로 노출되는 줌 배율(0.6x·2x·3x), 핀치 줌 체감, 위치 권한 창과 실제 주소 표시, 새 측정 화면의 여백·가독성은 브린폰 실기기 확인이 필요합니다.

## v0.4.1에서 달라진 점 — 브린폰 실기기 QA 결함 4건(+사소 1건) 수정

- **[P0] AR 줄자 진입 크래시 수정**: v0.4.0에서 하단 도구 3개(`btnArUndo`·`btnArClear`·`btnArSnapshot`)가 TextView에서 FrameLayout(아이콘+라벨) 컨테이너로 바뀌었는데 `ARMeasureActivity` 필드 타입이 `TextView` 그대로여서 `onCreate`의 `findViewById`에서 `ClassCastException: FrameLayout cannot be cast to TextView`가 나 앱이 종료되던 문제입니다. 필드 타입을 `View`로 고쳤습니다.
  - 방어 처리 추가: 화면 초기화(`initArScreen`) 실패 시 앱을 죽이지 않고 사진 측정 모드로 전환(`RESULT_SWITCH_TO_PHOTO`), 세션 시작(`onResume`) 실패 시 `arUnsupportedPanel` 안내, 프레임 처리(`onFrameForBackground`)·화면 갱신 실패 시 중앙 `arStateCard`(제목·설명·`사진 측정으로 전환` 48dp) 표시.
  - 회귀 테스트: Robolectric으로 `ARMeasureActivity` 생성·뷰 바인딩(`ArMeasureActivityLayoutTest`), 레이아웃 계약(`UiLayoutContractTest`), 메인 화면 스모크(`MainActivitySmokeTest`).
- **[P0/P1] 촬영 결과 시트 하단 잘림 수정**: 시트를 `BottomSheetBehavior.STATE_EXPANDED` + `skipCollapsed = true`로 바로 펼쳐 열고, 가운데(미리보기·측정값 줄·세그먼트·썸네일)를 `NestedScrollView`로 묶었습니다. 하단 액션(`PDF 저장` 52dp · `ZIP 저장`/`카톡 공유` 48dp · `저장 위치` 1줄)은 스크롤 밖에 고정되어 처음 열 때 드래그 없이 바로 보입니다. 미리보기 높이는 `min(340dp, 화면 40%)`(v0.4.0: `min(360dp, 46%)`), 측정값 줄이 뜨면 44dp를 더 줄입니다. 총높이가 화면 가용 높이(상태바·내비게이션 바 제외)를 넘으면 가운데 영역만 줄여 스크롤됩니다(`fitMiddleToScreen`).
- **[P1] 측정값 칸 `mm` 단위 잘림 수정**: 값 칸을 숫자(`tvWidth`/`tvDepth`/`tvHeight`, 28sp Bold monospace, `maxLines=1`, `autoSizeTextType="uniform"` 14~28sp)와 단위(`tvWidthUnit`/`tvDepthUnit`/`tvHeightUnit`, 12sp `text2`) 두 뷰로 분리했습니다. `39 mm` → `39` + `mm`, `421 mm` → `42.1` + `cm`(`core/MeasureCellText.kt`의 `splitMeasureValue`, `MeasureCellTextTest`). 어떤 값이 들어와도 숫자는 칸에 맞게 줄어들고 단위는 줄바꿈되지 않습니다.
- **[P1] 현장·메모 시트 키보드 가림 수정**: `sheet_site_memo` 루트를 `NestedScrollView`(`siteMemoScroll`)로 감싸고, 시트를 `STATE_EXPANDED` + `skipCollapsed = true`로 연 뒤 `WindowInsetsCompat.Type.ime()` 하단 패딩을 적용합니다. 키보드가 올라와도 입력칸 2개와 `적용`·`비우기` 버튼이 모두 키보드 위에 보입니다(공간이 더 작으면 스크롤). `SOFT_INPUT_ADJUST_RESIZE`도 그대로 둡니다.
- **[사소] PRO 스낵바 위치**: 하단 독에 `bottomDock` id를 주고 `Snackbar.setAnchorView(bottomDock)`로 독 위에 띄워, `PRO는 준비 중입니다.` 안내가 셔터 줄을 가리지 않습니다.
- `versionCode = 7`, `versionName = "0.4.1"`, `applicationId com.brinworks.logiscam`, 같은 서명 키(`CN=Android Debug` SHA-256 `d9eb63cd…52466`) — v0.4.0 위에 덮어쓰기 설치됩니다. 앱 이름·저장 폴더·파일 접두어·INTERNET 권한 없음은 그대로입니다.

## v0.4.0에서 달라진 점 — UI 재설계안 v1 (`work/lincam/ui_benchmark_v1.md`)

### 1. 첫 화면 재구성
- **뷰파인더가 화면 끝까지**(여백 0·라운드 0·테두리 0, 화면의 약 63%). 상단바 56dp = 앱 이름 1줄 + 아이콘 3개(손전등·전후면·더보기).
- 상시 도움말 2줄·`● LIVE · AUTO` 배지·`PDF·ZIP·N장`/`카톡 공유` 텍스트 버튼·템플릿 칩 3개·입력칸 2개·저장경로 줄·십자선·모서리 브래킷·`MODE DATE` 배지를 **모두 제거**했습니다.
- 하단 독: 모드 세그먼트 44dp(날짜 | 사진 측정 | AR 줄자) + 48dp 슬롯(날짜 모드 = 현장·메모 요약 / 사진 측정 모드 = 기준물 안내 1줄) + 셔터 줄 88dp = **[최근 사진 52dp] [셔터 72dp] [스탬프/기준물 52dp]** 세 요소.
- 오버레이 5종만: 조건부 경고 pill 1줄(4초, 8초 간격 재판정)·사진 장수 배지(1장 이상만)·워터마크 미리보기·수평계 선(기울기 > 2°일 때만, ±1° 안이면 accent 그 외 warn)·3×3 격자(⋮ 시트 토글, 기본 꺼짐).

### 2. 워터마크 재설계 (§5.9)
- 남색 박스·테두리·태그 pill을 없애고 **사진 위 인쇄 텍스트**로 바꿨습니다. 왼쪽 파란 세로바(폭 0.37% W, 1080px 사진에서 4px) + 글자 그림자(0 1px 3px #66000000)만.
- 비율 크기: 시각 **5.2% W** Bold monospace(1080px에서 56px, v0.3.2의 13sp 대비 약 4배), 날짜 2.6% W, 라벨 2.4% W Bold `#8CB8FF`, 현장·메모 2.5% W, 시간 신뢰 줄 2.2% W.
- `● 시간 기준` 줄은 문구 대신 **색으로 등급 구분**: 검증 `#3DDC97` · 미검증 `#FFB547` · 시계 변경 `#FF6B6B`.
- 뷰파인더 미리보기도 같은 `WatermarkRenderer.draw()`를 호출하는 **WYSIWYG**입니다(`WatermarkPreviewView`). 위치 좌측 3.5% W·하단 3.5% H, 최대 폭 62% W.

### 3. 스탬프·현장/메모 시트
- **스탬프 시트**: 3행(72dp, 미니 워터마크 샘플 72×44dp). 행을 누르면 즉시 적용·닫힘(저장 버튼 없음). 템플릿을 바꿔도 직접 쓴 현장·메모는 그대로 유지(`MemoPolicy`).
- **현장·메모 시트**: 2필드(현장명 24자·메모 40자) + `적용` 52dp + `비우기`. IME 위로 올라오며 첫 필드 자동 포커스.
- **기준물 시트**(사진 측정 모드): 운송장·A4·신용카드 3행 + `긴 변 가로 ↔ 세로` 토글. 고른 기준물은 측정 화면으로 전달됩니다.

### 4. 촬영 결과 시트 정리 (§5.6)
- 주 버튼 1개(`PDF 저장` 52dp) + 보조 2개(`ZIP 저장`·`카톡 공유` 48dp) + X 닫기. 하단 `닫기` 버튼 제거.
- 미리보기 라운드 16dp·높이 min(360dp, 화면 46%), 3분할 세그먼트(워터마크본 | 원본 | 전·후 비교) 40dp, 썸네일 64dp(번호 배지 18dp), 하단 안내는 `저장 위치: 다운로드/LogiScam` 1줄.
- 측정값 줄이 뜨면 미리보기 높이를 그만큼 줄여 **하단 안내가 잘리던 QA 문제**를 없앴습니다.

### 5. 사이즈 측정 화면 다크 통일 (§5.5)
- 라이트 테마를 없애고 다크로 통일. 상단바 56dp(`‹ 다시 찍기`·`사이즈 측정`·`?`), 사진 캔버스 라운드 16dp, 하단 카드(기준물 칩 40dp·토글 40dp·상태 14sp·값 3칸 64dp/28sp Bold monospace·면책 1줄·주 버튼 52dp·보조 2개 48dp).
- 코너점 원 28dp(accent 18% 채움 + 2dp 테두리 + 흰 숫자), 측정선 2dp `#2F6FEB`, 라벨 칩 `#CC0B1220`.
- 자동 검출은 **신뢰도 문턱**(`DetectionConfidence.MIN_ACCEPT_SCORE = 0.08`, v0.3.2의 0.035) 이상일 때만 "기준물을 찾았습니다"로 표시하고, 아니면 수동 `네 모서리 지정`으로 넘어갑니다. 기준물 칩을 한 번 더 누르면 수동 지정, 수동에서 다시 누르면 자동 검출.
- 저장 최소 조건: **가로·세로 두 값**(`MeasureSavePolicy`). 높이는 `높이 건너뛰기`로 건너뛸 수 있어 비어 있어도 저장합니다. 한 값만 있는 `--` 상태로는 저장할 수 없습니다.

### 6. AR 줄자 화면 (§5.7)
- 상단바 56dp(닫기 X·`AR 줄자`·도움말), 실시간 값 블록 28sp, 하단 원형 도구 3개(되돌리기·지우기·측정 사진 저장, 56dp). 점이 없으면 40% 비활성.
- 추적이 끊기거나 시작하지 못하면 중앙 상태 카드(제목 16sp·설명 13sp·`사진 측정으로 전환` 48dp)가 항상 뜹니다.

### 7. 상태 처리·도움말
- 첫 실행(날짜 모드) 코치마크 시트 1회(`coach_date_v1`) → 확인 후 카메라 권한 요청. `기준물이 필요한 이유`는 사진 측정 첫 진입 시 1회, 본문 2문단으로 축약.
- 카메라 권한 거부 시 뷰파인더 중앙 카드(제목 16sp·설명 13sp·`권한 허용` 48dp), 셔터 40% 비활성, 배지·경고·워터마크 숨김.
- 결과 0장 빈 상태 시트, ⋮ 더보기 시트(3×3 격자·도움말·오차 안내·PRO 진입점·저장 위치·앱 정보 v0.4.0).

### 8. 수익화 자리 (결제·광고 SDK·서버 호출 없음)
- 첫 화면 상단바 `proBadgeSlot`·하단 독 `adSlot`, 결과 시트 `proBadgeSlotSheet`·`adSlotSheet`는 지금 `gone`으로 비워 둔 자리입니다.
- ⋮ 더보기 시트에 `PRO — 광고 제거 · 브랜드 워터마크 제거 · PDF 무제한` 진입점(누르면 "PRO는 준비 중입니다." 안내)만 있습니다. 계정·결제·네트워크 권한은 그대로 없습니다.

### 9. 이름·토큰·유지 항목
- 앱 표시 이름은 `strings.xml`의 `app_name`/`app_name_en` 한 곳에만 있습니다. 화면 제목·PDF 제목·전/후 비교 제목·공유 문구·AR 푸터가 이 리소스를 읽습니다(코드에 `린캠` 하드코딩 제거).
- 토큰: bg `#0B1220` · surface `#151F2F` · surface2 `#1F2D42` · line `#2B3B53` · accent `#2F6FEB` · accent_soft `#8CB8FF` · text `#F5F8FC` / text2 `#A9BACF` / text3 `#70839B` · ok `#3DDC97` · warn `#FFB547` · danger `#FF6B6B`. 타이포 28·20·16·14·12·11sp, 여백 16·8dp, 모서리 24·16·12, 터치 48dp.
- 이모지 아이콘(⚡⇄?) → 24dp 벡터 14종으로 교체. PDF는 제목 22pt Bold·상단선 2pt `#2F6FEB`·메타 9pt·푸터 `린캠 · LIN CAM · 1/1` 8pt.
- **유지**: 패키지명 `com.brinworks.logiscam`, 서명 키(`debug.keystore`, `CN=Android Debug`), 저장 폴더 `Pictures/LogiScam`·`Downloads/LogiScam`, 파일 접두어 `LOGISCAM_`, SharedPreferences `logiscam`.
- `versionCode = 6`, `versionName = "0.4.0"` — v0.3.2 위에 덮어쓰기 설치됩니다(서명 지문 동일).

## v0.3.2에서 달라진 점

### 1. 측정 결과 저장 + PDF/CSV 연동
- 사진 측정 화면에 **`측정 결과 저장`** 버튼을 넣었습니다. 지금 화면의 기준물 사각형·측정선·치수 칩을 그대로 담은 결과 사진과 함께 **가로·세로·높이(mm), 기준물, 고지 오차(±1~2cm)** 를 사진 기록(`SessionShot.measurement`)으로 저장합니다.
- 저장하면 자동으로 **촬영 결과 시트**가 열리고, 그 측정 사진이 세션에 추가됩니다. 시트 미리보기 아래에 `가로 47 mm · 세로 59 mm · 높이 74 mm · 기준물 운송장 100 × 150 mm · 오차 ±1~2cm` 줄이 표시되고, 원본 대신 `측정 결과`로 표시됩니다.
- **PDF 현장 보고서**: 측정 사진은 `03 · 사진 측정`으로 제목이 붙고 `측정 가로 … · 세로 … · 높이 …`, `측정 기준물 … · 오차 …` 줄이 들어갑니다. 날짜 모드 사진은 `01 · 입고검수` 꼴의 **번호 줄**로 시작하고, 마지막 줄에 **`원본 사진 함께 보관`**(원본이 없으면 `워터마크 사본만 보관` / 측정 사진은 `측정 결과 이미지만 보관`)이 들어갑니다.
- **manifest.csv**: `가로(mm),세로(mm),높이(mm),기준물,오차`(영문 `Width (mm),Depth (mm),Height (mm),Reference,Tolerance`) 열을 추가했습니다. 측정값이 없는 사진은 빈 칸으로 남습니다.
- 측정 화면에서 세 값 아래에 같은 내용을 되풀이하던 요약 줄을 없앴습니다(가로·세로·높이 세 칸만 표시).

### 2. AR 줄자 막다른 화면 해소
- AR 추적이 끊겨 `추적이 잠시 끊겼습니다. 기기를 천천히 움직여 주십시오.`가 뜨는 상태(PAUSED/STOPPED)에 **`사진 측정으로 전환`** 버튼을 바로 띄웁니다. ARCore 미지원 안내 카드의 같은 버튼은 그대로 있습니다.

### 3. UI·UX 수정
- **치수 칩 겹침 방지**: 측정선 위 `47 mm` 같은 칩이 서로 가까우면 위→아래→위·아래 한 칸씩 비켜 배치해 겹치지 않게 했습니다(`core/LabelLayout.kt`).
- **템플릿 전환 시 메모 보존**: 사용자가 직접 입력·수정한 메모는 템플릿을 바꿔도 그대로 둡니다. 비어 있거나 이전 템플릿 기본값 그대로일 때만 새 기본값을 넣습니다(`core/MemoPolicy.kt`).
- **권한 거부 상태 표기**: 카메라 권한이 없으면 `● LIVE · AUTO` 대신 `○ 카메라 권한 필요`, 시작 중이면 `○ 카메라 준비 중`을 보여 주고, 이때는 촬영 상태 안내 문구를 숨깁니다.
- **기준물 설명 순서**: 첫 실행의 날짜 모드에서는 `기준물이 필요한 이유` 대화상자를 띄우지 않고, **`사진 측정` 모드에 처음 들어갈 때** 한 번 보여 줍니다. `?` 버튼은 언제나 엽니다.
- **카톡 공유 1회 확인**: 공유 버튼을 누르면 카카오톡으로 넘어가기 전에 `선택한 사진 N장(워터마크 사본)을 카카오톡으로 보냅니다. 최근 업무방이 아닌지 …` 확인 창을 한 번 띄웁니다(`core/ShareConfirm.kt`).

### 4. 브랜드 표기 통일 — 린캠 / LIN CAM
- 앱 런처 이름(`린캠` / `LIN CAM`), 메인 상단 헤더(`LIN CAM` / `린캠`), PDF 제목(`린캠 현장 보고서` / `LIN CAM field report`), PDF 생성 줄·공유 문구·전/후 비교 제목·AR 측정 사진 푸터·기준물 설명·설치 페이지를 모두 **`린캠 / LIN CAM`**으로 통일했습니다.
- **바꾸지 않고 유지한 것**: 패키지명 `com.brinworks.logiscam`, 서명 키(`debug.keystore`, `CN=Android Debug`), 저장 폴더 `Pictures/LogiScam` · `Downloads/LogiScam`, 갤러리 파일 접두어 `LOGISCAM_`, SharedPreferences 이름 `logiscam`, 저장소 이름 `logiscam` · APK 파일 이름 `logiscam-v0.3.x.apk`. 기존 사진·설정·덮어쓰기 업데이트가 깨지지 않게 하려는 것입니다.
- `versionCode = 5`, `versionName = "0.3.2"`. v0.3.1 위에 그대로 덮어 설치됩니다(서명 지문 동일).

## v0.3.1에서 달라진 점

### 시간 출처 칸(TimeSource) — PDF 설명 줄·manifest.csv
- 팰린이 올린 시간 출처 보강분(`TimeSource.kt`, `ExportPlan.kt`, `ExportPlanTest.kt`, `INTEGRATION.md`)을 통합했습니다.
- **`TimeSource` 3단계**: `NETWORK_VERIFIED`(`네트워크 확인`) · `DEVICE_UNVERIFIED`(`미확인 기기 시간`) · `CLOCK_CHANGED`(`기기 시계 변경 경고`). 화면의 시간 신뢰 3색(`TimeTrust`)과 같은 상태입니다.
- **manifest.csv**: `촬영시각` 뒤에 `시간 출처` 열(영문 `Time source`)을 넣었습니다. 출처를 모르면 빈 칸으로 둡니다.
- **PDF 설명 줄**: `ExportPlan.captionLines(item, zone, language)`로 만들고, 순서는 템플릿 → 촬영 시각 → 현장 → 메모 → 위경도 → 시간 기준입니다. 마지막 줄이 `시간 기준 네트워크 확인` 같은 시간 출처 줄이고 출처가 없으면 `시간 기준 미상`으로 남습니다.
- **기존 시계 원천과의 구분**: 촬영 순간 시계를 읽은 원천은 `ClockSource`(OS 네트워크·오프라인·네트워크 확인 불가)로 이름을 바꿔 그대로 두고(워터마크 문구 변경 없음), 보고서에는 `TimeTrust`를 거쳐 `TimeSource`로 매핑해 싣습니다. `SessionShot.exportItem()`이 그 매핑을 담당합니다.
- `versionCode = 4`, `versionName = "0.3.1"`. 패키지명과 서명 키(`debug.keystore`, `CN=Android Debug`)는 v0.3.0과 같아 **v0.3.0 위에 그대로 덮어 설치**됩니다. (v0.3.1 APK는 `assembleDebug` 빌드입니다.)

## v0.3.0에서 달라진 점

### 1. 타임마크(Timemark)식 다크 촬영 화면
- 카메라 미리보기 왼쪽 아래에 **라이브 워터마크**를 띄웁니다. 템플릿 이름, 현재 시각(1초마다 갱신, 템플릿에 따라 초 표시), 현장명, 메모, 시간 기준이 촬영되는 사진과 **같은 문구·같은 순서**로 보입니다.
- **템플릿 3종 즉시 전환**: `입고검수`(초 표시·기본 메모 "이상 없음") · `작업완료`(분 표시) · `불량기록`(초 표시·기본 메모 "파손 흠집 확인"). 고른 템플릿과 현장명은 다음 실행에도 기억합니다.
- **현장명·메모 입력 칸**을 날짜 모드에 두었고, 입력하는 대로 라이브 워터마크에 반영됩니다.
- **신뢰 시각 색 표시**: 라이브 시계와 시간 기준 줄이 `네트워크 확인(흰색/초록)` · `미확인(노랑)` · `기기 시계 변경·차이 경고(주황빛 빨강)`으로 구분됩니다.
- **손전등(⚡)과 전후면 카메라 전환(⇄)** 버튼을 추가했습니다.
- 3분할 모드 막대를 첫 화면에 크게 두었습니다: **`날짜` | `사진 측정` | `AR 줄자`**.

### 2. 촬영 직후 내보내기 — PDF · ZIP · 카카오톡 공유
- 날짜 모드로 촬영하면 저장 스낵만 뜨고(v0.6.3부터), **촬영 결과 시트**는 썸네일·장수 배지나 메인 화면 버튼으로 엽니다. 이번 세션에 찍은 사진이 메모리 목록에 쌓이고, 썸네일 줄에서 골라 내보낼 수 있습니다.
  - 썸네일을 누르면 **선택/해제**(고른 사진만 내보냄), 길게 누르면 이번 세션에서 뺍니다(이미 저장된 파일은 그대로). `전체 선택/전체 해제` 버튼.
  - **원본 ↔ 워터마크 사본** 전환 미리보기.
  - **PDF 저장**: 선택한 사진을 A4 한 쪽씩 담고, 사진 아래에 템플릿·촬영 시각·현장·메모·위치·시간 기준을 적은 현장 보고서. v0.3.1부터 마지막 줄에 시간 출처(`네트워크 확인` / `미확인 기기 시간` / `기기 시계 변경 경고`)가 들어갑니다.
  - **ZIP 저장**: `01_inbound_check_20261225_143507.jpg` 꼴의 사진들과 엑셀용 `manifest.csv`(BOM 포함)를 한 묶음으로.
  - **카톡 공유**: 1장이면 JPEG, 여러 장이면 `ACTION_SEND_MULTIPLE`로 사진을 한 번에 보냅니다. 주소가 없으면 ZIP 하나로 묶어 보내고, 카카오톡이 없으면 일반 공유 창을 띄웁니다.
  - **전/후 비교**: 선택한 사진이 2장 이상이면 처음 사진을 `전`, 마지막 사진을 `후`로 좌우 비교 사진을 만들어 `Pictures/LogiScam`에 저장합니다.
- 메인 화면의 `PDF·ZIP · N장` · `사진 N장` · `카톡 공유` 버튼으로도 같은 시트를 엽니다.
- PDF·ZIP은 `Downloads/LogiScam`에 저장합니다(Android 10 이상 MediaStore). Android 9 이하에서는 앱 캐시 `share` 폴더에 써서 `FileProvider` 주소로 공유합니다.

### 3. 실시간 AR 줄자 (`ARMeasureActivity`, ARCore)
- `com.google.ar:core:1.45.0`을 추가했습니다(Sceneform/Filament 같은 무거운 3D 라이브러리 없이 `GLSurfaceView` + 최소 셰이더로 카메라 배경만 그리고, 측정선·라벨은 일반 `Canvas` 오버레이로 그립니다).
- 수평·수직 평면 인식(`PlaneFindingMode.HORIZONTAL_AND_VERTICAL`), 화면 중앙 조준점과 평면 점 표시.
- **탭 → A점**, 이동하면 **실시간 미리보기 선과 cm/mm 길이**, **다시 탭 → B점 고정**. 여러 구간 누적, `되돌리기`, `지우기`, `측정 사진 저장`(카메라 프레임 위에 측정선·합계·시각·시간 기준을 구워 `Pictures/LogiScam`에 저장).
- 화면 위 카드에 실시간 길이·구간 수·합계를 보여 줍니다.
- **ARCore가 없는 기기**에서는 안내 카드를 띄우고 `사진 측정으로 전환` 버튼 한 번으로 사진 측정 모드에 들어갑니다. 매니페스트에 `android.hardware.camera.ar`를 `required=false`, `com.google.ar.core`를 `optional`로 두어 **ARCore가 없어도 APK는 모든 기기에 설치됩니다**.
- ARCore가 설치돼 있지 않으면 `ArCoreApk.requestInstall`로 설치를 안내하고, 거절하면 같은 안내 카드를 보여 줍니다.

### 4. 그 밖에
- 워터마크는 팰린의 `WatermarkTemplate`·`WatermarkRenderer`·`ExportPlan`·`PdfReportWriter`·`ZipReportWriter`·`ExportStore`·`ShareHelper`를 실제 화면에 연결한 것입니다(v0.2.0에서는 라이브러리로만 존재).
- `versionCode = 3`, `versionName = "0.3.0"`. 패키지명과 서명 키(`debug.keystore`, `CN=Android Debug`)는 v0.1.0/v0.2.0과 같아 **v0.2.0 위에 그대로 덮어 설치**됩니다.
- 새 순수 로직 `ShotSession`(세션 목록·선택·내보내기 계획), `ArMeasure`/`ArProjection`(거리·표시·투영), `TimeTrust`(시각 신뢰 등급), `BeforeAfterPlan`(전/후 비교 계획)과 단위 테스트를 추가했습니다.

## 타임마크(Timemark) 대비 점검

| 타임마크 기능 | v0.3.0 | 비고 |
| --- | --- | --- |
| 라이브 워터마크 미리보기·메모 | 있음 | 현장명·메모 입력, 템플릿별 기본 메모 |
| 템플릿 즉시 전환 | 있음 | 입고검수·작업완료·불량기록, 마지막 선택 기억 |
| 신뢰 시각(네트워크 우선·시계 변경 감지·오프라인 표시) | 있음 | OS 네트워크 시각(Android 13+)·경고·색 구분 |
| 촬영 직후 카톡 공유·PDF/ZIP 보고서 | 있음 | 선택 내보내기, 1장/여러 장 공유, ZIP 목록 CSV |
| 작업 전/후 비교 | 있음(간단형) | 선택 사진의 첫 장·마지막 장을 좌우 비교 |
| 손전등·전후면 카메라 | 있음 | ⚡ · ⇄ 버튼 |
| 사진 측정(기준물 호모그래피) | 있음 | 타임마크에는 없는 기능 |
| 실시간 AR 줄자 | 있음 | 타임마크에는 없는 기능 |
| 위치(GPS)·주소·회사 로고·워터마크 크기/색 조절 | 위치 없음 | v0.4.2의 GPS 위치 줄은 v0.4.4에서 제거(위치 권한 없음). 글자 크기 5단계 있음. 회사 로고·색 조절은 다음 후보 |
| 사진 위 화살표·자유 메모 표시 | 없음 | 다음 후보 |
| 동영상 타임스탬프·팀 클라우드 검증 | 없음 | 사진 중심·서버 비용 0원 원칙 |

## 들어 있는 기능

### 1. 날짜(워터마크) 모드
- CameraX 프리뷰 위 라이브 워터마크를 1초마다 갱신합니다. 촬영하면 `WatermarkRenderer`가 사진 왼쪽 아래에 메모·시각·날짜/요일·현장명·시간 기준을 박습니다(v0.4.4 형식, 초 없음·요일 표시·위치 없음).
- 스탬프는 스탬프 편집 시트에서 기록 종류·메모·현장명·글자 크기(5단계)를 바꿉니다. 기본 메모 `이상 없음`은 자동으로 박지 않으며, 비우면 메모 줄이 찍히지 않습니다. v0.4.2의 GPS 위치 줄은 v0.4.4에서 제거했습니다.
- 원본 JPEG는 손대지 않고 v0.6.0까지는 `Pictures/LogiScam/LOGISCAM_<id>_original.jpg`와 `..._stamp.jpg`를 따로 저장했습니다. **v0.6.2부터는 워터마크를 구운 `LOGISCAM_<id>_stamp.jpg` 한 장만 저장**하고 원본 파일은 만들지 않습니다(원본 미리보기는 앱 메모리에만, Android 9 이하 저장 권한 별도 요청).
- 시간은 Android 13 이상에서 인터넷 연결이 확인되면 OS 네트워크 시각을 쓰고, 오프라인·확인 불가 기기는 그 사실을 표시합니다. 세션 중 기기 시계가 2초 이상 뛰거나 네트워크 시각과 2초 이상 차이 나면 경고합니다. 앱이 별도 NTP 서버에 접속하지는 않습니다.
- 중력 센서 수평 가이드, 카메라 분석 프레임 기반 저조도·과노출·흐림·흔들림 경고(촬영 버튼은 막지 않음).

### 2. 사진 측정 모드
> v0.4.2부터 상단 3단계 배너(`① 기준물 선택 → ② 네 모서리 (0/4) → ③ 물체 재기`)를 따라가고, 3단계에서 물체 끝~끝을 두 번 탭하면 값이 화면 중앙에 크게 뜹니다.
1. 기준물과 잴 물건을 함께 담아 촬영하면 치수 측정 화면(`MeasureActivity`)으로 이동합니다.
2. OpenCV로 가장 그럴듯한 사각형을 기준물 후보로 제시하고, 못 찾으면 네 모서리를 직접 찍습니다.
3. 기준물은 `운송장 100×150mm`, `A4 용지 210×297mm`, `신용카드 85.6×53.98mm`이며 기본값은 운송장입니다.
4. 호모그래피로 같은 평면의 두 점 거리를 mm·cm로 보여 줍니다. 가로 → 세로 → 높이 세 쌍까지, 점을 끌면 값이 바로 바뀝니다.
5. `되돌리기`, `기준물 다시 지정`, `다시 찍기`가 있고 결과 카드에 `기준물 1개로 추정한 값입니다. 오차 ±1~2cm 정도입니다.` 문구를 표시합니다.
6. 값이 하나 이상 계산되면 **`측정 결과 저장`** 버튼이 나타나고, 누르면 측정선·치수 칩이 그려진 결과 사진과 치수·기준물·고지 오차를 세션에 저장해 촬영 결과 시트 → PDF·ZIP·`manifest.csv`로 내보낼 수 있습니다.

### 3. AR 줄자 모드
- 위 v0.3.0 설명 참고. 거리 표시는 사진 측정과 같은 규칙(10cm 미만 mm, 그 이상 cm, 합계는 1m 이상 m)을 씁니다.

### 보정 설명
`사진 측정` 모드에 처음 들어갈 때와 화면의 `?` 버튼에서 `기준물이 필요한 이유`를 짧게 보여 줍니다. 안내 문장은 `~습니다/~입니다` 체로 통일했습니다.

## 화면과 디자인
- 메인 화면은 어두운 팔레트(`#0B1220 / #151F2F / #1F2D42 / #2B3B53 / #2F6FEB / #8CB8FF / #F5F8FC / #A9BACF / #70839B`)입니다. 사진 측정 화면도 v0.4.0부터 다크로 통일했습니다.
- 워터마크 색은 앱 팔레트(`#26324a` 바탕, `#5b7fae` 강조선)만 씁니다.
- 앱 이름은 `린캠`, 영문 표기는 `LIN CAM`입니다. 패키지명(`com.brinworks.logiscam`)과 저장 폴더(`Pictures/LogiScam`, `Downloads/LogiScam`)는 기존 사진·업데이트 호환을 위해 그대로 둡니다. 한국어·영어 문자열을 모두 둡니다.

## 정확도와 한계 (시험본)
- **사진 측정은 단일 평면 가정입니다.** 기준물의 네 모서리로 만든 호모그래피는 기준물과 같은 평면 위의 두 점 거리만 일관되게 계산합니다. 다른 면(옆면·윗면)에 있는 변은 오차가 커집니다.
- 기준물에서 멀리 떨어진 곳을 잴수록 원근 외삽 때문에 오차가 커집니다. 0.5~1.0m 촬영 거리와 기준물 가까이를 권합니다.
- **v0.10.0 AI 자동 측정의 한계**: AI는 손 21관절과 사물 박스(축 정렬 사각형)만 주므로, 손과 사물이 같은 거리에 있지 않으면 원근감 오차가 커집니다(같은 거리 안내 문구 표시). 사물 박스는 가로·세로 변에 맞춘 축 정렬 상자라 기울어진 물체는 과대·과소 추정될 수 있고, 에지 보정(±4%, 최대 24px)은 밝기 경계가 뚜렷할 때만 동작합니다. 브린폰 실기기 추론 속도·인식률·정확도는 아직 미검증입니다.
- v0.6.0에서 AR 줄자(ARCore) 모드를 제거했습니다.
- 네트워크 시각은 OS가 받아 둔 동기화 값일 수 있고, 이번 촬영에서 NTP 패킷이 오갔거나 시계가 조작 불가임을 보증하지 않습니다.
- 저조도·흔들림 기준값과 수평 판정 범위는 출발값이며, 창고 실사진과 실기기로 보정이 필요합니다.
- **초기 빌드 환경에는 실기기와 에뮬레이터가 없어** 카메라 미리보기, 워터마크 굽기, 저장(MediaStore·Android 9 경로), PDF·ZIP·공유 인텐트, 손전등·전후면 전환, 화면 배치를 직접 실행 검증하지 못했습니다. 순수 계산 로직만 단위 테스트로 검증했고, 레이아웃·문자열·리소스 참조는 정적 점검과 Robolectric 계약 테스트로 확인했습니다. (v0.4.4 이후는 브린폰 실기기로 확인하며, v0.6.0도 브린폰에서 확인했습니다.)
- **v0.4.2의 실기기 미검증 항목**: 기기마다 실제로 노출되는 줌 배율(0.6x·2x·3x), 핀치 줌 체감, 위치 권한 창과 실제 지오코딩 주소, 새 측정 화면의 여백·가독성을 브린폰 실기기에서 확인하지 못했습니다.

## 권한과 개인정보
- `CAMERA` — 촬영과 동영상 녹화에만 사용합니다.
- `RECORD_AUDIO` — v0.5.0 동영상 소리 녹음에만 사용합니다. 거부해도 무음 동영상 녹화는 됩니다.
- `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion=28`) — Android 9 이하에서 `Pictures/LogiScam`·`Movies/LogiScam`에 저장할 때만 사용합니다.
- `ACCESS_NETWORK_STATE` — Android 13 이상에서 OS 네트워크 시각을 읽어도 되는 연결인지 확인할 때만 사용합니다.
- `INTERNET` (v0.5.2) — 스탬프 주소를 만들 때 `Geocoder` 역지오코딩에만 사용합니다. 그 밖의 서버 호출은 없습니다.
- `ACCESS_COARSE_LOCATION`·`ACCESS_FINE_LOCATION` (v0.5.2) — 스탬프 주소(시·군·구+읍·면·동·리)에만 사용합니다. 거부해도 촬영·저장은 정상이고 주소 줄만 빠집니다. v0.4.4에서 제거했었다가 v0.5.2에서 주소 스탬프용으로 다시 넣었습니다.
- v0.10.0 온디바이스 AI — MediaPipe tasks-vision 0.10.21(Apache 2.0)과 모델 2개(`hand_landmarker.task` 7,819,105 B·`efficientdet_lite0.tflite` 4,602,795 B)를 앱에 포함하며, 추론은 기기 안에서만 하고 사진을 서버로 보내지 않습니다. 새 권한은 없습니다.
- 연락처, 문자, 전체 저장소 접근 권한은 없습니다. 광고·추적·계정·서버도 없습니다.
- ARCore(`com.google.ar:core`)는 **v0.6.0에서 제거**했습니다. 앱에 ARCore 라이브러리·`com.google.ar.core` 메타데이터·`ARMeasureActivity`가 없습니다.
- 모든 계산과 보고서 생성은 기기 안에서만 합니다.

## 빌드
요구 환경: JDK 17, Android SDK platform 34 + build-tools 34.0.0, Gradle 8.9(래퍼 포함).

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
./gradlew testDebugUnitTest assembleDebug assembleRelease --max-workers=1
# 산출물: app/build/outputs/apk/debug/app-debug.apk (v0.10.0 로컬분), app/build/outputs/apk/release/app-release.apk
```

- Kotlin, AGP 8.5.2, Gradle 8.9, compileSdk/targetSdk 34, minSdk 26.
- 이 환경은 메모리 3GB라 `gradle.properties`에 `-Xmx900m`, `org.gradle.workers.max=1`, `kotlin.compiler.execution.strategy=in-process`를 두었습니다. 메모리가 넉넉한 PC에서는 값을 올려도 됩니다.
- APK에는 `arm64-v8a`, `armeabi-v7a` OpenCV 네이티브 라이브러리가 담깁니다. v0.6.0에서 ARCore(`com.google.ar:core`)를 빼 debug APK가 44,191,125 → 43,621,385바이트로 줄었고, v0.6.2는 43,622,465바이트, v0.6.4는 43,643,040바이트, v0.6.6은 43,678,132바이트, v0.6.7은 43,719,400바이트, v0.7.0은 43,768,652바이트, v0.8.0은 43,837,578바이트, v0.9.0은 43,996,629바이트, v0.9.1은 43,995,845바이트, v0.9.2는 44,012,797바이트, **v0.10.0은 80,195,804바이트**(온디바이스 AI 모델 2개 12.4MB + MediaPipe JNI 2개 21.0MB)입니다.
- v0.3.0까지는 릴리스 APK를 배포했고, v0.3.1·v0.3.2는 `assembleDebug` 산출물을 배포했습니다. 두 빌드 모두 같은 `debug.keystore`로 서명해 덮어 설치됩니다.
- 릴리스 APK도 저장소의 `debug.keystore`(Android 공개 테스트 키, `CN=Android Debug`)로 서명했습니다. 정식 배포 전에는 별도 키로 바꿔야 합니다.

## 단위 테스트
`./gradlew testDebugUnitTest --offline` 결과 **601개 통과(실패 0, 66개 테스트 클래스)** (v0.10.0 — v0.9.2 550개 + `V0100AiMeasureTest` 17개 + `AiMeasureAnalyzerTest` 27개 + `BoxEdgeRefinerTest` 7개).

| 테스트 | 개수 | 내용 |
| --- | --- | --- |
| `V0100AiMeasureTest` | 17 | v0.10.0 가짜 AI 엔진으로 화면 흐름(성공 한 번에 채우기·로딩 칩·버튼 비활성·손 길이 없으면 시트·실패 안내·드래그 보정·되돌리기·저장 전달·4개 언어 미리보기 렌더·JVM 실제 MediaPipe 정직 실패), 레이아웃 계약 |
| `AiMeasureAnalyzerTest` | 27 | v0.10.0 손 21관절 끝점(검지·한 뼘)·신뢰도 문턱·사물 박스 선택(IoU 제외·면적·중심·순위)·치수 계산·실패 사유·박스↔측정점 변환 |
| `BoxEdgeRefinerTest` | 7 | v0.10.0 밝기 경계 보정·흐린 경계 유지·최소 크기·탐색 반지름 상한·ARGB→밝기 변환 |
| `V090IntroDriveTest` | 20 | v0.9.0 DriveConfig 미등록·범위, 폴더 정책·이름 안전·표시 경로, 설정 기본값·저장, 큐 영속·중복·백오프·포기·깨진 JSON, 작업자 건너뛰기·Wi-Fi 제한·업로드·날짜 폴더 캐시·401 중단, PKCE RFC 벡터·인증 URL 최소 범위·토큰 교환/갱신·리다이렉트 state, REST about/files/create/multipart, 시트 UI 바인딩, 384dp 4개 언어 레이아웃, 인트로 최초·재실행·다시 보기·미등록 안내, 더보기→드라이브 시트, 4개 언어 417키, 미리보기 PNG 2장, 소스 계약(Robolectric) |
| `V080FieldCamTest` | 25 | v0.8.0 자동 파일명·특수문자·길이·번호 파싱·분류 경로·주소→현장명, 카운터 증가·수정·범위, 설정 기본값·저장, 현장보드 4개 언어·빈 값·토글·stampKey, 렌더러 보드 픽셀·미리보기 일치, PhotoStore 파일명·DCIM 분류·안전 폴백, TTS 문구, 현장 필·번호 수정 대화상자, 터치 잠금·볼륨키 소비, 더보기→현장 설정 저장, 384dp 4개 언어 칩 맞춤·상단바 유지, EXIF GPS 제거 LE/BE·XMP·손상 입력, ShareSplit·100장 분할 대화상자, 4개 언어 356키, 소스 계약(Robolectric) |
| `V070WatermarkAiTest` | 21 | v0.7.0 항목 토글 6개 기본값·prefs 저장/로드, 6종 템플릿 4개 언어·`fromId`, 4개 언어 310키 일치, composer 토글·좌표 줄·stampKey, 렌더러 토글별 픽셀·모두 끄면 원본 동일·DateStampRenderer·WatermarkPreviewView 실시간, 편집 시트 UI 바인딩·콜백·384dp 4개 언어 칩 맞춤, 보정 4모드 라벨·분석(역광/어두움/밝음)·WB·노출/대비/채도·극단 입력 안전, Bitmap 보정, 결과 시트 칩·비교 스위치·모드 저장, 384dp 상단바, 보정→워터마크 순서·금지 SDK 없음 소스 계약(Robolectric) |
| `V067MongolianAndOsmTest` | 34 | v0.6.7 몽골어 288키·형식 지정자·줄바꿈 4개 언어 일치, `AppLanguage`·`LocaleHelper` `mn-MN`, 언어 선택 시트 4행, 몽골어 선택 저장·재생성·촬영 목록 유지, 384dp 상단바 4개 언어 겹침 실측(ko/en/zh/mn), 실기기 재현 영문 주소 순서 수정·`hierarchyRank`, `hasHan`/`hasCyrillic`, `needsSecondaryLookup`/`chooseAddress`, 실제 Nominatim 응답(모전리) 파서, 빈 값·잘못된 JSON·비해당 문자 폴백, 가짜 fetcher로 URL·User-Agent·2초 throttle·실패 안전성, 캐시 키 `mn-MN`·오프라인 폴백, 몽골어 core 문구 전수, 소스 계약(Robolectric) |
| `V065ProGateTest` | 14 | v0.6.5 PRO 권한 기본 무료·저장/토글, 5기능 잠금 판정, 폴더 이름 정리(날짜·현장명·예약 문자), 무료 배지·잠금 시트(이유 문구), PRO CSV 저장(BOM·헤더·파일명·MIME·경로), PRO 시트 바인딩, 3개 언어 문구·키, 384dp 상단바 겹침 실측(ko/en/zh), 상단 PRO 배지→시트→스위치 저장, 더보기 PRO/자동 폴더 행, 미리보기 즉시 반영, 결제·광고 SDK 없음 소스 계약(Robolectric) |
| `V066AddressLocaleTest` | 11 | v0.6.6 영어·중국어·혼용 주소 포맷, 빈 값 null, 언어별 위경도 폴백, 캐시 재사용 언어 태그, 로캘 태그 ko/en/zh-CN, 다른 언어 캐시 주소 폐기·좌표 유지, 옛 캐시(태그 없음) 재조회, 소스 계약, MainActivity가 현재 앱 언어로 공급자 시작, EN 하단 탭 384dp 잘림 없음(Robolectric) |
| `V063NoAutoExportTest` | 5 | v0.6.3 날짜 촬영 직후 결과 시트 자동 열림 없음(저장 스낵만)·썸네일/장수 배지로 열기·도움말 문구·버전 계약(Robolectric) |
| `V064LanguageTest` | 13 | v0.6.4 중국어 문자열 260키·형식 자리표시자·워터마크/측정/CSV 문구, `zh-CN` 리소스, 언어 칩 위치·384dp 겹침, 언어 시트, 촬영 중 차단·촬영 목록 유지(Robolectric) |
| `V061BackResetTest` | 9 | v0.6.1 뒤로가기 정책(`IGNORE_BUSY`/`CLEAR_SESSION`/`EXIT`)·진행 중 보호·빈 목록 종료·목록 초기화·스낵바 문자열 계약(Robolectric) |
| `V062StampOnlyTest` | 5 | v0.6.2 날짜 사진 워터마크 1장만 저장(`_stamp.jpg`)·원본 미저장·파일 이름·실패 안내·버전 계약(Robolectric) |
| `PhotoFrameTest` | 5 | v0.5.3 3:4 뷰파인더 프레임 계산(세로 화면 가장 큰 3:4 박스 가운데 정렬·상단바/하단 독 사이 여백) |
| `PhotoQualityTest` | 5 | v0.5.3 고화질·표준·절약 3단계 해상도 상한·JPEG 품질·저장값 복원·한/영 라벨 |
| `V053FeaturesTest` | 7 | v0.5.3 매니페스트 버전/권한 무변화·화질 칩 표시 모드·화질 시트·더보기 행·설정 저장 계약 |
| `V053PreviewTest` | 5 | v0.5.3 Robolectric NATIVE 렌더 3:4 미리보기 vs 저장 사진 스탬프 1:1(±1%)·`도립리` 주소·화질 칩 |
| `AddressFormatTest` | 11 | v0.5.2~v0.5.3 역지오코딩 조각 → 시·군·구+읍·면·동·리 짧은 주소, `addressLine`에서 리 보강(`도립리`), 국가명·번지·도로명 제거, 위경도 폴백, 한/영 |
| `VideoZoomModelTest` | 6 | v0.5.2 동영상 0.6× 초광각 세 갈래(논리 배율·물리 카메라 전환·미지원), 녹화 중 전환 잠금 |
| `V052PreviewTest` | 6 | v0.5.2 Robolectric NATIVE 렌더 미리보기 주소 줄·시간 기준 줄 제거·목록 초기화 다이얼로그 |
| `V052FeaturesTest` | 3 | v0.5.2 매니페스트 권한/버전·목록 초기화·동영상 0.6× 칩 계약 |
| `V051MeasureControlsTest` | 8 | v0.5.1 값 칸 `약`/숫자/단위 분리·알약 배지·기준물 한 줄 접기·활성 축 강조 |
| `MeasureFlowSideFocusTest` | 12 | v0.5.1 가로/세로/높이 칸 탭 축 전환·재측정·높이 건너뛰기 해제 |
| `RecordingTimelineTest` | 7 | v0.5.0 녹화 상태 전이(IDLE/RECORDING/PAUSED/FINISHING), 일시정지 누적 오프셋, `MM:SS` 포맷 |
| `VideoQualityTest` | 5 | 540P/720P/1080P 세로·가로 해상도·비트레이트·`next` 순환·저장값 복원 |
| `VideoSizeChooserTest` | 6 | 화질에 맞는 16:9 카메라 버퍼 선택·폴백 |
| `VideoExportPlanTest` | 6 | `LINCAM_yyyyMMdd_HHmmss.mp4` 파일 이름·`Movies/LogiScam`·공유 문구·중복 이름 |
| `WatermarkTextureLayoutTest` | 5 | 워터마크 텍스처 크기(62% 폭 비율)·위치·캔버스 이동·NDC 좌표·스탬프 갱신 키 |
| `VideoPreviewTransformTest` | 3 | TextureView 가운데 크롭 배율·세로 버퍼 회전 크기 |
| `V050VideoLayoutTest` | 10 | v0.5.0/v0.6.0 모드 세그먼트 3탭(`동영상`·`날짜`·`사진 측정`) 순서·가중치·384dp 폭 글자 맞춤·동영상 UI 기본 숨김·컨트롤 상태표(`VideoControlsUi`)·저장 시트·매니페스트 권한/버전 0.6.0(17)(Robolectric) |
| `V050VideoPreviewTest` | 3 | v0.5.0 Robolectric NATIVE 렌더 미리보기 5장·텍스처 합성 픽셀 일치 검증 |
| `LinearScaleMeasureTest` | 14 | v0.4.3 내 손 길이 입력 검증(3.0~30.0·빈 값·문자), 비례 계산, 0/음수/짧은 픽셀 방어, `약 XX.X cm`·칸 분리·한/영 라벨 |
| `MeasureFlowHandTest` | 14 | v0.4.3 내 손 2탭+2탭 상태머신, 자동 3단계 전이, 너무 짧은 점 거부·재입력, 드래그 재계산, 되돌리기, 카드 4모서리 흐름 보존 |
| `PhotoMeasurementHandTest` | 9 | 내 손 기준 라벨(`내 검지 기준 (추정) 7.8 cm`), `±5~10%`, `약 24.3 cm` 요약·PDF·CSV·시트 줄 |
| `V060RemoveArTest` | 4 | v0.6.0 3탭만 존재·AR 탭 없음, AR 문자열/레이아웃 리소스 제거, `ARMeasureActivity`·`com.google.ar.core` 메타데이터 없음·권한 유지, `help_usage_body`에 AR 없음(Robolectric) |
| `V054CrashFixTest` | 3 | v0.5.4 `Consumer.accept(null)` 예외 없음·`onCurrentLocation(null)` 무시·실제 위치 스냅샷 갱신 |
| `HandReferenceStoreTest` | 4 | 내 손 길이 로컬 영구 저장·검증·손상 값 처리(Robolectric) |
| `MainActivitySmokeTest` | 5 | 메인 화면 생성·스탬프/더보기 시트 열기·오른쪽 스택 버튼 스모크 + v0.4.5 비활성 세그먼트 밝은 색 + v0.5.0 동영상 탭 전환(Robolectric) |
| `V045UiPolishTest` | 3 | v0.4.5 좁은 화면 가이드 카드 내부 스크롤 실측·긴 화면 중앙 정렬·하단 독 라벨 흰 타일 위 렌더 대비(사진 11.9:1·스탬프 11.7:1) |
| `MeasureActivitySmokeTest` | 3 | 측정 화면 1단계 스모크 + 내 손 저장/미저장 표시·수정 버튼·안내 문구(Robolectric) |
| `UiLayoutContractTest` | 13 | 메인 하단 독·오른쪽 세로 줌 스택, 스탬프 편집 시트(미리보기·기록 종류·메모·현장명·크기 5단계), 3단계 배너·안내 카드·중앙 결과 뷰, 내 손 칩·길이 입력 시트, 기준물 행 수정 버튼, v0.4.5 가이드 카드 스크롤 컨테이너·독 라벨 색·스크림 방향 (v0.6.0: AR 레이아웃 계약 2개 삭제) |
| `ZoomControlTest` | 5 | 지원 배율 필터·클램프·표시 포맷 |
| `MeasureFlowTest` | 14 | 3단계 전이, 자동 감지, 흐트러진 4모서리 정렬, 퇴화 사각형 거부, 2탭 값 계산, 높이 건너뛰기·되돌리기 |
| `MeasureCellTextTest` | 5 | 측정값 숫자·단위 분리(mm/cm, 자동 축소) |
| `MeasureSavePolicyTest` | 4 | 저장 최소 조건(가로·세로 두 값) |
| `DetectionConfidenceTest` | 3 | 기준물 자동 검출 신뢰도 문턱(0.08) |
| `WatermarkV1Test` | 10 | v0.4.4 스탬프 문구(초 없음·요일 7일 전수·메모/현장 줄)·시간 신뢰 색 등급·큰 비율(시계 11.5% W)·5단계 배율 |
| `StampSizeTest` | 4 | 글자 크기 5단계 순서·기본 보통·저장 단계 복원·한/영 라벨·이전 기본 메모 정리 |
| `GeometryTest` | 5 | 네 모서리 시계 방향 정렬, 다각형 넓이, 볼록 사각형 판정, 변 길이 평균 |
| `HomographyTest` | 5 | 알려진 사영 변환의 역변환 복원, 퇴화 입력 거부, 운송장·A4·카드 축척과 거리 계산, 뒤섞인 모서리 순서 |
| `ReferenceSpecTest` | 6 | 기준물 규격·긴 변 방향, 한/영 기준물 이름, mm/cm 표시, 세 변 요약 문자열 |
| `DateStampFormatterTest` | 2 | 요일 포함 고정 날짜 서식과 0 채움 |
| `CaptureClockTest` | 11 | 네트워크 우선/오프셋, 오프라인·확인 불가 경로, 시계 변경 감지, 2초 경계 |
| `SizingEvidenceGateTest` | 9 | 거리 0.5~1.0m 경계, 기준물 미확정·다른 상자, 같은 평면만 허용, 시점 부족·가림·깊이 실패 |
| `LevelIndicatorTest` | 10 | 중력 벡터 → 롤·피치, 세로 0°·가로 ±90° 수평 판정, 허용 범위 경계, 평활화와 ±180° 처리 |
| `ShotQualityTest` | 10 | 평균 밝기·어두운/과노출 비율·라플라시안 분산(흐림)·프레임 차이(흔들림) 경고 단계 |
| `AppLanguageTest` | 8 | 언어 태그 해석(중국어 `zh-CN`·`zh-Hans`·`zh-SG`·몽골어 `mn` 포함), 저장 언어 우선, 시스템 언어 폴백, 한↔영↔중↔몽 4순환·`MN` 칩 라벨 |
| `WatermarkTemplateTest` | 8 | 템플릿 3종 제목, 줄 순서(메모→날짜·시간·요일→현장→시간 기준), 위치 줄 없음, 시간 출처 경고, 영문·시간대 |
| `ExportPlanTest` | 16 | PDF·ZIP 파일명, ZIP 항목명(측정 사진 포함), CSV BOM·요일 포함 촬영시각·측정 칸(위치 열 제거), PDF 번호 줄·원본 보관 줄·측정 줄 |
| `ShotSessionTest` | 17 | 세션 번호·선택·토글·삭제, 측정 사진 추가·제목·내보내기 매핑, ZIP 이름·CSV, 공유 문구, PDF 설명 줄 |
| `PhotoMeasurementTest` | 8 | 측정값 요약, 기준물·오차 문구(한/영), PDF 설명 줄, 시트 한 줄, CSV 칸, 고지 문장 |
| `LabelLayoutTest` | 5 | 치수 칩 겹침 방지 배치, 화면 밖 클램프, 기준점 정렬 |
| `ShareConfirmTest` | 4 | 카톡 공유 전 사진 수·워터마크 사본 여부 확인 문구(한/영) |
| `TimeTrustTest` | 7 | 시각 신뢰 등급(네트워크 확인·미확인·경고) 판정, 보고서용 `TimeSource` 매핑 |
| `BeforeAfterPlanTest` | 7 | 전/후 사진 고르기, 파일명, 라벨·제목·설명 줄(초 없음) 한/영, 측정 사진 제목 |

OpenCV 자동 사각형 검출과 카메라·MediaStore·공유는 Android 기기 기능이라 JVM 단위 테스트에서 실행하지 못했습니다. 실기기에서 검증할 항목입니다. (v0.6.0에서 ARCore 관련 코드·테스트를 삭제했습니다.)

## 구조
```
app/src/main/java/com/brinworks/logiscam/
  core/       Geometry, Homography, ReferenceSpec, PlaneCalibration, LinearScaleMeasure, DateStampFormatter,
              CaptureClock, SizingEvidenceGate, LevelIndicator, ShotQuality, AppLanguage,
              WatermarkTemplate, ExportPlan, TimeSource, ShotSession, TimeTrust, BeforeAfterPlan,
              PhotoMeasurement, StampSize, LabelLayout, ShareConfirm, AiMeasureAnalyzer, BoxEdgeRefiner,
              RecordingTimeline, VideoQuality, VideoSizeChooser, VideoExportPlan, WatermarkTextureLayout, VideoPreviewTransform, AddressFormat, VideoZoomModel, PhotoFrame, PhotoQuality, ProEntitlement (순수 Kotlin)
  detect/     ReferenceDetector (OpenCV 윤곽 기반 사각형 후보 검출), AiMeasureService·MediaPipeAiEngine (v0.10.0 온디바이스 AI — Hand Landmarker 21관절·EfficientDet-Lite0 사물 감지)
  ui/         MeasureView, CameraOverlayView, HandLengthSheet, ReferenceGuideView, GuideText, HelpCopy, WatermarkPreviewView, ShutterButton, VideoShutterButton, VideoControlsUi, PhotoQualitySheetUi, LanguageSheetUi, ProSheetUi
  util/       DateStampRenderer, PhotoStore, PhotoEncoder, CameraBitmap, AndroidCaptureClock,
              LocaleHelper, ShotQualityAnalyzer, WatermarkRenderer,
              PdfReportWriter, ZipReportWriter, ExportStore, ShareHelper,
              BeforeAfterComposer,
              VideoRecorderEngine, VideoModeController, VideoMuxerSink, VideoAudioRecorder, VideoWatermarkTexture, VideoStore, LocationAddressProvider
  MainActivity.kt (타임마크 UI·세션·내보내기), MeasureActivity.kt (사진 측정)
app/src/test/  단위 테스트(601개, 66클래스)
docs/          GitHub Pages 설치 페이지와 APK
```

## 제3자 라이선스
- OpenCV 4.9.0 for Android — Apache License 2.0. 자동 사각형 검출에만 사용합니다.
- MediaPipe Tasks Vision 0.10.21 (`com.google.mediapipe:tasks-vision`) — Apache License 2.0. 온디바이스 AI 추론에만 사용합니다.
- MediaPipe 모델 2개 — Hand Landmarker(`hand_landmarker.task`, float16)와 EfficientDet-Lite0(`efficientdet_lite0.tflite`, int8), Google LLC / MediaPipe, Apache License 2.0. 원본 그대로이며 고지는 `app/src/main/assets/AI_MODELS_NOTICE.txt`에 있습니다.
- AndroidX CameraX, Core/AppCompat — Apache License 2.0.
- Material Components — Apache License 2.0.
