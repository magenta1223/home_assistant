# Windows master 자동 배포

배포는 pull 방식 Continuous Deployment다. 운영 노트북이 5분마다 `scripts/deploy-master.ps1`을 실행해
GitHub Actions CI(`.github/workflows/ci.yml`)가 통과시킨 최신 master 커밋을 확인하고, 아직 배포하지 않은
커밋이면 빌드해서 배포한다. 테스트와 품질 검사는 CI가 한 번만 하고, 노트북은 `:app:installDist`만 한다.
런타임 재시작은 배포와 분리해 매일 오전 4시에 `scripts/restart-runtime.ps1`이 한다.

## 배포 흐름

1. GitHub API로 master push에서 CI가 성공한 가장 최근 run의 커밋을 조회한다. 최신 커밋의 CI가 아직
   도는 중이면 그 전 통과 커밋이 대상이고, 다음 주기에 최신 커밋으로 넘어간다.
2. 대상이 `runtime/deploy/deployed-sha.txt`(배포된 커밋)나 `runtime/deploy/failed-sha.txt`(배포에 실패한
   커밋)와 같으면 로그를 남기지 않고 끝낸다.
3. checkout을 대상 커밋으로 fast-forward하고 GitHub에 `production` 환경 deployment를 만든 뒤
   `in_progress`로 기록한다.
4. `:app:installDist` 결과를 `runtime/releases/<sha>`로 복사한다. 여기까지는 실행 중인 런타임을 건드리지 않는다.
5. 런타임을 멈추고 `runtime/current` junction을 새 release로 바꾼 뒤 시작하고 `/health`를 확인한다.
   `run-server.cmd`는 `runtime/current/bin/app.bat`을 실행한다.
6. 성공하면 `deployed-sha.txt`를 기록하고 GitHub deployment를 `success`로 바꾼 뒤, 새 release와 직전
   release를 포함해 최근 release 3개만 남긴다.
7. 4~5번이 실패하면 `failed-sha.txt`를 기록하고 GitHub deployment를 `failure`로 바꾼다. 5번에서 실패했으면
   그 전에 아래 자동 복구를 한다. 4번 실패는 런타임을 건드리기 전이므로 복구할 것이 없다. `failure` 설명에는
   실패 메시지와, 있으면 복구 결과가 140자까지 들어간다. 실패한 커밋은 다시 시도하지 않고 다음 통과 커밋을
   기다린다.
8. 4번 전에 실패하면(예: 토큰 없음, GitHub API 실패, CI 통과 커밋 없음, 저장소·branch·worktree 검사 실패,
   fast-forward 불가) 실패로 기록하지 않는다. 원인이 해결될 때까지 주기마다 다시 시도하며 그때마다 로그를 남긴다.

배포 로그, lock, 기록 파일은 gitignored `runtime/deploy/` 아래에 있다. `runtime/releases/`와
`runtime/current`도 gitignored다.

## 자동 복구

런타임 정지, release 전환, 시작, health 확인 중 하나가 실패하면 다음을 한다.

- 런타임을 다시 멈추고 `runtime/current`를 직전 release(`deployed-sha.txt`의 커밋)로 되돌린다.
- 앱은 마이그레이션을 적용하기 전에 `db/backups/homeAssistant-pre-V<n>-<yyyyMMdd-HHmmss>.sqlite`를 만든다.
  이번 배포가 런타임을 멈춘 뒤 생긴 백업이 있으면 새 release가 DB를 마이그레이션한 것이므로, 가장 이른 그
  백업을 `db/homeAssistant.sqlite`로 복원하고 `-wal`·`-shm` 파일을 지운다. 실패한 DB는
  `db/backups/homeAssistant-failed-<sha>.sqlite`로 옮겨 남긴다. 새 release는 healthy가 된 적이 없으므로
  그사이 쓰인 데이터는 보통 없다고 본다.
- 직전 release를 다시 시작하고 `/health`를 확인한다.
- 직전 release 폴더가 없으면(전환 후 첫 배포) 같은 release를 다시 시작해 본다. 이때 DB는 복원하지 않는다.

Git checkout은 되돌리지 않는다. 실행되는 코드는 `runtime/current`가 정하고, 실패한 커밋은
`failed-sha.txt`가 막는다.

## 전제 조건

- `HomeSecondBrain`이라는 부팅 트리거 예약 작업이 저장소 루트를 작업 디렉터리로 하여
  `run-server.cmd`를 실행한다.
