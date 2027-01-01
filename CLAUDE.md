# CLAUDE.md

## 작업 방식

- 로컬 `C:\homeServers`에서만 작업한다. 별도 요청이 없으면 코드 수정과 build·test는 전부 worktree(`C:\homeServers\.worktrees\<이름>`)에서 한다.
- PC에서는 바꾸는 부분의 unit test만 돌리고, 나머지 테스트와 검사는 CI에서만 돌린다.
- 새 기능이나 설계가 필요한 작업은 시작 전에 인터뷰한다. 코드와 문서를 먼저 읽고, 사용자가 고려하지 못했을 요구사항, 예외 상황, 영향 범위를 추천안과 함께 묻는다. 코드에서 알 수 있는 것은 묻지 않고, 작고 분명한 작업은 바로 한다.
- 인터뷰를 거친 작업은 구현 전에 계획을 쓰고, 작성 과정을 모르는 Claude가 사용자의 요청·답변 원문과 계획만 보고 심사한다. 요청에 없는 일(실험·기능 포함)과 표준 이름·출처를 대지 못하는 새 개념을 잡아 고친 뒤, 사용자가 계획을 승인하면 구현한다.
- 범위가 합의되면 그것만 한다. 범위 밖의 리팩터링, wiring, 파일 수정은 하지 않고, 작업 중 발견한 문제는 고치지 말고 알린다. 질문에는 답만 하고 수정하지 않는다.
- 코드 변경은 커밋하기 전에 작성 과정을 모르는 Claude의 심사를 최대 3회 거친다. 이 문서의 위반과 읽히지 않는 코드를 잡되, 구조를 늘려서 고치지 않는다. 남은 위반은 이유와 함께 적는다.
- 설계가 승인된 작업은 심사를 마친 단위마다 worktree의 작업 브랜치에 커밋으로 쌓고, 사용자는 커밋별로 몰아서 리뷰한다. 리뷰 지적은 해당 커밋을 고쳐서 반영한다.
- master 반영, push, merge, PR은 명시적으로 요청할 때만 한다.

## 설계 원칙

- 항상 best practice를 적용한다. 코드와 UI/UX 모두 해당하며, 방식을 직접 고안하지 않는다.
- 시니어 아키텍트처럼 책임 경계와 의존 방향부터 정한다.
- Hexagonal: 규칙은 `domain`·`application`, 외부 시스템은 adapter 뒤에 둔다.
- SRP, KISS, DRY. 추측성 추상화는 만들지 않는다.
- 요구사항이 표준 설계 관례나 알려진 anti-pattern(범용 `Repository<T>`·`Reader<Q,R>`, 조건 없는 전체 조회, 가져온 뒤 거르기 등)과 충돌하면 설계·구현 전에 근거와 표준 대안을 짧게 제시하고, 사용자가 결정할 때까지 진행하지 않는다.
- 설계안에는 AS-IS와 TO-BE sequence diagram을 함께 그린다. 두 그림의 기준은 제안하는 변경 하나로 맞추고, node 이름은 최대한 같게 한다.

## Public API·method

- orchestration 형태로 작성한다. 내부 구현을 읽지 않아도 함수 이름과 반환값만으로 기능을 파악할 수 있어야 한다.
- KDoc을 반드시 작성한다.
- KDoc은 한글로 작성한다.

## 피해야 할 결함

- 의존 방향 위반 (Dependency Rule), 포트 경계 누수 (Leaky Abstraction)
- 추상화 수준 혼합 (SLAP 위반)
- 의도를 드러내지 않는 이름 (Intention-Revealing Names 위반)
- 불필요한 wrapper (Middle Man / Lazy Class)
- 위치가 맞지 않는 코드 (Misplaced Responsibility)
- SRP 위반 (Divergent Change, God Class), DRY 위반 (Duplicated Code, Shotgun Surgery)
- 죽은 코드, 쓰이지 않는 포트·어댑터
- 추측성 일반화 (Speculative Generality), 기존 코드 재발명
- 과잉 방어 코드, 예외 삼키기
- 흐름 제어용 Boolean·null·가변 임시 변수 (Flag Argument, Primitive Obsession)
- 작업 흔적: 경위 주석, 코드와 어긋난 주석·README, 남은 TODO·디버그 코드
- 주변 코드와 다른 관례
- 구현에 묶인 테스트
