# 로지스캠 (LOGISCAM) — 시험본 v0.2.0

브린웍스(BRINWORKS)의 물류센터용 카메라 앱 시험본입니다. 패키지명은 `com.brinworks.logiscam`입니다.

**사진 한 장으로 치수가 나옵니다.**

- 설치 페이지: https://kazu6700-crypto.github.io/logiscam/
- APK: https://kazu6700-crypto.github.io/logiscam/logiscam-v0.2.0.apk
- SHA-256: `d505e3af53aeff567fe7b61d889dfc178d48f16fe4d4d98fe890700f2bbab1ab`

> 아직 시험본입니다. 정확도를 보장하지 않으며, 기준물 1개로 추정한 값은 오차 ±1~2cm 정도가 날 수 있습니다.

## v0.2.0에서 달라진 점

### 1. 촬영 시각 — 네트워크 기준 시각과 원본 분리
- Android 13 이상에서 인터넷 연결이 확인되면 OS 네트워크 시각을 사용하고, 오프라인·확인 불가 기기는 그 사실을 사진과 미리보기에 함께 표시합니다. 앱이 별도 NTP 서버에 접속하지는 않습니다.
- 세션 중 기기 시계가 2초 이상 뛰거나 네트워크 시각과 2초 이상 차이 나면 경고를 표시합니다.
- 원본 JPEG는 손대지 않고, 날짜·시간과 시간 출처를 넣은 사본을 따로 저장합니다(`Pictures/LogiScam/LOGISCAM_<id>_original.jpg`, `..._stamp.jpg`).
- 사이즈 모드로 넘기는 사진도 재압축 없이 촬영 JPEG를 그대로 전달하고, 회전은 표시할 때만 적용합니다.

### 2. 촬영 보조 — 수평 가이드와 저조도·흔들림 경고
- 중력 센서로 좌우 기울기(세로 0°, 가로 ±90° 모두 수평)를 계산해 촬영 화면 아래에 안내를 띄웁니다.
- 카메라 분석 프레임에서 평균 밝기·어두운 픽셀 비율·과노출 비율·라플라시안 분산(흐림)·직전 프레임 차이(흔들림)를 계산해 경고합니다.
- 경고는 표시만 하고 촬영 버튼을 막지 않습니다. 분석용 CameraX 사용을 붙이지 못하는 기기에서는 기존처럼 미리보기·촬영만으로 엽니다.

### 3. 한/영 문자열 리소스
- `values/strings.xml`(한국어)와 `values-en/strings.xml`(영어)를 둡니다. 시스템 언어에 맞춰 앱 이름·안내 문구를 읽습니다.

### 4. 라이브러리로만 들어간 코드 (화면 연결은 다음 단계)
- 현장 워터마크 템플릿 3종(입고검수·작업완료·불량기록)과 워터마크 렌더러
- PDF/ZIP 보고서 내보내기, `Downloads/LogiScam` 저장, 카카오톡 공유 인텐트(매니페스트 `<queries>` 포함)
- 사이즈 판정 게이트(근거가 부족하면 치수를 보류하는 순수 Kotlin 판정)
- 위 기능은 단위 테스트로 검증했지만 아직 앱 화면에서 호출하지 않습니다. 위치 권한도 선언하지 않았습니다.

## 들어 있는 기능

### 1. 날짜 모드
- CameraX 프리뷰로 촬영하고, 사진 오른쪽 아래에 `2026.12.21 15:14 +09:00` 형식의 날짜·시간과 시간 출처를 박습니다.
- `MediaStore`로 `Pictures/LogiScam` 폴더에 원본과 사본을 JPEG로 저장합니다(Android 9 이하에서는 저장 권한을 따로 요청합니다).
- 저장한 사본을 화면에서 미리 봅니다. 공유·삭제 기능은 없습니다.

