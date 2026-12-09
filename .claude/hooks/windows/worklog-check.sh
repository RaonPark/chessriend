#!/bin/bash
# Windows(Git Bash)판 worklog-check — 기능 브랜치에서 커밋할 때 작업내역이 없으면 확인을 받는다.
#
# 판정 규칙은 맥 판 ../worklog-check.sh 의 파이썬 코드를 그대로 쓴다. 규칙은 그 파일 한 곳에서 관리한다.
# 맥 판은 shebang 이 #!/usr/bin/python3 라 여기서는 Windows 의 python 으로 실행만 한다.
source "$(dirname "${BASH_SOURCE[0]}")/_lib.sh"

[[ -n "$PY" ]] || exit 0 # python 이 없으면 검사를 건너뛴다 (커밋은 그대로 진행)

exec "$PY" "$HOOKS_DIR/worklog-check.sh"
