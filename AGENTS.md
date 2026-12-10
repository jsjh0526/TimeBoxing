# TimeBox 프로젝트 공통 에이전트 지침 (SSOT)

이 파일은 **Antigravity(Gemini) · Claude Code · Codex(GPT)** 세 도구가 `c:\AndroidStudio\TimeBoxing`에서 일관된 컨텍스트와 규칙을 공유하기 위한 단일 기준 문서입니다.
(`CLAUDE.md`는 이 파일을 참조합니다. 규칙 변경 시 이 파일만 수정하세요.)

---

## 1. 기본 작업 원칙

- **언어**: 모든 답변과 설명은 **한국어**로 작성한다.
- **최소 변경 원칙**: 요청받지 않은 기능 추가, 과도한 추상화, 관련 없는 코드 리팩터링/포맷팅을 하지 않는다.
- **변인 통제**: 사용자는 한 릴리스에 변인 하나씩 검증하는 방식을 선호한다. 안정화 전 인프라/프레임워크 도입을 먼저 제안하지 않는다.
- **불확실할 때 질문**: 요구사항이나 의도가 모호하면 임의로 가정하지 말고 먼저 확인한다.
- **환경 주의**: 개발 환경은 **Windows PowerShell 5.1**이다. `&&`/`||` 대신 `;`를 사용하고, POSIX 명령(`grep`, `head`, `rm -rf` 등)을 가정하지 않는다.

---

## 2. AI 3각 협업 구조 및 방 역할 (2026-12-10 확정)

요청이 다른 방의 역할에 해당하면 해당 방에서 진행하도록 안내한다.

| 도구 | 방 구성 | 핵심 역할 |
|---|---|---|
| **Antigravity (Gemini)**<br>*(코딩 외 총괄)* | • `프로젝트 구조/조율 담당`<br>• `기획/설계 담당`<br>• `수익화/마케팅 담당`<br>• `정책 담당`<br>• `예비 코딩 담당` *(비상/기기 프리뷰용)* | 기획·설계, 수익화·마케팅, 정책(사업자/스토어/약관), **Git 및 코드 구조 관리**, 타 AI 작업 지시서 조율 |
| **Claude Code** | • `00 총괄`<br>• `01 코딩` *(난이도 높은 구현·UI 다듬기·대형 리팩터링)*<br>• `02 검사·릴리스` *(테스트·버그·보안·배포 전 감사, **소스 수정 금지·문제 보고만**)*<br>• `03 DB·서버` *(Room·Supabase·동기화)* | 어려운 코딩·디자인 마감, 대규모 구조 정비, DB/서버, QA·보안·릴리스 게이트 |
| **GPT (Codex)** | • `일반 코딩`<br>• `AI 모델 운영 조율`<br>• `TimeBox 지표 브리핑` *(예약)*<br>• `프로젝트 구조 파악&공부` | 설계서 기반 세부 기능 구현, 정기 지표 리포트, 앱 코드 학습 튜터 |

### Git 및 동시 작업 규칙
- **브랜치 생성·전환(`checkout`/`switch`)·병합(`merge`)·원격 푸시(`push`)는 Antigravity `프로젝트 구조/조율 담당`이 전담**하며, `main` 병합과 원격 푸시는 반드시 사용자 명시 승인 후에만 실행한다.
- 코딩 창(GPT `일반 코딩`, Claude `01 코딩` / `03 DB·서버`)은 **현재 체크아웃된 브랜치의 워킹트리에서 지정된 범위의 코드 수정과 테스트만 수행**한다.
- **커밋은 코드를 수정한 방이** 사용자 승인 후 현재 작업 브랜치에 한다. `main`에는 직접 커밋하지 않는다.
- 같은 작업 폴더의 코드는 **한 번에 한 방만** 수정한다. 시작 전 `git status`를 확인하고, 다른 방의 미커밋 변경이 있으면 건드리지 말고 사용자에게 알린다.

---

## 3. 프로젝트 구조 및 검증 기준

