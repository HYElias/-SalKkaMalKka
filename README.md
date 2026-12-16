# 살까말까

**구매 습관을 분석하고 쇼핑 계획을 관리하는 Android 쇼핑 에이전트**

Java 17 · Android Studio 2024.3.1 · Firebase AI Logic (Gemini) · 개인화 재구매 예측

## 프로젝트 소개

살까말까는 사용자의 예산과 구매 기록을 바탕으로 상품을 추천하고 가격을 비교해 장바구니를 관리하는 Android 앱입니다. 쇼핑 비서에게 자연어로 예산·품목 조건을 입력하면 상품 후보를 찾고, 사용자가 승인한 작업을 장바구니에 반영합니다.

## 앱 플레이 영상

[살까말까 앱 실행 영상 보기 (MP4)](docs/demo/SalKkaMalKka-demo.mp4)

실제 앱에서 예산 확인, 가격 조회, AI 추천, Gemini 작업 승인, 장바구니 및 일괄 구매 기록 흐름을 확인할 수 있습니다.

## 실제 앱 화면

| 홈 및 예산 | 설정 | 상품 가격 |
|:---:|:---:|:---:|
| <img src="docs/screenshots/01-home.webp" width="235" alt="예산 현황이 있는 홈 화면"> | <img src="docs/screenshots/02-settings.webp" width="235" alt="가상 가격과 예산 설정"> | <img src="docs/screenshots/03-prices.webp" width="235" alt="상품 가격 조회"> |
| **장바구니** | **AI 추천** | **쇼핑 비서** |
| <img src="docs/screenshots/04-cart.webp" width="235" alt="장바구니와 일괄 구매 기능"> | <img src="docs/screenshots/05-recommendations.webp" width="235" alt="AI 추천 화면"> | <img src="docs/screenshots/06-assistant.webp" width="235" alt="Gemini 쇼핑 비서"> |
| **작업 승인** | **상품 선택** | **일괄 구매 기록** |
| <img src="docs/screenshots/07-approval.webp" width="235" alt="Gemini 작업 승인 창"> | <img src="docs/screenshots/08-product-selection.webp" width="235" alt="상품 후보 선택"> | <img src="docs/screenshots/09-batch-purchase.webp" width="235" alt="일괄 구매 기록"> |

[전체 스크린샷 보기](docs/screenshots/)

## 주요 기능

| 기능 | 설명 |
|---|---|
| 쇼핑 비서 | Gemini를 활용한 자연어 요청 해석 및 승인 후 장바구니 작업 실행 |
| 조건별 추천 | 예산과 상품 분류에 맞춰 내장 상품 카탈로그에서 후보 구성 |
| 재구매 예측 | Instacart 데이터로 학습한 로지스틱 회귀 기반 예측 |
| 개인화 학습 | 실제 완료된 주문을 이용한 사용자별 예측 보정 |
| 장바구니 | 상품 추가, 수량·가격 변경, 일괄 구매 기록 |
| 예산 관리 | 월간 지출과 남은 예산 표시 |
| 가격 조회 | 공공 조사 가격 및 온라인 수집 가격 정보 조회 |
| 가상 가격 변동 | 가상 가격 변화에 따른 추천·장바구니 반응 확인 |
| 알림 | 구매 조건 알림과 알림 테스트 |

## AI 에이전트 동작 흐름

1. 사용자가 자연어로 쇼핑 목표와 조건을 입력합니다.
2. Gemini가 요청을 분석하고 앱 내부의 허용된 작업을 제안합니다.
3. 앱이 상품·가격·예산·중복 여부를 검증합니다.
4. 사용자가 승인하면 장바구니를 수정합니다.
5. 구매 완료 시 여러 상품을 한 번에 기록하고, 해당 기록을 개인화 분석에 활용합니다.

## 기술 스택

- **Android:** Java 17, Android Studio 2024.3.1, minSdk 26, compileSdk 35
- **빌드:** Android Gradle Plugin 8.7.3, Gradle 8.9
- **데이터:** SQLite, 내장 상품 가격 데이터베이스
- **머신러닝:** Instacart 데이터 기반 로지스틱 회귀 모델 및 로컬 개인화 보정
- **생성형 AI:** Firebase AI Logic, Gemini Developer API
- **가격 정보:** 한국소비자원 생필품 가격 및 온라인 수집 가격 공공 API

## 실행 방법

1. Android Studio 2024.3.1에서 저장소의 **최상위 폴더**를 엽니다.
2. JDK 17 및 Android SDK 35를 확인하고 Gradle Sync를 실행합니다.
3. Gemini 기능을 사용하려면 Firebase에 Android 앱 패키지 `com.example.smartshopping`을 등록합니다.
4. Firebase에서 다운로드한 `google-services.json`을 `app/google-services.json`에 넣고 AI Logic 및 App Check를 설정합니다. 에뮬레이터에서는 디버그 토큰 등록이 필요할 수 있습니다. [Firebase 설정 안내](docs/setup/FIREBASE_SETUP_KO.md)
5. 공공 가격 API 인증키는 앱 설정에서 직접 입력합니다. [가격 API 안내](docs/setup/ONLINE_PRICE_API_SETUP_KO.md)
6. Android 기기 또는 에뮬레이터를 선택하고 Run을 실행합니다.

> Firebase 설정을 완료하지 않아도 기기에 저장된 데이터 기반 상품 검색과 조건별 추천 등 일부 기능은 사용할 수 있습니다.

## 사용 예시

1. 홈에서 이번 달 예산과 잔액을 확인합니다.
2. AI 추천의 쇼핑 비서에게 `2만 원 이내 식품류 5종 추천해 줘`라고 요청합니다.
3. 추천 상품과 가격을 확인하고 장바구니에 추가합니다.
4. 필요한 수량·가격을 조정합니다.
5. 실제 구매가 완료되면 선택한 상품을 한 번에 구매 기록으로 저장합니다.

## 프로젝트 구조

```text
SalKkaMalKka/
├── app/
│   └── src/main/         # Java 소스, 앱 리소스, AI 모델 및 가격 데이터
├── docs/
│   ├── screenshots/      # 실제 앱 화면 9장
│   ├── demo/             # 앱 실행 영상
│   └── setup/            # Firebase 및 가격 API 설정
├── tests/                # 핵심 로직 테스트
├── gradle/               # Gradle Wrapper
├── CHANGELOG.md
├── README.md
└── .gitignore
```

## 데이터 및 개인정보

- 공공 API에서 조회한 가격은 수집 당시의 참고 가격으로 현재 쇼핑몰 결제 가격과 다를 수 있습니다.
- **가상 가격은 실제 쇼핑몰의 실시간 판매 가격이 아닙니다.** 앱 내에서 실제 가격과 구분합니다.
- Gemini는 앱의 허용된 작업을 제안하며, 사용자 승인 이후 검증된 장바구니 변경만 실행합니다. 외부 쇼핑몰 결제는 실행하지 않습니다.
- API 키, Firebase 설정 파일, 서명키 및 개인 구매 기록은 저장소에 업로드하지 않아야 합니다.
- 외부 데이터 및 API 사용 시 해당 제공기관의 이용 조건을 따릅니다.

## 검증 범위

주요 Java 로직과 프로젝트 구성을 점검했습니다. 저장소 버전의 전체 APK 빌드, 실제 기기 실행 및 Firebase 서버 연동은 별도 환경 검증이 필요합니다.

## 라이선스

별도 라이선스는 아직 지정하지 않았습니다.