- 런타임 작업과 배포·재시작 작업은 Git 로그인이 준비되고 아래 `CLAUDE_CODE_OAUTH_TOKEN`이 설정된 동일한 Windows
  계정으로 실행한다.
- 작업 계정은 저장소, `runtime/`, `db/`에 접근할 수 있어야 한다.
- 배포 스크립트는 런타임과 같은 DB 경로를 쓴다. `DB_PATH` 환경 변수가 있으면 그것을, 없으면 앱 기본값
  `db/homeAssistant.sqlite`를 저장소 기준으로 쓰므로, `DB_PATH`를 쓰면 런타임과 배포 작업에 같게 둔다.
- 배포·재시작 예약 작업은 런타임 재시작을 위해 가장 높은 권한으로 실행한다.
- 작업 계정의 사용자 환경 변수 `GITHUB_DEPLOY_TOKEN`에 이 저장소 전용 fine-grained personal access token을
  둔다. 권한은 Repository access를 `magenta1223/home_assistant` 하나로 하고, Actions read와 Deployments
  read/write만 준다.

  ```powershell
  [Environment]::SetEnvironmentVariable("GITHUB_DEPLOY_TOKEN", "<token>", "User")
  ```

런타임 작업 이름이 다르면 두 스크립트의 `-RuntimeTaskName` 인수로 지정한다.

## Claude CLI 토큰

채팅과 LLM 작업이 실행하는 Claude CLI는 작업 계정의 사용자 환경 변수 `CLAUDE_CODE_OAUTH_TOKEN`으로 인증한다.
`claude setup-token`이 발급하는 1년 토큰이며, 현재 토큰은 2026-12-30에 발급해 2027-12-30에 만료된다.
만료 전에 노트북의 작업 계정에서 다음과 같이 교체하고 이 날짜를 고친다.

1. 새 토큰을 발급한다. 토큰은 화면에만 한 번 나온다.

   ```powershell
   claude setup-token
   ```

2. 토큰을 저장한다. 입력한 값은 화면과 명령 기록에 남지 않는다.

   ```powershell
   $token = Read-Host "token" -AsSecureString
   [Environment]::SetEnvironmentVariable("CLAUDE_CODE_OAUTH_TOKEN", [Net.NetworkCredential]::new("", $token).Password, "User")
   ```

3. 관리자 PowerShell에서 런타임을 재시작해 새 값을 읽게 한다.

   ```powershell
   powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File C:\homeServers\scripts\restart-runtime.ps1
   ```

## 작업 스케줄러 설정

두 작업 모두 프로그램은 `powershell.exe`, 시작 위치는 `C:\homeServers`이고, 사용자 로그온 여부와 관계없이
가장 높은 수준의 권한으로 실행한다. 두 스크립트는 같은 `runtime/deploy/deploy.lock`을 잡으므로 배포와
재시작이 겹치면 나중 것이 아무것도 하지 않고 끝난다.

`HomeSecondBrainDeploy`

- 인수: `-NoLogo -NoProfile -NonInteractive -ExecutionPolicy Bypass -File C:\homeServers\scripts\deploy-master.ps1`
- 트리거: 매일 00:00 시작, 5분마다 반복, 기간 무기한
- 이미 실행 중이면 새 인스턴스를 시작하지 않음

`HomeSecondBrainDailyRestart`

- 인수: `-NoLogo -NoProfile -NonInteractive -ExecutionPolicy Bypass -File C:\homeServers\scripts\restart-runtime.ps1`
- 트리거: 매일 오전 4시
- 이미 실행 중이면 새 인스턴스를 시작하지 않음
- 예약된 시간이 누락되었으면 가능한 즉시 실행

재시작은 런타임을 멈추고 시작한 뒤 `/health`를 확인한다. 실패하면 런타임 작업이 멈춰 있을 때 다시 시작하고
`/health`를 다시 확인한다.

## 전환 절차

이전 방식(`HomeSecondBrainDailyDeploy`가 매일 테스트 후 `app/build/install/app`을 덮어쓰고 재시작)에서
옮길 때 한 번 한다. 이 변경이 master에 들어간 뒤 이전 작업이 실행되면 새 `run-server.cmd`가 아직 없는
`runtime/current`를 실행하게 되므로, 1번은 master 반영 전에 한다.