- **모듈/스택**: 단일 모듈 `:app`, 패키지 `dev.jsjh.timebox`, Kotlin + Jetpack Compose + Room(v5, 계정별 DB) + Supabase(Auth + PostgREST, `DurableSync`/`SnapshotMerger`) + Glance 위젯 + WorkManager + AdMob/UMP + Play Billing + Firebase Analytics.
- **상태 관리**: DI 프레임워크·ViewModel 없이 수동 DI + 싱글톤 + `@Stable TimeBoxingAppState` 구조.
- **거대 파일 주의**: `TimetableScreen.kt`, `TodoScreen.kt`, `TimeBoxingApp.kt`, `SettingsScreen.kt`, `HomeScreen.kt` 등은 900~1,500줄대이므로 새 로직을 무분별하게 덧붙이지 말고 분리 여부를 검토한다.
- **표준 빌드·검증 명령**:
  ```powershell
  .\gradlew.bat :app:compileDebugKotlin :app:testDebugUnitTest :app:lintVitalRelease --console=plain
  ```
- **브랜치 기준**:
  - `main`: 배포 기준선 (직접 수정 금지)
  - `feature/monetization`: 10월 유료화 실험 브랜치. 12월 확정안과 상품 구성이 다르므로 그대로 병합·출시하지 않는다.
    - **출시 금지 조건**: `app/build.gradle.kts`의 release `enableMonetization` 기본값이 `true`이면 실제 AdMob ID가 모두 테스트 ID로 바뀐다. 이 문제를 고치고 `02 검사·릴리스`를 통과하기 전에는 프로덕션 빌드에 쓰지 않는다.
  - 일반 작업은 `fix/*`, `feat/*`, `refactor/*` 브랜치에서 진행

---

## 4. 1월 출시 방향, 의도된 UX 정책 및 보류 작업

### 1월 Pro 1차 확정 방향 (2026-12-09 기획 기준)
상세 범위와 나머지 P0 항목은 Obsidian `marketing/02`, `marketing/03` 문서를 따른다. 아래는 방향이며, 실제 작업은 사용자가 지시한 범위만 진행한다.
- **유료화**: 구현과 내부 테스트는 진행할 수 있다. 실제 판매 시작과 Play Console 상품 변경은 통신판매업 신고(2027-01-02 예정) 후 사용자 명시 승인을 받아야 한다.
- **오프닝 네이티브 광고 (P0-2)**: 완전 제거한다. 프리로드 복원이나 캐시 TTL 추가는 하지 않는다.
- **게스트 재실행 시 로그인 화면 (P0-3)**: 반복 노출을 제거하고 게스트 상태를 유지한다.

### 유지해야 하는 의도된 동작 (임의 변경 금지)
- **기존 UX 정책**: `dayStartHour` 기준 시간표/통계 동작, Other Habits 체크 동작 등은 의도된 동작이므로 임의로 바꾸지 않는다.
- **공지사항(Announcement) 표시 규칙**: 첫 3회는 안전 게이트 하에 실행당 최대 1회(체크박스 없음), 4회차부터는 미체크 상태의 "다시 보지 않기"와 함께 로컬 달력 일 1회 표시. 노출 횟수·날짜·억제 상태는 앱 버전이 아니라 공지 ID/리비전 기준으로 저장한다.

### 의도적으로 보류한 작업 (먼저 제안하지 말 것)
- **Firebase Remote Config 도입**: 앱 완전 안정화 이후 검토. 사용자가 광고 파라미터 튜닝으로 릴리스를 반복할 때만 상기.
- **DB 레이어 Room Flow 전면 전환**: 수동 `refreshAll` 대체는 장기 과제.
- **`TodoTaskOrderStore` 지난 날짜 키 정리**: `effectiveToday`(하루 시작 시간 반영) 기준 7일 초과 과거 키만 삭제하는 안은 보류 상태.
- **Obsidian 자동 연동**: 추후 별도 진행.

---

## 5. 외부 프로젝트 문서 위치 (Obsidian)

비즈니스·기획·정책 원본 문서는 `c:\Obsidian\Brain\2. Project\TimeBox`에 위치한다.
- 전체 기획·업데이트 메모: `TimeBox.md`
- 수익화·마케팅 문서: `TimeBox_Business.md`, `marketing/`
- 약관·개인정보·정책 문서: `policies/`

**문서가 서로 다를 때**: 수익화·마케팅·1월 출시 범위는 `marketing/` 문서가 우선한다. `feature/monetization`의 `docs/monetization-plan.md`는 10월의 옛 초안이므로 구현 기준으로 쓰지 않는다. 각 AI의 자체 메모리가 이 파일이나 `marketing/`과 다르면 메모리를 옛 정보로 본다.
