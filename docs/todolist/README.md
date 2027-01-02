# Home Second Brain 작업 목록

이 디렉터리는 구현 전 계획과 구현 후 release note를 함께 관리한다.

- 최근 전체 점검: 2026-09-08

## 운영 규칙

1. 구현 전에 작업별 Markdown 문서를 작성한다.
2. 문서에는 문제, 목표, 범위, 구현 순서, 완료 조건을 기록한다.
3. 구현 후 실제 변경 내용과 검증 결과를 추가한다.
4. 완료된 문서는 파일명을 유지한 채 `done/`으로 이동한다.
5. 취소된 작업도 취소 사유를 기록한 뒤 `done/`으로 이동한다.
6. 사용자 학습 과제로 표시된 작업은 활성 구현 우선순위와 분리하고, 사용자의 명시적인 요청 없이
   대신 구현하지 않는다.
7. 활성 문서의 상태는 `TODO`, `VERIFY`, `HOLD`로 기록한다. 완료·취소 문서는 `done/`으로 이동한다.

## 현재 상태

- 최근 구현 완료: [Component 중심 벡터·ACL slice와 Component 검색](p1/component-centroid-acl-search.md) — cosine 단일 배정, 대화 context를 Component 검색으로 구성 (2026-10-20, 실데이터 임계값 조정 남음)
- 다음 후보: [Component·Group 병합과 kNN 연결](p1/component-group-merge-and-knn-links.md) — Group 병합 완료, kNN 이웃은 검색 시 계산, Component 분할·병합 보류
- 별도 구현 후보: 최소 가족 Task 서비스 1개
- Episode 구조 전환: Component는 중심 벡터와 ACL slice, Group 구성·분할·병합 구현, Component 검색 연결. Component 자체 분할·병합은 보류, UI는 후속 범위
- 활성 기반 작업: DB 정기 백업과 외부 사본 P0 1개, Core 기술 경계 강화 P2 1개
- 기술 선택 보류: ONNX 전환과 연계 모듈 분리 3개
- 제품 결정 보류: Notification·Review 2개, 외부 제품화 2개
- 사용자 학습 과제 보류: Episode DB 조회 최적화 1개
- 사용자 진입점: HTTP만 지원. Slack adapter·전용 workflow·SDK·운영 도구 제거 (2026-10-10)

## 운영 리스크와 기반 작업

`p0/`, `p1/`, `p2/`는 새 기능의 우선순위가 아니라 현재 기능을 막거나 신뢰성·정확성·프라이버시에 영향을 주는 문제의 우선순위다.

- **P0**: 데이터 손실, 권한 누출, 서비스 불능처럼 즉시 사용을 막는 문제
- **P1**: 현재 데이터 모델이나 핵심 흐름의 정확성을 훼손해 다음 기능 전에 해결해야 하는 문제
- **P2**: 규모 증가나 안정화 단계에서 해결할 성능·회귀 방지 문제

### P0

| 문서 | 목적 |
|---|---|
| [database-backup.md](p0/database-backup.md) | 운영 DB를 정기적으로 백업하고 다른 장소에 사본을 둬 디스크 고장에도 SourceRecord를 잃지 않게 함 |

### P1

| 문서 | 목적 |
|---|---|
| [component-assignment-outbox.md](p1/component-assignment-outbox.md) | Episode 저장 시 Component 할당 outbox를 기록하고, 준비된 환경에서만 worker가 재시도와 함께 처리 |
| [component-centroid-acl-search.md](p1/component-centroid-acl-search.md) | Component를 중심 벡터와 ACL별 Episode 목록으로 바꾸고 cosine 할당과 ACL 필터 Component 검색을 연결 |
| [semantic-index-integration-module-extraction.md](p1/semantic-index-integration-module-extraction.md) | DROPPED: Qdrant semantic index 제거 (2026-10-20) |
| [runtime-distribution-module-extraction.md](p1/runtime-distribution-module-extraction.md) | HOLD: 두 번째 실제 consumer가 생길 때 독립 기반 모듈 필요를 재평가 |

### P2

