# 살까말까 🛒

**구매 습관 분석부터 장바구니 관리까지 연결하는 Android 쇼핑 에이전트**  
Java 17 · Android Studio 2024.3.1 · Firebase AI Logic (Gemini) · 개인화 재구매 예측

## 프로젝트 소개

살까말까는 사용자의 구매 기록과 예산에 맞춰 상품을 추천하고, 가격을 비교하며, 쇼핑 목록을 관리하는 앱입니다. Gemini에게 자연어로 예산과 상품 종류를 요청하면 상품을 탐색하고, 사용자 승인 후 장바구니에 담습니다.

## 앱 실행 영상

[플레이 영상 폴더](docs/demo/README.md)에 MP4를 추가할 수 있습니다.

## 실제 앱 화면

| 홈·예산 | 설정 | 상품 가격 |
|:---:|:---:|:---:|
| <img src="docs/screenshots/01-home.webp" width="240" alt="홈"> | <img src="docs/screenshots/02-settings.webp" width="240" alt="설정"> | <img src="docs/screenshots/03-prices.webp" width="240" alt="가격"> |
| **장바구니** | **AI 추천** | **쇼핑 비서** |
| <img src="docs/screenshots/04-cart.webp" width="240" alt="장바구니"> | <img src="docs/screenshots/05-recommendations.webp" width="240" alt="AI 추천"> | <img src="docs/screenshots/06-assistant.webp" width="240" alt="쇼핑 비서"> |
| **Gemini 승인** | **상품 선택** | **일괄 구매 기록** |
| <img src="docs/screenshots/07-approval.webp" width="240" alt="작업 승인"> | <img src="docs/screenshots/08-product-selection.webp" width="240" alt="상품 선택"> | <img src="docs/screenshots/09-batch-purchase.webp" width="240" alt="일괄 구매"> |

> 실제 앱 스크린샷 9장은 [GitHub용 ZIP](https://github.com/HYElias/-SalKkaMalKka)의 `docs/screenshots` 경로에 추가하도록 정리했습니다. 이미지 업로드 후 미리보기가 표시됩니다.

## 주요 기능

| 기능 | 설명 |
|---|---|
| Gemini 쇼핑 비서 | 자연어 요청 이해, 작업 제안, 승인 후 장바구니 변경 |
| 조건별 추천 | 구매 이력이 부족해도 가격·예산·상품 분류로 후보 탐색 |
| 재구매 예측 | Instacart 데이터 기반 로지스틱 회귀 모델 |
| 개인화 학습 | 실제 완료 주문으로 개인별 예측 보정 |
| 장바구니 | 수량·가격 수정, 일괄 구매 기록 |
| 월 예산 | 지출 및 잔여 예산 표시 |
| 가격 모니터링 | 공공 조사 가격과 온라인 수집 가격 확인 |
| 가상 가격 변동 | 가상 가격 변화에 따른 구매 후보 및 AI 장바구니 반응 |
| 알림 | 구매 조건 알림·테스트 알림 |

## 기술 스택

- Android / Java 17 / minSdk 26 / compileSdk 35 / AGP 8.7.3 / Gradle 8.9
- SQLite, 로컬 주문 기록, Kaggle 학습 모델 JSON
- Firebase AI Logic / Gemini Developer API
- 공공데이터포털 생필품·온라인 가격 API

## 실행 방법

1. Android Studio 2024.3.1에서 **저장소 최상위 폴더**를 엽니다.
2. JDK 17 및 Android SDK 35 환경에서 Gradle Sync를 진행합니다.
3. Gemini 사용 시 Firebase 프로젝트에 `com.example.smartshopping`을 등록하고 `google-services.json`을 `app/`에 놓습니다.
4. Firebase AI Logic 및 App Check를 설정합니다. 에뮬레이터 디버그 토큰 등록이 필요할 수 있습니다. [Firebase 설정 안내](docs/setup/FIREBASE_SETUP_KO.md)
5. 공공 가격 API는 앱 설정에서 본인의 인증키를 입력합니다. [가격 API 안내](docs/setup/ONLINE_PRICE_API_SETUP_KO.md)
6. 에뮬레이터 또는 실제 기기를 선택하고 Run을 누릅니다.

## 사용 예시

1. 홈에서 쇼핑 예산을 확인합니다.
2. AI 추천 탭 → 쇼핑 비서에게 `2만 원 이내 식품류 5종 추천해 줘`라고 요청합니다.
3. 추천 상품·가격을 확인하고 장바구니에 담습니다.
4. 수량 및 예상 가격을 조정한 뒤 실제 구매가 완료되면 여러 상품을 한 번에 기록합니다.

## 프로젝트 구조

```text
SalKkaMalKka/
├── app/src/main/       # Android 코드·가격 DB·AI 모델·리소스
├── docs/
│   ├── screenshots/    # 실제 앱 화면 9장
│   ├── demo/           # 앱 플레이 영상
│   └── setup/          # Firebase 및 공공 API 설정
├── tests/              # 순수 Java 로직 테스트
├── gradle/             # Gradle Wrapper
├── README.md
└── .gitignore
```

## 데이터 및 개인정보

- 공공 조사 가격은 과거 시점의 참고값으로 현재 쇼핑몰 결제금액과 다를 수 있습니다.
- **가상 가격은 실제 쇼핑몰의 실시간 판매가격이 아닙니다.**
- Gemini는 작업을 제안하고 앱이 검증한 후 승인된 작업만 실행합니다. 외부 쇼핑몰 결제는 하지 않습니다.
- `google-services.json`, API 인증키, 개인 구매 기록 및 서명키는 업로드하지 마세요.
- 공공 데이터 및 외부 서비스의 이용 조건을 확인해야 합니다.

## 검증 상태

일부 Java 핵심 로직을 테스트했지만 이 저장소에서 실제 APK 전체 빌드와 Firebase 서버 연결을 별도로 검증하지는 않았습니다.

## 라이선스

라이선스는 아직 지정하지 않았습니다.
