<img width="1883" height="962" alt="image" src="https://github.com/user-attachments/assets/626e6265-111e-4a1a-b2e2-46ded704ec96" />

 
 🛡️ Enterprise LLM API Proxy (`llm-proxy`)

기업 환경에서 여러 외부 LLM(Google Gemini, Groq) 호출을 단일 게이트웨이로 통합하고, **부서별 가상 API 키 발급 · 월간 토큰 쿼터 제어 · 프롬프트 응답 캐싱 · 실시간 관제 대시보드**를 제공하는 백엔드 플랫폼입니다.

사내 AI 챗봇(Playground)과 관리자 관제 화면을 한 프로젝트에 통합해, 질문 요청부터 토큰 정산·실시간 로그(SSE)·시계열 비용 분석까지 한 번에 확인할 수 있습니다.

---

## 📌 프로젝트 기획 배경

여러 부서가 외부 LLM API를 직접 호출하면 다음과 같은 운영 문제가 발생합니다.
- **비용 통제 불가:** 어떤 부서가 어떤 모델로 토큰을 얼마나 소비했는지 파악하기 어렵고 예산 초과를 사전에 막기 힘듭니다.
- **중복 호출 낭비:** 반복되는 동일 질문에도 매번 외부 API 비용과 응답 지연이 발생합니다.
- **확장성 저하:** 특정 AI 모델이나 공급자가 바뀔 때마다 호출부 비즈니스 코드를 수정해야 합니다.

이 프로젝트는 모든 LLM 요청을 프록시 서버로 경유시켜 **과금 전 사전 검증, 비용 절감 캐싱, 전략 패턴 기반 모델 라우팅, 실시간 모니터링**으로 위 문제를 해결하는 것을 목표로 설계했습니다.

---

## ✨ 주요 기능

### 1. 백엔드 프록시 & 비용 제어
- **모델별 LLM 프로바이더 라우팅 (전략 패턴):** `LlmProvider` 인터페이스와 `LlmProviderRouter`를 통해 요청 모델명에 맞는 구현체(Gemini, Groq)를 자동 연결합니다. 신규 AI 공급자 추가 시 기존 서비스 코드를 수정하지 않고 `@Component` 구현체만 추가하면 확장됩니다(OCP).
- **가상 API 키 & 월간 토큰 쿼터 제어:** 부서별 가상 키(`sk-corp-...`)를 발급하고, 외부 LLM 호출 **이전**에 키 유효성·활성 상태·월간 한도 초과 여부를 검증하여 불필요한 과금을 사전 차단합니다.
- **프롬프트 응답 캐싱 (SHA-256 Exact Match):** `modelName + prompt` 조합을 SHA-256 해시로 변환해 PostgreSQL(`prompt_cache`)에 저장합니다(TTL 24시간). 동일 질문 재요청 시 외부 API 호출 없이 즉시 응답(`0 토큰`, `$0.000000`, `CACHED` 상태)하여 비용과 지연시간을 절감합니다.
- **정밀 과금 정산:** `BigDecimal` 기반으로 USD 비용을 계산해 `usage_log` 테이블에 기록하고, API 키별 월간 누적 토큰 사용량을 차감합니다.
- **실시간 로그 스트리밍 (SSE):** `SseEmitters`를 통해 `SUCCESS`, `BLOCKED`, `CACHED` 요청 이벤트를 접속 중인 관리자 대시보드로 실시간 푸시합니다.

### 2. 통합 웹 콘솔 (`dashboard.html`)
- **사용량 & 비용 분석:** 누적 비용·총 토큰·평균 지연시간(Latency)·활성 키 KPI 카드, 기간 필터(`1시간 / 24시간 / 7일 / 전체`) 및 부서 필터, `Chart.js` 기반 시계열 입력/출력 토큰 누적 영역 차트, 부서별 비용 막대 차트, 모델별 호출 비중 도넛 차트
- **사내 AI 챗봇 (Playground):** 부서 API 키와 AI 모델을 선택해 직접 질문하고, 우측 정산 영수증 패널에서 입력/출력 토큰·비용·지연시간을 즉시 확인
- **API 키 & 쿼터 관리:** 신규 키 발급, 원클릭 복사, 월간 한도 수정, 누적 사용량 초기화, 키 활성/정지 토글
- **실시간 관제 로그 (Live Tail):** 최근 요청 및 차단·캐시 히트 내역 실시간 표시 (미확인 건수 뱃지 포함)
- **모바일 반응형 UI:** 햄버거 슬라이드 사이드바, 2열 KPI·1열 차트 재배치, 테이블 가로 스크롤 지원

