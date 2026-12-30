# 운영 서버 Claude CLI 인증을 장기 토큰으로 전환

- 상태: DONE (2026-12-30)
- 우선순위: P1

## 문제

운영 서버의 채팅과 LLM 작업은 노트북의 Claude CLI(`claude --print`)를 호출한다. CLI는 일반 로그인(`claude auth login`)으로
인증되어 있고, 짧은 access token을 refresh token으로 자동 갱신한다. 갱신이 한 번 실패하면 세션이 끊긴다.

- 2026-12-02: `.credentials.json`이 11/27 이후 갱신되지 않아 `OAuth session expired and could not be refreshed`로
  모든 턴이 실패했고, `/api/episode/conversation`이 503을 반환했다. 2026-12-04 재로그인으로 복구했다.
- 앱 로그에는 `TURN_FAILED`만 남아 인증 실패인지 알 수 없었다.

## 목표

- `claude setup-token`으로 발급한 1년 토큰을 서버 프로세스 환경변수 `CLAUDE_CODE_OAUTH_TOKEN`으로 넘긴다.
- 토큰은 `.env`와 같은 수준으로 관리하고, 만료일을 기록해 1년마다 교체한다.

## 완료 조건

- 운영 서버가 일반 로그인 없이 `CLAUDE_CODE_OAUTH_TOKEN`만으로 채팅 턴을 처리한다.
- 토큰 만료일과 교체 절차가 운영 문서에 있다.

## 결과

- 2026-12-26 23:45에 로그인이 다시 풀려 채팅이 503을 반환했다. 2026-12-30에 1년 토큰을 발급해 노트북 작업 계정의
  사용자 환경 변수 `CLAUDE_CODE_OAUTH_TOKEN`에 저장하고 런타임을 재시작했다. 앱 코드는 바꾸지 않았다.
- 서버는 `.env`를 읽지 않으므로 `GITHUB_DEPLOY_TOKEN`처럼 사용자 환경 변수에 두었다.
- 만료일과 교체 절차는 [server-auto-deploy.md](../../server-auto-deploy.md#claude-cli-토큰)에 있다.
- 검증: 재시작 후 2026-12-30 23:23에 일반 로그인이 풀린 상태에서 운영 채팅 턴 2건이 이 토큰만으로 성공했다.
- 남은 제약: 토큰은 자동으로 갱신되지 않으므로 만료 전에 직접 교체해야 한다.