### 2. 사이즈 모드
1. 기준물과 잴 물건을 함께 담아 촬영합니다.
2. OpenCV로 가장 그럴듯한 사각형을 찾아 기준물 후보로 제시합니다. 찾지 못하면 사용자가 네 모서리를 직접 찍습니다.
3. 기준물 종류는 `운송장 100×150mm`, `A4 용지 210×297mm`, `신용카드 85.6×53.98mm` 중 고르며 기본값은 운송장입니다. 긴 변 방향(가로/세로)은 사진에서 자동으로 추정하고, 필요하면 버튼으로 바꿉니다.
4. 기준물의 네 모서리 픽셀을 실제 mm 평면으로 옮기는 호모그래피를 계산합니다(순수 Kotlin, 온디바이스).
5. 두 점을 차례로 찍으면 그 거리를 mm·cm로 표시합니다. 가로 → 세로 → 높이 순서로 세 쌍까지 찍을 수 있고, 점을 끌면 값이 바로 바뀝니다.
6. `되돌리기`, `기준물 다시 지정`, `다시 찍기`를 넣었습니다. 결과 카드에는 항상 `기준물 1개로 추정한 값입니다. 오차 ±1~2cm 정도입니다.` 문구를 표시합니다.
7. 측정값은 저장하지 않습니다. 측정 화면으로 넘기는 사진은 앱 캐시 폴더에만 임시로 둡니다.

### 보정 설명
첫 실행 때와 두 화면의 `?` 버튼에서 `기준물이 필요한 이유`를 짧게 보여 줍니다. 모든 안내 문장은 `~습니다/~입니다` 체로 통일했습니다.

## 화면과 디자인
- 출근온 배경 팔레트를 그대로 씁니다: `#f1f4f9 / #f7f9fc / #ffffff / #26324a / #6b7a90 / #dfe6ef / #eef2f8 / #5b7fae`.
- 게임 요소·과한 일러스트 없이 얇은 모서리 브래킷·십자선·눈금·모노스페이스 작은 숫자만 사용했습니다.
- 앱 이름은 `로지스캠`, 영문 표기는 `LOGISCAM`입니다.

## 정확도와 한계 (시험본)
- **단일 평면 가정입니다.** 기준물의 네 모서리로 만든 호모그래피는 기준물과 **같은 평면** 위의 두 점 거리만 일관되게 계산합니다. 기준물을 상자 정면에 붙이면 그 면의 가로·세로를 잴 수 있지만, 상자의 깊이처럼 다른 평면(옆면·윗면)에 있는 변은 같은 변환을 적용하므로 오차가 커집니다. 이 시험본은 진짜 3D 높이 추정을 하지 않습니다.
- 기준물에서 멀리 떨어진 곳을 잴수록 원근 외삽 때문에 오차가 커집니다. 0.5~1.0m 촬영 거리와 기준물 가까이를 권합니다.
- 기준물이 기울거나 일부가 화면 밖에 나가면 오차가 커집니다.
- 자동 사각형 검출은 가장자리·적응 임계값·Otsu 이진화 윤곽에 `approxPolyDP`를 적용해 넓이·종횡비·네 변 균형으로 점수를 매기는 방식입니다. 실제 물류센터 조명·라벨 인쇄 품질·배경에 따른 검출률은 **실기기에서 검증하지 않았습니다.** 검출에 실패하면 수동 네 모서리 지정으로 계속 사용할 수 있습니다.
- 네트워크 시각은 OS가 받아 둔 동기화 값일 수 있고, 이번 촬영에서 NTP 패킷이 오갔거나 시계가 조작 불가임을 보증하지 않습니다.
- 저조도·흔들림 기준값과 수평 판정 범위는 출발값이며, 창고 실사진과 실기기로 보정이 필요합니다.
- 카메라 촬영·저장·OpenCV 검출·센서·화면 동작은 이 빌드 환경에 실기기와 에뮬레이터가 없어 직접 실행 검증을 하지 못했습니다. 순수 계산 로직만 단위 테스트로 검증했습니다.

## 권한과 개인정보
- `CAMERA` — 촬영에만 사용합니다.
- `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion=28`) — Android 9 이하에서 `Pictures/LogiScam`에 저장할 때만 사용합니다.
- `ACCESS_NETWORK_STATE` — Android 13 이상에서 OS 네트워크 시각을 읽어도 되는 연결인지 확인할 때만 사용합니다.
- `INTERNET`, 위치, 연락처, 문자, 전체 저장소 접근 권한은 없습니다. 광고·추적·계정·서버도 없습니다.
- 모든 계산은 기기 안에서만 합니다.