---

## 🛠 기술 스택

| 영역 | 기술 |
| :--- | :--- |
| **Language / Framework** | Java 21, Spring Boot 4.1.2, Gradle |
| **Persistence / DB** | Spring Data JPA (Hibernate), PostgreSQL 16 |
| **External LLM API** | Google Gemini API, Groq API |
| **Real-time / Frontend** | Server-Sent Events (SSE), HTML/CSS/Vanilla JS, Chart.js |
| **Infra / Deploy** | Docker (Multi-stage build), Docker Compose |

---

## 🏗 요청 처리 흐름 (Architecture)

```text
[Client / 사내 AI 챗봇]
        │  POST /api/chat  (Header: X-API-KEY)
        ▼
 [ChatController]
        │
        ▼
 [ChatProxyService]
   ├─ 1. ApiKeyService.validateApiKey() ──(실패)──► SSE 'BLOCKED' 로그 방송 & 예외 반환
   ├─ 2. PromptCacheService (SHA-256)   ──(HIT)───► 0토큰/$0 정산 + SSE 'CACHED' 방송 & 즉시 응답
   ├─ 3. LlmProviderRouter.route()      ──(MISS)──► LlmProvider 구현체 선택 (Gemini / Groq)
   ├─ 4. PromptCacheService.saveResponse()          응답 캐시 저장 (TTL 24시간)
   ├─ 5. UsageLogService.recordUsage()              실제 토큰·BigDecimal USD 비용 DB 저장 및 차감
   └─ 6. SseEmitters.broadcastLog()                 대시보드 Live Tail에 'SUCCESS' 실시간 방송
```

---

## 🖼 화면 미리보기

> 아래 경로에 스크린샷 이미지를 추가하면 GitHub에서 바로 표시됩니다. (예: README 편집창에 이미지 드래그&드롭)

| 사용량 및 비용 분석 대시보드 | 사내 AI 챗봇 (Playground) |
| :---: | :---: |
| `<!-- 대시보드 스크린샷 삽입 -->` | `<!-- 챗봇 스크린샷 삽입 -->` |

---

## 📡 주요 API 명세

### 프록시 채팅
| Method | URL | 설명 |
| :--- | :--- | :--- |
| `POST` | `/api/chat` | 헤더 `X-API-KEY`, 바디 `{ "modelName", "prompt" }`로 LLM 호출 및 정산 |

요청 예시:
```bash
curl -X POST http://localhost:8080/api/chat \
  -H "Content-Type: application/json" \
  -H "X-API-KEY: sk-corp-발급받은키" \
  -d '{
    "modelName": "gemini-2.5-flash",
    "prompt": "스프링 트랜잭션 전파 속성을 간단히 설명해줘"
  }'
```

### API 키 관리
| Method | URL | 설명 |
| :--- | :--- | :--- |
| `POST` | `/api/keys` | 신규 부서 가상 API 키 발급 (`{ "clientName", "monthlyTokenLimit" }`) |
| `GET` | `/api/keys/{keyValue}` | API 키 유효성 및 월간 토큰 사용량 조회 |

### 관리자 대시보드 & 관제
| Method | URL | 설명 |
| :--- | :--- | :--- |
| `GET` | `/api/admin/stats?range=all&clientName=ALL` | 기간·부서별 KPI, 시계열 차트, 모델 비중, 최근 로그 조회 |
| `GET` | `/api/admin/keys` | 전체 발급 API 키 목록 조회 |
| `PATCH` | `/api/admin/keys/{id}/toggle` | API 키 활성/정지 상태 전환 |
| `PATCH` | `/api/admin/keys/{id}/limit` | 월간 토큰 한도 수정 (`{ "monthlyTokenLimit" }`) |
| `PATCH` | `/api/admin/keys/{id}/reset` | 월간 누적 토큰 사용량 0으로 초기화 |
| `GET` | `/api/admin/stream` | 실시간 프록시 요청 로그 SSE 스트림 (`text/event-stream`) |

