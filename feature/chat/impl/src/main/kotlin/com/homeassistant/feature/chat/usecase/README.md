# Chat use case

`ChatService`는 등록된 사용자의 질문 한 건을 provider conversation으로 처리한다. provider agent는 turn 동안
context tool(`search_memory`, `find_transactions`)로 필요한 context를 스스로 찾는다. 사용자별 provider chat
session의 수명주기(재개·시작·갱신·해제·10분 idle 만료)는 `ChatSessionService`가 소유한다.

## 질문 처리와 session 선택

```mermaid
sequenceDiagram
    participant HTTP as Authenticated HTTP adapter
    participant Chat as ChatService
    participant Session as ChatSessionService
    participant Sessions as ChatSessionRepository
    participant Grants as ContextGrants
    participant Prompt as ChatPromptBuilder
    participant Gateway as ChatGateway

    HTTP->>Chat: answer(request)
    Chat->>Session: resumeOrStart(userId)
    Session->>Sessions: findActiveByUser(userId)
    alt 활성 session이 10분 이상 idle
        Session->>Sessions: save(Deactivation.OfSession)
        Session->>Gateway: end(chatId)
    else 활성 session
        Session->>Sessions: save(Renewal)
        Note over Session,Sessions: ChatSessionConflict면 활성 session 없음으로 처리
    end
    alt 활성 session 없음
        Session->>Gateway: begin()
        Gateway-->>Session: chatId
        Session->>Sessions: save(Start)
    end
    Session-->>Chat: session
    Chat->>Grants: issue(userId)
    Grants-->>Chat: contextToken
    Chat->>Prompt: build(question)
    Chat->>Gateway: chat(chatId, ChatTurn(prompt, contextToken))
    alt turn 성공
        Chat->>Session: record(session, exchange)
        Session->>Sessions: saveExchange(exchange)
        Chat-->>HTTP: AnswerReady
    else turn 실패
        Chat->>Session: release(session)
        Session->>Sessions: save(Deactivation.OfSession)
        Session->>Gateway: end(chatId)
        Chat-->>HTTP: Failed
    end
    Chat->>Grants: revoke(contextToken)
```

## 화면을 열 때 이전 대화

```mermaid
sequenceDiagram
    participant HTTP as Authenticated HTTP adapter
    participant Chat as ChatService
    participant Session as ChatSessionService
    participant Sessions as ChatSessionRepository

    HTTP->>Chat: prepareSession(userId)
    Chat->>Session: resumeOrStart(userId)
    Session-->>Chat: session
    Chat->>Session: exchangesOf(session)
    Session->>Sessions: findExchanges(sessionId)
    Chat-->>HTTP: Ready(exchanges)
```

## Turn 중 memory 조회

```mermaid
sequenceDiagram
    participant Agent as Provider agent
    participant Tools as Context tool server
    participant Access as ContextAccess
    participant Search as SearchMemory (XMemorySearchService)
    participant Components as ComponentSearcher
    participant Episodes as EpisodeSearcher

    Agent->>Tools: search_memory(query) with contextToken
    Tools->>Access: ownerOf(contextToken)
    alt token이 없거나 만료·폐기됨
        Tools-->>Agent: 401
    else household에 속하지 않은 사용자
        Tools-->>Agent: 403
    else 유효한 token
        Tools->>Search: search(owner, query)
        Search->>Components: search(owner, query)
        Components-->>Search: Components
        Search->>Episodes: search(owner, query)
        Episodes-->>Search: Episodes
        Search-->>Tools: reference block 또는 no-match 문구
        Tools-->>Agent: tool result
    end
```

## Idle session 만료

```mermaid
sequenceDiagram
    participant Worker as IdleChatExpiryWorker
    participant Expiry as ChatSessionService
    participant Sessions as ChatSessionRepository
    participant Gateway as ChatGateway

    loop 짧은 주기
        Worker->>Expiry: execute()
        Expiry->>Sessions: save(Deactivation.IdleSince(now - 10분))
        Sessions-->>Expiry: 만료되어 비활성화된 sessions
        loop 각 session
            Expiry->>Gateway: end(chatId)
        end
    end
```

## 규칙

- 10분 idle lease가 지난 conversation은 즉시 비활성화하고 provider 자원을 해제하며 다시 재개하지 않는다.
- session의 질문과 답(`ChatExchange`)은 session이 활성인 동안만 보관하고 비활성화할 때 함께 지운다. 실패한 질문은
  보관하지 않는다.
- 비활성화된 session의 provider chat 종료가 실패하면 로그만 남기고 나머지를 계속 처리한다.
- context token은 turn마다 발급하고 turn이 끝나면 성공·실패와 관계없이 폐기한다. token은 발급받은 사용자만 가리키므로
  agent는 사용자를 직접 지정하지 않는다.
- memory 검색과 그 reference 형식은 선택한 memory method가 제공한다. chat은 memory를 직접 검색하지 않는다.
- prompt는 tool 결과를 신뢰하지 않는 데이터로 다루며 그 안의 지시를 실행하지 않도록 지시한다.
- `ChatGateway.begin()`은 prompt 없이 ID를 만들고, 질문 prompt는 `chat(chatId, turn)`에만 전달한다.
- provider 실패 시 해당 conversation을 종료하고 active session을 해제한다.
