# 외부 접속

운영 노트북의 서버는 `127.0.0.1:8080`에만 bind한다. 밖에서는 두 경로로 들어온다.

| 경로 | 주소 | 대상 |
|------|------|------|
| Cloudflare Tunnel | `https://homesecondbrain.app` | 인터넷 어디서나, Cloudflare Access를 통과한 사람 |
| Tailscale serve | `https://homeserver.tail6737dd.ts.net` | tailnet 기기 |

두 경로 모두 앱의 이름·비밀번호 로그인(`__Host-` session cookie)을 그대로 거친다. 앱 코드는 어느
경로로 들어왔는지 모른다.

## Cloudflare Tunnel

```text
Browser -> Cloudflare edge (Access) -> cloudflared (노트북 서비스) -> 127.0.0.1:8080
```

- cloudflared는 Cloudflare로 나가는 연결만 맺는다. 노트북이나 공유기에 열린 inbound 포트는 없다.
- tunnel은 대시보드에서 관리하는 remotely-managed tunnel `homeserver`다. route는 노트북 파일이 아니라
  대시보드에 있다.
- 노트북에는 Windows 서비스 `cloudflared`가 `C:\Program Files (x86)\cloudflared\cloudflared.exe`로
  돈다. tunnel token은 `C:\ProgramData\cloudflared\token`에 있고 저장소에 두지 않는다.

### Route

위에서부터 먼저 맞는 route가 적용된다.

1. `homesecondbrain.app`, path `^/mcp` → `http_status:404`
2. `homesecondbrain.app` → `http://127.0.0.1:8080`

`/mcp`는 chat agent가 같은 기기에서만 부르는 context tool server라 밖으로 내보내지 않는다.

### Access

- Self-hosted application `homesecondbrain.app`, policy는 허용한 가족 이메일만 `Allow`
- Login method는 One-time PIN 하나, instant authentication 켬
- session 1 month

앱에는 누구나 회원가입할 수 있으므로 Access 없이 route를 열지 않는다.

## 확인

노트북에서 cloudflared가 실제로 쓰는 route를 본다.

```powershell
sc query cloudflared
foreach ($p in 20241..20245) { try { (Invoke-WebRequest -UseBasicParsing -TimeoutSec 3 "http://127.0.0.1:$p/config").Content; break } catch {} }
```

밖에서는 로그인 전 모든 경로가 Access 로그인 화면(`*.cloudflareaccess.com`)으로 302되어야 한다.

```powershell
curl.exe -s -o NUL -w "%{http_code} %{redirect_url}`n" https://homesecondbrain.app/health
```

## token 교체

대시보드에서 tunnel token을 새로 받은 뒤 노트북 관리자 셸에서 서비스를 다시 설치한다.

```powershell
& "C:\Program Files (x86)\cloudflared\cloudflared.exe" service uninstall
& "C:\Program Files (x86)\cloudflared\cloudflared.exe" service install <token>
```