| 문서 | 목적 |
|---|---|
| [core-technology-boundary-hardening.md](p2/core-technology-boundary-hardening.md) | library 모듈의 concrete logging binding 정리와 경계 architecture test 추가 (serialization 결합은 2026-11-08 제거) |
| [entropy-based-group-saturation.md](p2/entropy-based-group-saturation.md) | Component·Group 배정 이후, 크기 상한 대신 entropy로 Group 분할 검토 시점을 판단 |
| [external-service-failure-handling.md](p2/external-service-failure-handling.md) | 외부 서비스 장애를 실패 분류·circuit breaker·재시도 상한·backoff로 다루는 표준 절차를 outbox worker에 적용 |
| [episode-query-performance.md](p2/episode-query-performance.md) | 사용자가 계측부터 직접 공부하며 개선할 Episode query 성능 학습 과제 |
| [onnx-embedding-runtime-migration.md](p2/onnx-embedding-runtime-migration.md) | HOLD: 실제 운영 장애·지연·비용이 확인될 때 JVM 내부 ONNX 전환을 재평가 |
| [postgres-pgvector-migration.md](p2/postgres-pgvector-migration.md) | HOLD: Component가 10만 개를 넘으면 SQLite 전수 비교를 Postgres + pgvector HNSW로 전환 |
| [result-outcome-naming.md](p2/result-outcome-naming.md) | `XxResult`·`XxOutcome` 이름 규칙을 정하고 섞여 있는 타입 이름을 맞춤 |
| [episode-repository-internals.md](p2/episode-repository-internals.md) | EpisodeRepository의 행 변환 공유, `save` 단계 분리, `analyzedSourceRecordIds` 의미, 기존 Episode outbox 재등록 정리 |
| [component-policy-settings.md](p2/component-policy-settings.md) | Component policy 임계값을 Group처럼 settings 객체로 묶어 factory에서 주입 |
| [update-memory-worker-throughput.md](p2/update-memory-worker-throughput.md) | 단일 스레드 Component 배정과 Component마다의 전체 Group snapshot 조회를 병렬 처리·후보 Group 조회로 개선 |
| [search-embedding-batch-read.md](p2/search-embedding-batch-read.md) | 대화 검색이 항목마다 embedding을 조회하는 N+1을 일괄 조회로 개선 |
| [xmemory-stage2-entropy.md](p2/xmemory-stage2-entropy.md) | HOLD: proxy 모델로 reader entropy를 재서 줄어들 때만 Episode를 context에 더하는 xMemory Stage II |

## 제품 기능 계획

`feature/`는 사용자가 접하는 기능과 필요한 전달 채널 확장을 위한 계획이다. 리스크 작업과
독립적으로 우선순위를 매기되, 해당 기능이 P0/P1 리스크를 유발하면 먼저 리스크 작업을 추가한다.

- **Feature P0**: 현재 가정에서 바로 사용할 다음 핵심 기능
- **Feature P1**: P0 기능과 Episode를 종합해 능동적인 운영 경험을 완성하는 기능
- **Feature P2**: 외부 제품화 결정 후 필요한 고객·과금·규모 확장

### Feature P0

| 문서 | 목적 |
|---|---|
| [minimal-family-task-service.md](feature/p0/minimal-family-task-service.md) | 기존 HTTP 인증과 작은 웹 화면으로 담당자·완료 여부만 관리하는 최소 가족 Task 서비스 |

2027-01-02에 앱을 직접 써 보고 찾은 개선점이다. 하나하나 따로 진행하는 작업이고, 위에서부터 추천하는 순서다.

| 문서 | 목적 |
|---|---|
| [first-screen-today.md](feature/p0/first-screen-today.md) | 앱을 열면 오늘 일정과 내 할 일, 예시 질문이 바로 보임 |
| [answer-source-and-correction.md](feature/p0/answer-source-and-correction.md) | 대화의 답에서 원래 말을 열어 보고, 틀리면 바로잡음 |
| [spending-month-compare.md](feature/p0/spending-month-compare.md) | 지출 탭에서 달을 넘기고 전달과 비교함 |
| [chat-result-card-and-undo.md](feature/p0/chat-result-card-and-undo.md) | 대화로 넣은 일정과 할 일을 카드로 보여 주고 바로 열거나 되돌림 |
| [calendar-highlight-one-person.md](feature/p0/calendar-highlight-one-person.md) | 달력에서 고른 한 사람의 일정만 파란색으로 보여 줌 |
| [chat-my-todos-first.md](feature/p0/chat-my-todos-first.md) | "오늘 나 뭐 해야 돼?"에 내 것부터 답함 |
| [todo-due-label.md](feature/p0/todo-due-label.md) | 할 일 마감을 "3일 지남", "오늘"처럼 씀 |
| [calendar-open-todo.md](feature/p0/calendar-open-todo.md) | 달력에서 할 일을 그 자리에서 엶 |
| [added-elsewhere-notice.md](feature/p0/added-elsewhere-notice.md) | 보고 있지 않은 날에 추가하면 알려 주고 그날로 가게 함 |
| [notification-who-and-time.md](feature/p0/notification-who-and-time.md) | 할 일을 누가 맡겼는지 알림에 쓰고 시각은 분까지만 씀 |
| [family-invite-from-family-tab.md](feature/p0/family-invite-from-family-tab.md) | 가족 탭에서 초대하고 코드를 바로 공유함 |
| [household-wording.md](feature/p0/household-wording.md) | 공개 범위를 부르는 말을 "가족 전체"로 통일함 |

