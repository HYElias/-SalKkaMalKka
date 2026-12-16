# 살까말까 AI 6.0: Firebase / Gemini 연결과 사용

## 0. 프로젝트 정보
- Android Studio 2024.3.1, AGP 8.7.3, Gradle 8.9, Java 17, compileSdk 35, minSdk 26
- 패키지(applicationId): `com.example.smartshopping` (Firebase 등록과 **정확히 동일**해야 함)
- 데이터 저장: SharedPreferences, SQLite 조사 가격 DB, Instacart 로지스틱 회귀 + 개인화 SGD
- Google 계정이나 Gemini 키를 앱 소스에 넣지 않음. Firebase AI Logic SDK 사용.

## 1. Firebase 무료 설정
1. https://console.firebase.google.com 에서 새 프로젝트 생성(학교 시연용은 Spark 무료 플랜 권장).
2. Android 앱 추가 → Android 패키지 이름 **com.example.smartshopping** 입력.
3. `google-services.json` 다운로드 → 이 프로젝트의 `app/google-services.json`으로 이동.
4. Firebase 콘솔 > AI Logic > 시작하기 > **Gemini Developer API** 선택. 기본 안내에 따라 API 활성화.
5. 사용할 모델 `gemini-3.5-flash-lite`가 해당 무료 프로젝트에서 제공되는지 AI Logic/가격 화면에서 확인. 사용할 수 없다면 `GeminiShoppingAssistant.java`의 모델 문자열을 이용 가능한 모델로 변경.
6. Android Studio에서 Gradle Sync 및 다시 Run. JSON 파일이 존재하면 Google Services 플러그인이 자동 적용됨.
7. **Firebase App Check**: AI Logic 설정에서 App Check가 적용되는 경우, 개발 기기에서 디버그 제공자 활성화 후 Logcat에 출력되는 **debug token**을 Firebase Console > App Check > 해당 앱 > 디버그 토큰 관리에 등록.
8. 실 서비스에서는 App Check 디버그 제공자 대신 Play Integrity 등 운영용 제공자로 변경.

무료 등급은 모델·지역·프로젝트·일일 사용량에 따라 달라집니다. 연결된 Google Cloud 결제 계정이 없는 **Spark 플랜**인지 확인하세요. 결제를 연결하면 유료 사용이 생길 수 있습니다.

## 2. 로컬/에뮬레이터용 App Check 디버그 세팅
`app/src/main/java/com/example/smartshopping/ShoppingApplication.java`에 개발용 DebugAppCheckProviderFactory 설정이 들어있습니다.
Firebase AI Logic은 콘솔에서 App Check가 강제될 수 있습니다. 이 디버그 코드는 BuildConfig.DEBUG가 true인 개발 빌드에서만 사용되도록 구성했습니다. Android Studio Logcat에서 `DebugAppCheckProvider`와 관련된 토큰을 찾아 Firebase 콘솔에 등록하세요. **토큰은 다른 사람에게 보내지 마세요.**

## 3. 앱 사용
1. 설정 > 데모 데이터 불러오기 (주의: 기존 데이터 초기화) 또는 실제 조사 상품 검색해 관심 상품 등록.
2. 홈 > AI 추천 분석 실행 > AI 쇼핑 계획 생성.
3. 설정 > AI 장바구니 자동 담기 ON 설정 시 이후 분석에서 선택된 상품을 자동 추가. 수동 담기는 AI 계획 화면 버튼.
4. 홈 > AI 장바구니: 품목별 수량/단가 수정 및 제거.
5. 홈 > Gemini 비서: `햇반(210g) 담아줘`, `진라면을 2개로 변경해줘`, `현재 쇼핑 계획 다시 분석해줘` 등 입력.
6. Gemini가 **실행 전 승인창**에서 작업 목록을 보여줌. 승인한 작업만 실제 로컬 장바구니에 적용.
7. AI 장바구니 > 선택 상품 일괄 구매 기록: 실제 구매한 상품을 체크하고 실제 총 결제액 입력.
8. 전체 쇼핑 기록을 빠짐없이 기록한 경우에만 '전체 기록' 체크. 저장 후 개인화 모델 재분석.
9. 설정 > 알림 테스트 및 설정 확인: 테스트 알림 즉시 발송.

## 4. 보안·한계
- Gemini는 외부 서비스이므로 보낸 사용자 요청과 최소 제품 이름 목록은 Google 서비스로 전송됨. 전체 구매 이력이나 개인 식별정보를 보내지 않도록 제한.
- Gemini 응답은 텍스트 JSON 명령 제안일 뿐. 앱이 이름 화이트리스트/수량/DB 최저 조사 가격을 확인하고 승인받아 실행.
- Gemini가 상품명·가격·재고를 창작해서 DB에 추가하거나 외부 쇼핑몰에 결제하지 못함.
- 한국소비자원 조사 가격은 실시간 결제 가격이 아님. 구매 기록 저장 시 실제 결제액을 확인해야 함.
- 서버 오류·무료 요청 한도·App Check 문제로 Gemini가 동작하지 않아도 Kaggle 기본 예측/오프라인 장바구니는 사용 가능.
- 무료 API는 가격 데이터 수집 API와 별개이며, Gemini를 호출한다고 쇼핑몰 가격이 실시간으로 갱신되는 것은 아님.
- 기존 앱과 applicationId가 같으므로 정상 업데이트 설치 시 로컬 기록을 유지하지만, 앱 삭제·데모 데이터 초기화를 하면 사라질 수 있음.

## 5. 발표용 테스트
- Gemini 없이 AI 추천→장바구니 추가→수량 수정→일괄 구매→개인화 학습 예측 갱신.
- Gemini 연결 후 자연어 요청→명령 확인→승인→장바구니 반영.
- 알림 테스트 버튼→기기 알림창 확인→알림 탭으로 AI 쇼핑 계획 이동.
- 앱 설정에서 자동 분석과 알림 ON으로 조건부 백그라운드 분석 시연.

## 6. 공식 참조
- https://firebase.google.com/docs/ai-logic/get-started?platform=android
- https://firebase.google.com/docs/ai-logic/pricing?api=dev
- https://firebase.google.com/docs/app-check/android/debug-provider
