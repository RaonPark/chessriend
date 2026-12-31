# Claude 설정 정리 — 훅 오탐 · 읽히지 않는 MCP 설정 · 추적하지 않을 파일

## What

- `kotlin-conventions` 훅(macOS·Windows)이 `GlobalExceptionHandler.kt`의 `ResponseEntity`를 검사하지 않는다.
- `.claude/settings.local.json`의 `mcpServers`(`postgresql`, `serena`)를 지웠다.
- `docs/claude-setup.md`, `CLAUDE.md`에서 두 서버 설명을 뺐다.
- `.claude/scheduled_tasks.lock`을 추적에서 뺐다. 이 파일과 `.DS_Store`를 `.gitignore`에 더했다.

## Why

- 전역 예외 핸들러는 상태 코드를 정하려고 `ResponseEntity`를 쓰는데, 파일을 고칠 때마다 위반으로 잡혔다.
- `claude mcp list`에 `playwright`와 꺼 둔 `figma`만 나온다. 설정 파일의 `mcpServers`는 로드되지 않았다.
- `scheduled_tasks.lock`은 Claude Code가 실행 중에 만드는 잠금 파일(세션 ID·PID)이고, `.DS_Store`는 macOS가 만드는 파일이라 공유할 내용이 없다.

## 확인

| 훅 | 대상 | 종료 코드 |
|---|---|---|
| macOS·Windows 판 | `GlobalExceptionHandler.kt` | 0 (통과) |
| macOS·Windows 판 | `ResponseEntity`를 쓰는 다른 파일 | 2 (차단) |

Windows 판은 macOS의 bash로 돌려 확인했다. Windows에서 직접 돌리지는 않았다.

## 변경 파일

- `.claude/hooks/kotlin-conventions.sh`, `.claude/hooks/windows/kotlin-conventions.sh`
- `.claude/settings.local.json`
- `docs/claude-setup.md`, `CLAUDE.md`
- `.gitignore`, `.claude/scheduled_tasks.lock`(추적 해제)
