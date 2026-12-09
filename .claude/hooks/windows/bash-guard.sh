#!/bin/bash
# Windows(Git Bash)판 bash-guard — 위험한 Bash 명령을 차단(deny)하거나 확인(ask)한다.
#
# 차단 규칙(DENY/ASK 목록)은 맥 판 ../bash-guard.sh 의 파이썬 코드를 그대로 쓴다. 규칙은 그 파일 한 곳에서 관리한다.
# 맥 판은 shebang 이 #!/usr/bin/python3 라 Windows 에서 바로 실행하면 bash 가 파이썬 코드를 해석해 문법 오류(exit 2)로
# 죽고, PreToolUse 에서 exit 2 는 '차단'이라 모든 Bash 호출이 막힌다. 여기서는 Windows 의 python 으로 실행만 한다.
source "$(dirname "${BASH_SOURCE[0]}")/_lib.sh"

if [[ -z "$PY" ]]; then
  echo "bash-guard: python 을 찾지 못해 위험 명령 검사를 건너뜁니다 (python 설치 후 다시 시도)" >&2
  exit 1 # 비차단 오류 — 명령은 그대로 진행
fi

exec "$PY" "$HOOKS_DIR/bash-guard.sh"
