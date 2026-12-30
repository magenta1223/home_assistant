# Application use cases

이 디렉터리는 input port를 구현하고 domain 규칙과 output port를 조합하는 기술 중립적인
application orchestration을 담는다. HTTP, SQLite, Claude, Ollama 같은 기술 이름과
payload 형식은 여기에서 직접 다루지 않는다.

## 패키지 지도

| 패키지 | 책임 | 상세 문서 |
|---|---|---|
| `identity` `usecase` | 사용자를 이름·비밀번호로 등록·로그인시키고, 목록을 제공한다. | [identity](identity/impl/src/main/kotlin/com/homeassistant/feature/identity/usecase/README.md) |
| `memory/xmemory` `usecase/group` | 저장된 Component를 Group에 배치·분할하고 원자 확정한다. 명시적 내부 호출 전용이다. | [group](memory/xmemory/src/main/kotlin/com/homeassistant/feature/memory/xmemory/usecase/group/README.md) |
| `memory/xmemory` `usecase/component` | Episode에서 장기 지식을 Component로 추출한 뒤 Group 정리까지 이어가고, 대화용 Component 검색을 읽을 수 있는 출처 Episode로 거른다. | [component](memory/xmemory/src/main/kotlin/com/homeassistant/feature/memory/xmemory/usecase/component/README.md) |
| `memory/xmemory` `usecase/embedding` | Episode·Component 벡터를 저장된 것이 있으면 재사용하고 없으면 만들어 저장한다. 추출·Group·검색이 함께 쓴다. | - |
| `memory/xmemory` `usecase` | `SearchMemory`를 구현한다. Component·Episode 검색 결과를 `## Components`·`## Episodes` 아래 `- entry` 줄로 쓰고(Episode는 `[savedAt=...]` 접두), 줄 단위로 최대 8,000자까지 담으며 entry 없이 남은 마지막 title은 버린다. 담을 것이 없으면 no-match 문구를 반환한다. | - |
| `memory/xmemory` `usecase/episode` | 대화용으로 질문에 가까운, 사용자가 읽을 수 있는 Episode를 찾는다. | - |
| `sourceimport` `usecase` | source record와 reference 원본을 저장하고 주입 job을 접수한 뒤, worker round에서 job을 하나씩 꺼내 reference 해석 record를 저장한다. | [sourceimport](sourceimport/impl/src/main/kotlin/com/homeassistant/feature/sourceimport/usecase/README.md) |
| `chat` `usecase` | 10분 세션 lease와 provider conversation을 관리하고, agent가 turn 중 context tool로 context를 찾게 한다. | [conversation](chat/impl/src/main/kotlin/com/homeassistant/feature/chat/usecase/README.md) |
| `memory/xmemory` `usecase/episode` | proposal을 원자적으로 저장하고 Component 할당 queue 행을 같은 transaction으로 남긴다. | - |
| `todo` `usecase` | 가족 todo를 만들고 고치고 지운다. 하위 todo는 최상위 todo의 공개 범위를 따르고, 담당자는 그 todo를 볼 수 있는 구성원만 될 수 있다. 공개 범위 변경·삭제는 작성자나 `MANAGE_TODOS` 권한자만 한다. 다른 사람이 맡기면 담당자에게, 마감일 09:00(Asia/Seoul)부터는 담당자(없으면 작성자)에게 한 번 알림을 같은 transaction으로 outbox에 남긴다. | - |
| `calendar` `usecase` | 가족 일정을 만들고 고치고 지운다. 반복 일정은 규칙 하나로 저장하고 조회할 때 기간 안의 회차로 펼치며, 한 회차만 뺄 수 있다. 참석자는 그 일정을 볼 수 있는 구성원만 될 수 있다. 공개 범위 변경·삭제는 작성자나 `MANAGE_CALENDAR_EVENTS` 권한자만 한다. 시작 30분 전부터, 종일 일정은 첫날 09:00(Asia/Seoul)부터 참석자(없으면 작성자)에게 회차마다 한 번 알림을 같은 transaction으로 outbox에 남긴다. | - |
| `notification` `usecase` | 브라우저의 Web Push 구독을 보관하고, 다른 feature가 변경과 같은 transaction으로 outbox에 남긴 알림을 구독한 모든 브라우저로 보낸다. 사라진 구독은 지우고, 실패하면 1분부터 두 배씩 늘려 다시 보내며 5번 실패하면 포기한다. | - |