### Feature P1

| 문서 | 목적 |
|---|---|
| [family-notification-service.md](feature/p1/family-notification-service.md) | HOLD: 실제 Task 운영 사례와 proactive delivery 채널 결정 후 최소 알림부터 구현 |
| [periodic-household-review.md](feature/p1/periodic-household-review.md) | HOLD: Task·Notification 운영 결과가 생긴 뒤 정기 브리핑을 재평가 |
| [finance-context-provider.md](feature/p1/finance-context-provider.md) | HOLD: 대상 금융 API·인증·데이터·접근 범위를 정한 뒤 금융 ContextProvider를 추가 |
| [routing-wording.md](feature/p1/routing-wording.md) | HOLD: routing 계좌의 개념을 다듬은 뒤, 다른 개선이 모두 끝나고 맨 마지막에 가족이 아는 말로 바꿈 |

### Feature P2

| 문서 | 목적 |
|---|---|
| [api-intelligence-and-billing-model.md](feature/p2/api-intelligence-and-billing-model.md) | HOLD: 외부 제품화 시 공식 모델 API 지능 계약과 BYOK·관리형 과금 모델 결정 |
| [multi-family-group-expansion.md](feature/p2/multi-family-group-expansion.md) | HOLD: 외부 제품화 후 약 1,000개 가족 그룹의 로컬 우선 운영 구조 결정 |

## 완료된 작업

최근 완료: [Component → Group 생성·배치·분할](done/component-group-construction.md). 원자 저장·재시도·후속 병합 저장 계약을 포함하며 내부 호출 전용이다. 전체 테스트 통과.

완료·취소 문서는 [done](done/)에서 지속적으로 찾아볼 수 있는 단일 이력과 release note로 사용한다.
완료 시 원래 계획 문서를 이곳으로 이동하고, 완료일·실제 변경·검증·남은 제약(취소 시 사유)을 기록한다.

