# Identity use case

`UserRegistryService`는 등록된 application 사용자 목록을 제공하는 `UserRegistry` input port이면서,
등록 여부를 판단하는 `UserAccessPolicy` 구현이기도 하다.

`UserAuthenticationService`는 이름과 비밀번호로 사용자를 등록하고 세션으로 로그인 상태를 유지하는
`UserAuthentication` input port다.

`HouseholdService`는 초대 코드로 가구(household)를 이루고 구성원을 보여 주는 `Households` input port다.

## 목록과 인가

```mermaid
sequenceDiagram
    participant Caller as Application caller
    participant Registry as UserRegistryService
    participant Users as UserRepository

    Caller->>Registry: list()
    Registry->>Users: findAll()
    Users-->>Registry: 표시 이름이 있는 RegisteredUser 목록
    Registry-->>Caller: RegisteredUser 목록

    Caller->>Registry: isAuthorized(userId)
    Registry->>Users: findById(userId)
    Users-->>Registry: RegisteredUser 또는 null
    Registry-->>Caller: authorization result
```

## 등록과 로그인

```mermaid
sequenceDiagram
    participant Http as HTTP route
    participant Auth as UserAuthenticationService
    participant Users as UserRepository
    participant Hasher as PasswordHasher
    participant Sessions as UserSessionRepository

    Http->>Auth: signUp(name, password)
    Auth->>Hasher: hash(password)
    Auth->>Users: save(UserRegistration(user, hash))
    Users-->>Auth: RegisteredUser 또는 UserNameConflict
    Auth-->>Http: RegisteredUser 또는 UserNameTakenException

    Http->>Auth: login(name, password)
    Auth->>Users: findCredentialByName(name)
    Auth->>Hasher: matches(password, hash)
    Auth->>Sessions: deleteExpiredBy(now), save(세션 id 해시, userId, 만료)
    Auth-->>Http: LoginSession 또는 InvalidCredentialsException

    Http->>Auth: resolveSession(sessionId)
    Auth->>Sessions: findUnexpired(세션 id 해시, now)
    Sessions-->>Auth: 만료 전이면 StoredSession
    Auth-->>Http: UserId 또는 null
```

## 가구 초대와 합류

```mermaid
sequenceDiagram
    participant Http as HTTP route
    participant Service as HouseholdService
    participant Households as HouseholdRepository

    Http->>Service: create(userId)
    Service->>Households: findMembersOf(userId)
    Service->>Households: save(HouseholdMembership(새 가구, userId, ADMIN))
    Service-->>Http: 구성원 목록 또는 AlreadyInHouseholdException

    Http->>Service: invite(userId)
    Service->>Households: findMembershipOf(userId)
    Note over Service: 가구가 없거나 역할이 MANAGE_MEMBERS를 주지 않으면 PermissionDeniedException
    Service->>Households: save(StoredInvitation(코드 해시, 가구, 만료))
    Service-->>Http: HouseholdInvitation(코드, 만료)

    Http->>Service: join(userId, code)
    Service->>Households: findUnexpiredInvitation(코드 해시, now)
    Households-->>Service: StoredInvitation 또는 null
    Service->>Households: findMembersOf(userId)
    Service->>Households: save(HouseholdMembership(초대한 가구, userId, MEMBER))
    Service->>Households: deleteInvitationByCodeHash(코드 해시)
    Service-->>Http: 구성원 목록, InvalidInvitationException 또는 AlreadyInHouseholdException
```

## 규칙

- 표시 이름의 빈 값 금지와 50자 제한은 domain의 `RegisteredUser`가 소유한다.
- HTTP 인증·열람자 목록은 기존 application userId와 등록 사용자 목록을 사용한다.
- 사용자는 각자 이름과 비밀번호로 직접 가입한다. 비밀번호 변경·재설정은 제공하지 않는다.
- 이름은 유일하다. 비밀번호는 8자 이상이며 해시만 저장한다. 세션은 90일 뒤 만료되고 id의 해시만 저장한다.
- 기계 client는 비밀번호 대신 `HTTP_MEMBER_API_KEYS_JSON`의 Bearer key를 쓴다. key의 userId는 등록된 사용자여야 하며,
  아니면 서버가 시작하지 않는다. 그래서 사용자가 0명인 DB에서는 이 설정을 비워 두고 시작한다.
- 누구나 이름과 비밀번호로 가입한다. 가입만으로는 가구가 없고, 가구가 없으면 가구 만들기와 합류 말고는 아무 기능도 쓰지 못한다.
- 사용자는 가구 하나에만 속한다. 가구를 만든 사람은 그 가구의 ADMIN, 초대로 합류한 사람은 MEMBER다.
  역할의 권한은 `HouseholdRole`에 고정한다. 초대는 `MANAGE_MEMBERS` 권한(ADMIN)만 발급·목록 조회·취소한다.
- 초대는 비밀이 아닌 `invitationId`로 가리키고, 발급자와 발급 시각을 남긴다. 목록에는 코드를 내보내지 않는다.
- ADMIN은 구성원을 내보내고 역할을 바꾼다. 내보낸 사람은 가구가 없어져 합류 말고는 아무 기능도 쓰지 못한다.
- 가구에는 ADMIN이 한 명 이상 있다. 마지막 ADMIN을 내보내거나 MEMBER로 바꾸면 `LastAdminException`이다.
- 초대 코드는 8자, 하루 뒤 만료, 한 번만 쓴다. 코드의 해시만 저장한다.
- 혼자인 가구에 있던 사람은 다른 가구에 합류하며 옮긴다. 다른 사람과 이미 함께인 사람의 합류는 거부한다.
