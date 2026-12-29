# 채팅에서 지식 저장하기

- 상태: VERIFY — 사용자 리뷰 남음
- 우선순위: Feature P0

## 문제

2026-12-27(798c8d84)에 "직접 쓰기"가 화면에서 없어져, 아는 것을 앱에 직접 넣을 방법이 없다.
서버는 여전히 글을 source record로 받는다.

## 목표

채팅에서 말한 내용 중 기억할 만한 것을 agent가 골라 저장을 제안하고, 사용자가 버튼을 누르면 저장한다.

## 사용자가 정한 것

- 저장은 MCP tool로 열고, agent가 대화에서 자동으로 tool을 고른다.
- 사용자가 확인한 것만 저장한다. 확인은 채팅 답변이 아니라 버튼으로 받는다.

## 설계

표준 이름은 human-in-the-loop 승인이다(MCP tools 명세의 사용자 확인 권장). agent가 부르는 tool은 제안만 남기고,
저장은 로그인한 사용자의 HTTP 요청으로만 일어난다. 그래서 agent는 확인 없이 저장할 수 없다.

제안과 저장은 모두 `sourceimport`가 맡는다. 채팅 서버 코드(`feature/chat`)는 아래 prompt 한 문장만 바꾼다.

### AS-IS

```mermaid
sequenceDiagram
    actor User as 사용자
    participant Page as ConversationPage
    participant Chat as ChatService
    participant Agent as Claude agent

    User->>Page: "분리수거 화요일로 바뀌었어"
    Page->>Chat: POST /api/episode/conversation
    Chat->>Agent: 질문
    Agent-->>Chat: 답변
    Chat-->>Page: 답변
    Note over Page,Agent: 저장되는 것이 없다
```

### TO-BE

```mermaid
sequenceDiagram
    actor User as 사용자
    participant Page as ConversationPage
    participant Chat as ChatService
    participant Agent as Claude agent
    participant Proposals as KnowledgeProposals
    participant Import as SourceImport

    User->>Page: "분리수거 화요일로 바뀌었어"
    Page->>Chat: POST /api/episode/conversation
    Chat->>Agent: 질문
    Agent->>Proposals: propose_knowledge(title, statement)
    Proposals-->>Agent: 버튼을 눌러야 저장된다
    Agent-->>Chat: 답변
    Chat-->>Page: 답변
    Page->>Proposals: GET /api/knowledge/proposals
    Proposals-->>Page: 기다리는 제안
    User->>Page: 볼 사람을 고르고 [저장]
    Page->>Proposals: POST /api/knowledge/proposals/{id}/accept
    Proposals->>Import: submit(source record, 볼 사람)
    Note over Import: 이후 Episode·Component 추출은 지금과 같다
```

### 동작

- 카드에는 저장될 문장 그대로와 볼 수 있는 사람 선택(지금의 `AudienceChoice`), [저장], [저장 안 함]이 있다.
  볼 사람을 고르기 전에는 [저장]을 누를 수 없다.
- 문장은 카카오 기록과 같은 `이름: 문장` 형식이다. 이름은 로그인한 사용자의 표시 이름을 서버가 붙인다.
- 제안은 DB에 남아, 화면을 다시 열거나 대화가 10분 뒤 끝나도 [저장]이나 [저장 안 함]을 누를 때까지 보인다.
- 제안은 제안받은 본인에게만, 제안받은 가족에 있는 동안만 보이고 저장하거나 지울 수 있다. 가족을 옮기면 옛 가족의 내용이
  새 가족에 저장되지 않는다.
- 저장하면 source record가 된다. source type은 `chat`, source name은 agent가 붙인 제목, 기록 시각은 제안한 시각이다.
  제목은 가져오기 탭의 최근 기록에 나온다.
- 중복 판정 key는 제안의 id(UUID)다. 같은 말을 다른 날 하면 새 기록이 된다.
- source record 저장, 가져오기 작업 등록, 제안 삭제는 지금의 `UnitOfWork`로 한 번에 일어난다. 중간에 실패하면 모두 취소되고
  제안이 남아 다시 누를 수 있다.
- 이미 저장했거나 지운 제안에 [저장]·[저장 안 함]을 다시 누르면 아무 일도 하지 않는다.
- 카드의 문장을 고치고 싶으면 채팅으로 말한다. agent가 새 제안을 만든다.

### Port와 tool

```kotlin
/**
 * Keeps what an agent proposes to remember until the user it was proposed to accepts or dismisses it. A user sees and
 * decides only their own proposals, and only while in the household they were proposed in.
 */
interface KnowledgeProposals {
    /** Keeps [statement], titled [title], as said by [userId] and returns it waiting for their decision. */
    fun propose(userId: UserId, title: String, statement: String): KnowledgeProposal

    /** The proposals waiting for [userId]'s decision, oldest first. */
    fun findWaiting(userId: UserId): List<KnowledgeProposal>

    /**
     * Submits [userId]'s proposal [id] as a source record readable as [access] and stops keeping it, both or neither.
     * Does nothing when no such proposal is waiting.
     */
    fun accept(userId: UserId, id: KnowledgeProposalId, access: AccessControl)

    /** Drops [userId]'s proposal [id] without saving it. Does nothing when no such proposal is waiting. */
    fun dismiss(userId: UserId, id: KnowledgeProposalId)
}
```

`propose_knowledge`의 description에 적을 규칙:
- 사용자가 기억해 달라고 하거나, 나중에도 쓸 사실·결정·일정을 말했을 때 부른다. 질문, 인사, 할 일(`create_todo`가 맡는다), tool이 돌려준 내용에는 부르지 않는다.
- statement는 사용자의 말로 쓰되 대화 맥락에서 대상을 채우고, 말하지 않은 것은 더하지 않는다.
- 사용자가 버튼을 눌러야 저장되므로 저장했다고 말하지 않는다.

## 바꾸는 곳

1. `sourceimport`: `KnowledgeProposals`와 구현, `KnowledgeProposalRepository`와 테이블, 새 Flyway migration 하나
2. `sourceimport`: 제안 조회·저장·삭제 HTTP route. 볼 사람 요청을 `AccessControl`로 바꾸는 코드는 지금의 import route와 함께 쓴다.
3. `sourceimport`: `propose_knowledge` MCP tool. `app`에서 `/mcp`와 route에 연결
4. `web`: 대화 화면에 제안 카드. 화면에 들어올 때와 답변이 끝날 때(실패한 답변 포함) 제안을 다시 읽는다.
5. `chat`: `ChatPromptBuilder`의 "조회 결과가 부족하면 저장된 기록에 답이 없다고 말한다"를 사용자가 질문했을 때로 한정한다.
   지금은 알려주는 말에도 "기록에 없다"고 답할 수 있다. 제안 규칙은 prompt가 아니라 tool description에 둔다.

각 번호를 커밋 하나로 쌓는다.

## 범위 밖

- 사진·PDF 첨부, 카드에서 문장 직접 수정, 저장한 기록 삭제
- 바뀐 사실의 옛 기록 정리: 옛 기록과 새 기록이 함께 검색될 수 있다.

## 검증

- unit test: 본인이 아닌 사용자는 제안을 볼 수도 저장할 수도 없다, [저장] 전에는 source record가 없다,
  두 번 저장해도 기록은 하나다, 저장이 실패하면 제안이 남는다, [저장 안 함]은 아무것도 저장하지 않는다.
- 로컬 서버에서 실제 채팅으로 제안, 저장, 가져오기 탭 표시, 다른 대화에서 검색되는 것까지 확인한다.
