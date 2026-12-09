#!/bin/bash
# Windows(Git Bash)판 test-style-guard — 백엔드 테스트에 JUnit5 @Test가 새로 들어오는 것을 막는다.
#
# 판정 규칙은 맥 판 ../test-style-guard.sh 의 파이썬 코드를 그대로 쓴다. 규칙은 그 파일 한 곳에서 관리한다.
# 맥 판은 shebang 이 #!/usr/bin/python3 라 여기서는 Windows 의 python 으로 실행만 한다.
source "$(dirname "${BASH_SOURCE[0]}")/_lib.sh"

[[ -n "$PY" ]] || exit 0 # python 이 없으면 검사를 건너뛴다 (편집은 그대로 진행)

exec "$PY" "$HOOKS_DIR/test-style-guard.sh"