## 전체 episode 쓰기 흐름

```mermaid
sequenceDiagram
    actor Caller
    participant Import as SourceImportService
    participant Access as UserAccessPolicy
    participant Sources as SourceRecordRepository
    participant Jobs as SourceImportJobQueue
    participant Round as AnalyzeSubmittedSourcesService
    participant Reference as SourceReferenceInterpreter
    participant Update as ExtractWaitingSources
    participant Queue as EpisodeExtractionQueue
    participant Extractor as EpisodeExtractor
    participant DB as EpisodeRepository

    Caller->>Import: submit(request)
    Import->>Access: 작성자와 audience 인가 확인
    Import->>Sources: source record와 reference 원본 저장
    Import->>Jobs: 주입 job 등록
    Import-->>Caller: SourceImportSubmissionResult(jobId)
    Round->>Jobs: 준비된 job 하나 claim
    opt PDF 또는 이미지 reference
        Round->>Reference: 페이지/이미지별 근거 해석
        Round->>Sources: 원본에 연결한 해석 record 저장
    end
    Round->>Jobs: 완료(record 수) 또는 실패(오류) 기록
    Update->>Queue: 아직 추출하지 않은 source 하나의 record claim
    Update->>Extractor: claim한 record에서 proposal 추출
    Update->>DB: episode + evidence + 할당 queue 행 + 추출 표시 원자적 commit
```

접수 요청은 source record 저장과 job 등록까지가 성공의 기준이다. 분석 worker는 job을 하나씩 처리해 reference
해석 record를 저장한 뒤 job을 완료로 기록한다. episode 추출은 memory update round의 첫 단계가 source마다 하고,
canonical commit에 추출 표시와 Component 할당 queue 행을 함께 남긴다. Component 배정은 같은 round가 이어서 처리하며,
실패해도 저장된 canonical episode를 되돌리지 않는다.

HTTP 지식 입력은 인증된 application userId로 `SourceImport`를 직접 호출하고, 같은 사용자가 최근 job들의 상태를 조회한다.

## HTTP chat 응답 흐름

```mermaid
sequenceDiagram
    actor User
    participant HTTP as Authenticated HTTP adapter
    participant Chat as ChatService
    participant Sessions as ChatSessionRepository
    participant Gateway as ChatGateway
    participant Tools as Context tool server
    participant Memory as SearchMemory

    User->>HTTP: question
    HTTP->>Chat: answer(authenticated user, question)
    Chat->>Sessions: findActiveByUser + save(Renewal)
    opt 활성 session 없음
        Chat->>Gateway: begin()
        Gateway-->>Chat: chatId
    end
    Chat->>Gateway: chat(chatId, prompt + contextToken)
    loop agent가 필요한 만큼
        Gateway->>Tools: search_memory / find_transactions
        opt search_memory
            Tools->>Memory: search(owner, query)
        end
        Tools-->>Gateway: tool result
    end
    Gateway-->>Chat: answer
    Chat-->>HTTP: AnswerReady / Failed
    HTTP-->>User: HTTP response
```

사용자 목록과 application UserId는 공통 identity 기능이다. Slack 등록·최초 질문 재개·
명령과 DM 처리는 제거했다. HTTP 인증은 사람의 이름·비밀번호 로그인 세션 cookie와 기계의 Bearer API key를 받는다.
세션 격리와 10분 idle 만료는 `ChatService`가 관리한다.

## 문서 유지 규칙

- 실제 use case 구현이 있는 각 leaf package에는 `README.md`를 둔다.
- 각 README에는 최소 하나의 Mermaid `sequenceDiagram`으로 정상 흐름과 중요한 분기를 표현한다.
- input/output port나 호출 순서가 바뀌면 같은 변경에서 해당 README를 갱신한다.
- diagram participant에는 구현 기술보다 application 역할 또는 port 이름을 사용한다.