| 문서 | 결과 |
|---|---|
| [claude-cli-long-lived-token.md](done/claude-cli-long-lived-token.md) | 운영 서버 Claude CLI 인증을 1년 토큰(`CLAUDE_CODE_OAUTH_TOKEN`)으로 전환, 만료일과 교체 절차 문서화 |
| [remove-slack.md](done/remove-slack.md) | Slack adapter·전용 workflow·SDK·설정·운영 도구 제거; HTTP·기존 사용자·세션 유지, 전체 테스트 통과 |
| [remove-lm-component-generation.md](done/remove-lm-component-generation.md) | LM Component 생성·자동 배치·worker 삭제, Component 모델·명시적 저장 유지, 전체 테스트 통과 |
| [episode-component-graph.md](done/episode-component-graph.md) | Component 모델·원자 저장·legacy tree 제거; 당시 LM 생성·자동 배치는 2026-10-10 삭제로 대체 |
| [visible-episode-tree-page.md](done/visible-episode-tree-page.md) | 인증 사용자별 ACL을 지키는 Episode Tree API와 읽기 전용 웹 화면 추가 |
| [deploy-runtime-shutdown-reliability.md](done/deploy-runtime-shutdown-reliability.md) | 종료 경쟁과 실패 복구 경로가 자동 배포에서 실행되어 production 재기동·health·성공 SHA 기록 검증 완료 |
| [slack-freeze-and-http-access.md](done/slack-freeze-and-http-access.md) | Slack을 동결하고 인증된 HTTP knowledge·conversation과 웹 UI를 production에 배포 |
| [slack-integration-module-extraction.md](done/slack-integration-module-extraction.md) | 제거 예정인 frozen Slack의 integration 모듈 분리를 사용자 가치 없는 작업으로 취소 |
| [conversation-thread-lifecycle-separation.md](done/conversation-thread-lifecycle-separation.md) | Episode conversation이 thread 생성·재사용·종료 시점을 명시적으로 관리하고 turn 실행을 별도 port로 분리 |
| [codex-integration-module-extraction.md](done/codex-integration-module-extraction.md) | Codex 저수준 통신을 독립 integration 모듈로 분리하고 outbound에는 기능별 port 변환만 유지 |
| [atomic-episode-analysis-persistence.md](done/atomic-episode-analysis-persistence.md) | 분석 batch 원자 저장, 안정적 idempotency key, durable indexing outbox와 전체 reindex 복구 |
| [explicit-knowledge-audience.md](done/explicit-knowledge-audience.md) | 명시적 PUBLIC/열람자 ACL, 로컬 지식 주입 페이지, Slack 쓰기 경로 제거 |
| [managed-embedding-server.md](done/managed-embedding-server.md) | Windows standalone Ollama 설치·모델 준비·managed server lifecycle 구현 |
| [episode-read-transaction-boundary.md](done/episode-read-transaction-boundary.md) | repository 소유 transaction으로 검색·답변·Slack 문맥·배치 읽기 경로 복구 |
| [episode-search-ranking-and-limit.md](done/episode-search-ranking-and-limit.md) | 검색된 episode 자체, score 순서와 limit 적용 |
| [retryable-episode-analysis.md](done/retryable-episode-analysis.md) | Codex 분석 실패 후 같은 import 재시도 |
| [model-inferred-episode-visibility.md](done/model-inferred-episode-visibility.md) | 과거 모델 추론 방식 기록; 명시적 source audience로 대체됨 |
| [kakao-import-integrity.md](done/kakao-import-integrity.md) | 파일명 독립 dedup, 날짜 보존, 검증된 증분 문맥, 제한된 대용량 분석 |
| [episode-created-at-context.md](done/episode-created-at-context.md) | episode 생성 일자를 응답 context에 제공 |
| [simplify-episode-placement.md](done/simplify-episode-placement.md) | 의미 없는 정렬·부모 재인덱싱·attach 응답 제거 |
| [tree-aware-episode-context-expansion.md](done/tree-aware-episode-context-expansion.md) | 직접 검색 seed를 유지하며 관련 하위 episode를 제한적으로 context에 확장 |
| [explicit-application-ports.md](done/explicit-application-ports.md) | application의 input/output port와 use case 구현 경계 명시화 |
| [usecase-specific-application-exceptions.md](done/usecase-specific-application-exceptions.md) | application 예외 생성과 노출을 use case별 input 계약으로 제한 |
| [unified-evidence-grounded-answer.md](done/unified-evidence-grounded-answer.md) | HTTP 답변 경로 폐기 결정에 따라 통합 계획 취소; Slack은 공통 episode conversation 유스케이스를 중개 |
| [slack-episode-answer-application-boundary.md](done/slack-episode-answer-application-boundary.md) | 사용자 등록·최초 질문 재개·episode 답변 routing을 application으로 이동하고 Slack을 변환·렌더링 adapter로 제한 |
| [regression-test-baseline.md](done/regression-test-baseline.md) | 데이터 손실·권한 누출·검색 결과 소실을 막는 최소 회귀 테스트 기준선 확립 |
| [slack-operational-channel-architecture.md](done/slack-operational-channel-architecture.md) | 범용 운영 채널 계획은 취소하고 작은 slash-command registry 경계만 도입 |
| [slack-knowledge-injection.md](done/slack-knowledge-injection.md) | `/knowledge` modal을 기존 `EpisodeAnalysis` 흐름에 연결 |
| [operational-feature-plugin-expansion.md](done/operational-feature-plugin-expansion.md) | manifest·명령 registry까지만 도입하고 범용 plugin 일반화는 보류 |
| [explicit-episode-placement-model.md](done/explicit-episode-placement-model.md) | 실제 필요가 확인되지 않은 Component·Tag·Container 재설계를 제품 원칙에 따라 취소 |
| [qdrant-windows-app-control-reliability.md](done/qdrant-windows-app-control-reliability.md) | 초기화와 production 원격 기동의 실사용 확인으로 운영 P0 종료; 오류 4551 원인은 잔여 위험으로 기록 |
