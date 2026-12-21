# 로지스캠 (LOGISCAM) — 시험본 v0.1.0

브린웍스(BRINWORKS)의 물류센터용 카메라 앱 시험본입니다. 패키지명은 `com.brinworks.logiscam`입니다.

**사진 한 장으로 치수가 나옵니다.**

- 설치 페이지: https://kazu6700-crypto.github.io/logiscam/
- APK: https://kazu6700-crypto.github.io/logiscam/logiscam-v0.1.0.apk
- SHA-256: `a83864c9eb80f9b59a79bf1e1f8a21ec220294c1a698d7c63036b4713cca3ea8`

> 아직 시험본입니다. 정확도를 보장하지 않으며, 기준물 1개로 추정한 값은 오차 ±1~2cm 정도가 날 수 있습니다.

## 들어 있는 기능

### 1. 날짜 모드
- CameraX 프리뷰로 촬영하고, 사진 오른쪽 아래에 `2026.12.21 15:14` 형식의 날짜·시간을 고정 크기·고정 위치로 박습니다.
- `MediaStore`로 `Pictures/LogiScam` 폴더에 JPEG로 저장합니다(Android 9 이하에서는 저장 권한을 따로 요청합니다).
- 저장한 사진을 화면에서 미리 봅니다. 공유·삭제 기능은 없습니다.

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
- 카메라 촬영·저장·OpenCV 검출·화면 동작은 이 빌드 환경에 실기기와 에뮬레이터가 없어 직접 실행 검증을 하지 못했습니다. 순수 계산 로직만 단위 테스트로 검증했습니다.

## 권한과 개인정보
- `CAMERA` — 촬영에만 사용합니다.
- `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion=28`) — Android 9 이하에서 `Pictures/LogiScam`에 저장할 때만 사용합니다.
- `INTERNET`, 위치, 연락처, 문자, 전체 저장소 접근 권한은 없습니다. 광고·추적·계정·서버도 없습니다.
- 모든 계산은 기기 안에서만 합니다.

## 빌드
요구 환경: JDK 17, Android SDK platform 34 + build-tools 34.0.0, Gradle 8.9(래퍼 포함).

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
./gradlew testDebugUnitTest assembleRelease --max-workers=1
# 산출물: app/build/outputs/apk/release/app-release.apk
```

- Kotlin, AGP 8.5.2, Gradle 8.9, compileSdk/targetSdk 34, minSdk 26.
- 이 환경은 메모리 3GB라 `gradle.properties`에 `-Xmx900m`, `org.gradle.workers.max=1`, `kotlin.compiler.execution.strategy=in-process`를 두었습니다. 메모리가 넉넉한 PC에서는 값을 올려도 됩니다.
- APK에는 `arm64-v8a`, `armeabi-v7a` OpenCV 네이티브 라이브러리만 담습니다(약 40MB).
- 릴리스 APK도 저장소의 `debug.keystore`(Android 공개 테스트 키, `CN=Android Debug`)로 서명했습니다. 정식 배포 전에는 별도 키로 바꿔야 합니다.

## 단위 테스트
`./gradlew testDebugUnitTest` 결과 **24개 통과(실패 0)**.

| 테스트 | 개수 | 내용 |
| --- | --- | --- |
| `GeometryTest` | 5 | 네 모서리 시계 방향 정렬, 다각형 넓이, 볼록 사각형 판정, 변 길이 평균 |
| `HomographyTest` | 5 | 알려진 사영 변환의 역변환 복원, 퇴화 입력 거부, 운송장·A4·카드 축척과 거리 계산, 뒤섞인 모서리 순서 |
| `ReferenceSpecTest` | 5 | 기준물 규격·긴 변 방향, mm/cm 표시, 세 변 요약 문자열 |
| `DateStampFormatterTest` | 2 | 고정 날짜 서식과 0 채움 |

OpenCV 자동 사각형 검출은 Android 네이티브 라이브러리를 쓰므로 JVM 단위 테스트에서 실행하지 못했습니다. 실기기에서 검증할 항목입니다.

## 구조
```
app/src/main/java/com/brinworks/logiscam/
  core/       Geometry, Homography, ReferenceSpec, PlaneCalibration, DateStampFormatter (순수 Kotlin)
  detect/     ReferenceDetector (OpenCV 윤곽 기반 사각형 후보 검출)
  ui/         MeasureView, CameraOverlayView, HelpCopy
  util/       DateStampRenderer, PhotoStore, CameraBitmap
  MainActivity.kt, MeasureActivity.kt
app/src/test/  단위 테스트
docs/          GitHub Pages 설치 페이지와 APK
```

## 제3자 라이선스
- OpenCV 4.9.0 for Android — Apache License 2.0. 자동 사각형 검출에만 사용합니다.
- AndroidX CameraX — Apache License 2.0.
- AndroidX Core/AppCompat, Material Components — Apache License 2.0.