## 빌드
요구 환경: JDK 17, Android SDK platform 34 + build-tools 34.0.0, Gradle 8.9(래퍼 포함).

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
./gradlew testDebugUnitTest assembleDebug assembleRelease --max-workers=1
# 산출물: app/build/outputs/apk/release/app-release.apk
```

- Kotlin, AGP 8.5.2, Gradle 8.9, compileSdk/targetSdk 34, minSdk 26.
- 이 환경은 메모리 3GB라 `gradle.properties`에 `-Xmx900m`, `org.gradle.workers.max=1`, `kotlin.compiler.execution.strategy=in-process`를 두었습니다. 메모리가 넉넉한 PC에서는 값을 올려도 됩니다.
- APK에는 `arm64-v8a`, `armeabi-v7a` OpenCV 네이티브 라이브러리만 담습니다(약 40MB).
- 릴리스 APK도 저장소의 `debug.keystore`(Android 공개 테스트 키, `CN=Android Debug`)로 서명했습니다. 정식 배포 전에는 별도 키로 바꿔야 합니다.

## 단위 테스트
`./gradlew testDebugUnitTest` 결과 **79개 통과(실패 0)**.

| 테스트 | 개수 | 내용 |
| --- | --- | --- |
| `GeometryTest` | 5 | 네 모서리 시계 방향 정렬, 다각형 넓이, 볼록 사각형 판정, 변 길이 평균 |
| `HomographyTest` | 5 | 알려진 사영 변환의 역변환 복원, 퇴화 입력 거부, 운송장·A4·카드 축척과 거리 계산, 뒤섞인 모서리 순서 |
| `ReferenceSpecTest` | 5 | 기준물 규격·긴 변 방향, mm/cm 표시, 세 변 요약 문자열 |
| `DateStampFormatterTest` | 2 | 고정 날짜 서식과 0 채움 |
| `CaptureClockTest` | 11 | 네트워크 우선/오프셋, 오프라인·확인 불가 경로, 시계 변경 감지, 2초 경계 |
| `SizingEvidenceGateTest` | 9 | 거리 0.5~1.0m 경계, 기준물 미확정·다른 상자, 같은 평면만 허용, 시점 부족·가림·깊이 실패 |
| `LevelIndicatorTest` | 10 | 중력 벡터 → 롤·피치, 세로 0°·가로 ±90° 수평 판정, 허용 범위 경계, 평활화와 ±180° 처리 |
| `ShotQualityTest` | 10 | 평균 밝기·어두운/과노출 비율·라플라시안 분산(흐림)·프레임 차이(흔들림) 경고 단계 |
| `AppLanguageTest` | 5 | 언어 태그 해석, 저장 언어 우선, 시스템 언어 폴백, 한↔영 전환 |
| `WatermarkTemplateTest` | 10 | 템플릿 3종 제목·기본 메모·초 표시, 줄 순서, 위경도 순서·(0,0) 미표기, 시간 출처 경고 |
| `ExportPlanTest` | 7 | PDF·ZIP 파일명, ZIP 항목명, CSV BOM·따옴표 처리, 좌표 빈 칸 |

OpenCV 자동 사각형 검출은 Android 네이티브 라이브러리를 쓰므로 JVM 단위 테스트에서 실행하지 못했습니다. 실기기에서 검증할 항목입니다.

## 구조
```
app/src/main/java/com/brinworks/logiscam/
  core/       Geometry, Homography, ReferenceSpec, PlaneCalibration, DateStampFormatter,
              CaptureClock, SizingEvidenceGate, LevelIndicator, ShotQuality, AppLanguage,
              WatermarkTemplate, ExportPlan (순수 Kotlin)
  detect/     ReferenceDetector (OpenCV 윤곽 기반 사각형 후보 검출)
  ui/         MeasureView, CameraOverlayView, GuideText, HelpCopy
  util/       DateStampRenderer, PhotoStore, CameraBitmap, AndroidCaptureClock,
              LocaleHelper, ShotQualityAnalyzer, WatermarkRenderer,
              PdfReportWriter, ZipReportWriter, ExportStore, ShareHelper
  MainActivity.kt, MeasureActivity.kt
app/src/test/  단위 테스트
docs/          GitHub Pages 설치 페이지와 APK
```

## 제3자 라이선스
- OpenCV 4.9.0 for Android — Apache License 2.0. 자동 사각형 검출에만 사용합니다.
- AndroidX CameraX — Apache License 2.0.
- AndroidX Core/AppCompat, Material Components — Apache License 2.0.