---

## 🚀 실행 방법 (Docker Compose)

### 1. 저장소 클론
```bash
git clone [https://github.com/qnfzk123/llm-proxy.git](https://github.com/qnfzk123/llm-proxy.git)
cd llm-proxy
```

### 2. 환경변수 파일(`.env`) 생성
프로젝트 루트 경로에 `.env` 파일을 만들고 실제 값을 입력합니다. (`.env`는 `.gitignore`에 포함되어 있습니다.)

```env
DB_USER=postgres
DB_PASSWORD=your_db_password
JAVA_OPTS=-Xmx384m -Xms128m
GEMINI_API_KEY=your_gemini_api_key
GROQ_API_KEY=your_groq_api_key
```

### 3. 컨테이너 실행
```bash
docker compose up -d
```

실행 완료 후 브라우저에서 아래 주소로 접속합니다.
- **통합 대시보드 & 사내 AI 챗봇:** `http://localhost:8080/dashboard.html`

> 로컬에서 `docker-compose.yml`이 Docker Hub 이미지를 pull하도록 구성되어 있다면, 먼저 `docker compose pull && docker compose up -d`로 실행하거나 직접 빌드해 띄울 수 있습니다.

---

## 📂 주요 패키지 구조

```text
src/main/java/com/portfolio/llm_proxy
├── controller    # ChatController, ApiKeyController, AdminController
├── domain        # ApiKey, UsageLog, PromptCache 엔티티
├── dto           # 요청/응답 DTO (ChatRequest, ChatResponse 등)
├── provider      # LlmProvider 인터페이스, LlmProviderRouter, Gemini/Groq 구현체
├── repository    # ApiKeyRepository, UsageLogRepository, PromptCacheRepository
└── service       # ChatProxyService, ApiKeyService, UsageLogService, PromptCacheService, SseEmitters

src/main/resources/static
└── dashboard.html  # AI Studio 스타일 통합 관제 대시보드 & 사내 AI 챗봇 UI
```

---

## 💡 주요 설계 포인트

- **트랜잭션 점유 최소화:** 외부 LLM HTTP 호출 중 DB 커넥션을 오래 잡지 않도록, 캐시 조회(`getCachedResponse`)와 저장(`saveResponse`)을 `PromptCacheService`로 분리했습니다.
- **실시간 관제 정합성:** SSE 수신 시 전체 테이블을 덮어쓰지 않고 KPI와 차트만 갱신(`loadStats(false)`)하도록 분리하여, DB에 저장되지 않는 실시간 `BLOCKED` 로그가 사라지는 문제를 방지했습니다.
- **타임존 일관성:** Docker 컨테이너 실행 시 `TZ=Asia/Seoul` 및 `-Duser.timezone=Asia/Seoul`을 적용해 시계열 차트의 날짜·시간이 한국 시간과 일치하도록 맞췄습니다.
- **저메모리 운영 대응:** 멀티스테이지 `Dockerfile`(JDK 빌드 → JRE 실행)과 `JAVA_OPTS` 힙 제한을 통해 소규모 무료 클라우드 VM(1GB RAM급)에서도 안정적으로 구동할 수 있게 구성했습니다.

---

## 🔜 추후 개선 계획 (Roadmap)

- [ ] `AdminController` 통계 집계를 `findAll()` 메모리 연산에서 DB 집계 쿼리(JPQL / Native Query)로 최적화
- [ ] 동일 API 키 동시 요청 시 월간 토큰 한도 초과를 막는 동시성 제어(비관적 락 또는 원자적 UPDATE) 및 멀티스레드 테스트 추가
- [ ] 전역 예외 처리(`@RestControllerAdvice`)로 일관된 에러 응답 포맷 정립
- [ ] 외부 공개 배포 환경을 위한 관리자/챗봇 접근 인증 추가
