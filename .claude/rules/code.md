---
paths:
  - "**/*.{kt,kts,ts,js,vue,css,py,sql,ps1,sh}"
---

# 코드

가족의 서버에서 몇 년을 쉬지 않고 도는 코드다.

**오래 돈다.** 쌓이는 것에는 치우는 때가 있고, 바깥을 부를 때는 기다리는 한도가 있고, 다시 시도하는 일에는 그만두는 때가 있다. 하나가 실패해도 나머지는 계속 가고, 실패는 삼키지 않고 드러낸다. 도중에 꺼져도 하던 일을 잃거나 두 번 하지 않는다. 조회는 필요한 것만 DB에서 조건으로 골라 온다.

**볼 사람만 본다.** 누가 보고 고칠 수 있는지는 화면이 아니라 서버가 요청마다 확인한다. 비밀값과 가족의 기록은 로그에 남기지 않는다.

**경계가 분명하다.** Clean architecture, hexagonal architecture를 따른다. 의존은 안쪽으로만 향한다(Dependency Rule). 규칙은 `domain`과 `usecase`에, DB·HTTP·Claude 같은 바깥 기술은 adapter 안에만 있다. 포트에 바깥 기술이 비치면 경계가 샌 것이다(Leaky Abstraction). 코드는 그 책임을 맡은 곳에 둔다(Misplaced Responsibility). `architecture-test`는 이 경계를 지킨다. 실패하면 규칙은 그대로 두고 설계를 고쳐라. 그래도 안 풀리면 나에게 물어라.

**단순하다.** 있어야 할 이유가 있는 것만 있다. 한 가지 일은 한 곳에서만 하고(SRP, DRY), 이미 있는 코드는 가져다 쓴다. 넘기기만 하는 wrapper(Middle Man, Lazy Class), 언젠가 쓸 것 같아 만든 추상화(Speculative Generality), 쓰이지 않는 코드와 포트·어댑터, 일어날 수 없는 일을 막는 코드는 뺀다.

**그대로 읽힌다.** 이름이 의도를 말하고(Intention-Revealing Names), 한 method는 한 수준의 이야기만 한다(SLAP). public API와 public method는 orchestration 형태로 써서 이름과 반환값만 봐도 무엇을 하는지 알 수 있고, 한글 KDoc이 반드시 있다. 흐름은 Boolean·null·가변 임시 변수가 아니라 뜻이 있는 타입으로 가른다(Flag Argument, Primitive Obsession). 주변 코드와 같은 방식으로 쓴다. 주석과 README는 지금 코드를 말하고, 작업하던 흔적(경위, TODO, 디버그 코드)은 남지 않는다.

**test가 이유를 말한다.** 조건, 거절, 분기마다 그것이 필요한 상황을 이름으로 한 test가 있다. 안의 구현이 아니라 밖에서 보이는 동작을 확인한다.

Kotlin 한 줄은 120자까지다. 넘으면 CI가 실패해 배포되지 않는다.
