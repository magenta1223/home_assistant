# CLAUDE.md

## 작업 방식

- 로컬 `C:\homeServers`에서만 작업한다. 별도 요청이 없으면 코드 수정과 build·test는 전부 worktree(`C:\homeServers\.worktrees\<이름>`)에서 한다.
- 코드 변경은 master로 옮기기 전에 작성 과정을 모르는 Claude의 심사를 최대 3회 거친다. 이 문서의 위반과 읽히지 않는 코드를 잡되, 구조를 늘려서 고치지 않는다. 남은 위반은 이유와 함께 적는다.
- 커밋 단위가 준비되면 변경을 메인 폴더 local master에 미커밋 상태로 옮기고, diff와 검증 결과를 보여주고 승인을 받는다.
- 승인 후 커밋하고, 그다음 커밋을 준비한다.
- push, merge, PR은 명시적으로 요청할 때만 한다.
- 요청받은 것만 한다. 질문에는 답만 하고 수정하지 않는다.

## 설계 원칙

- 시니어 아키텍트처럼 책임 경계와 의존 방향부터 정한다.
- Hexagonal: 규칙은 `domain`·`application`, 외부 시스템은 adapter 뒤에 둔다.
- SRP, KISS, DRY. 추측성 추상화는 만들지 않는다.

## Public API·method

- orchestration 형태로 작성한다. 내부 구현을 읽지 않아도 함수 이름과 반환값만으로 기능을 파악할 수 있어야 한다.
- KDoc을 반드시 작성한다.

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