1. 작업 스케줄러에서 `HomeSecondBrainDailyDeploy`를 사용 안 함으로 바꾼다.
2. 토큰을 만들어 `GITHUB_DEPLOY_TOKEN`을 설정한다.
3. 이 변경이 master에 들어가고 CI가 통과하면, 관리자 PowerShell을 새로 열어(환경 변수 반영) 런타임 작업을
   멈추고 checkout을 CI가 통과시킨 그 커밋으로 갱신한다. 실행 중인 런타임이 `app/build/install/app`의 jar를
   잡고 있으므로 첫 빌드 전에 멈추고, 포트 `8080`·`11435`가 닫혔는지 확인한다. checkout이 CI 통과 커밋보다
   앞서면 4번이 fast-forward 검사에서 멈추므로 `origin/master` 최신 커밋이 아니라 통과한 커밋으로 맞춘다.

   ```powershell
   Stop-ScheduledTask -TaskName HomeSecondBrain -TaskPath \
   git -C C:\homeServers fetch origin master
   git -C C:\homeServers merge --ff-only <CI를 통과한 커밋>
   ```

4. `deploy-master.ps1`을 직접 실행해 첫 release를 만들고 `runtime/current`를 연결한다. 직전 release가 없으므로
   이 배포가 실패하면 자동으로 되돌릴 곳이 없다. 이때는 `deployed-sha.txt`의 이전 커밋을 별도 worktree에서
   `:app:installDist`하고 결과를 `runtime/releases/<이전 sha>`로 복사한 뒤 아래 수동 복구를 따른다.

   ```powershell
   powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File C:\homeServers\scripts\deploy-master.ps1
   ```

5. `HomeSecondBrainDeploy`와 `HomeSecondBrainDailyRestart`를 등록하고 `HomeSecondBrainDailyDeploy`를 지운다.

## 안전 조건

- 현재 branch가 `master`가 아니거나 worktree가 dirty하면 중단한다.
- 배포 대상이 local `master`에서 fast-forward될 수 없으면 중단한다.
- 빌드가 실패하면 실행 중인 런타임을 건드리지 않는다. 이 커밋은 실패로 기록된다.
- 작업 스케줄러가 남긴 프로세스는 실행 파일 또는 명령줄이 저장소 경로에 속하는지 확인한 뒤에만
  parent 우선으로 process tree를 종료한다. parent 종료로 child PID가 먼저 사라지거나 확인 직후
  PID가 종료되는 경쟁은 정상 종료로 처리한다.
- 종료 성공 여부는 개별 `taskkill` exit code만으로 판단하지 않고 런타임 포트(`8080`, `11435`)가
  모두 닫혔는지 최종 확인한다.
- `/health`가 성공한 경우에만 `deployed-sha.txt`를 기록한다.
- GitHub deployment 상태 기록이 실패하면 로그에 남기고 배포는 계속한다.

## 수동 복구

자동 복구까지 실패하면 `runtime/deploy/deploy.log`를 확인하고 관리자 PowerShell에서 다음 순서로 복구한다.

1. `Stop-ScheduledTask -TaskName HomeSecondBrain -TaskPath \`
2. 정상이던 release로 `runtime/current`를 바꾼다. `rmdir`은 junction만 지우고 release는 남긴다.

   ```powershell
   cmd /c rmdir C:\homeServers\runtime\current
   New-Item -ItemType Junction -Path C:\homeServers\runtime\current -Target C:\homeServers\runtime\releases\<sha>
   ```

3. 그 release보다 새 마이그레이션이 DB에 적용됐으면 `db/backups`의 해당 `pre-V<n>` 백업을
   `db/homeAssistant.sqlite`로 복사하고 `-wal`·`-shm` 파일을 지운다.
4. `Start-ScheduledTask -TaskName HomeSecondBrain -TaskPath \`
5. `Invoke-RestMethod http://127.0.0.1:8080/health`
6. 그 release의 커밋을 `runtime/deploy/deployed-sha.txt`에 기록한다.

실패로 기록된 커밋을 다시 배포하려면 `runtime/deploy/failed-sha.txt`를 지운다.

## 배포 스크립트 회귀 테스트

`gradlew test`는 Kotlin 테스트와 함께 `scripts/test-deploy-runtime-control.ps1`을 실행한다. 이 테스트는
process tree 종료(parent/child 중복 listener, 종료 경쟁, 소유권 거부, 실제 종료 실패), 재시작 실패 후 복구,
배포 대상 판단(배포됨·실패 기록된 커밋 건너뛰기), release 전환과 실패 시 직전 release 복귀, DB 백업 복원,
오래된 release 정리를 검증한다. PowerShell 테스트만 실행하려면 다음 명령을 사용한다.

```powershell
.\gradlew.bat testDeploymentScripts
```
