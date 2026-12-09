#!/bin/bash
# Windows(Git Bash) 훅 공용 헬퍼 — windows/*.sh 가 source 한다. 단독 실행하지 않는다.
#
# 맥 판(../*.sh)과 다른 점
#   - /usr/bin/python3 가 없다 → PATH 에서 실제로 실행되는 python 을 찾는다
#     (WindowsApps 의 스토어 바로가기 python.exe 는 실행하면 실패하므로 돌려 보고 고른다)
#   - 훅 JSON 의 file_path 가 'D:\repo\src\...' 형태 → '\' 를 '/' 로 바꿔 경로 패턴을 맞춘다
#   - 파이썬 stdout 이 '\r\n' 을 쓰므로 값은 개행 없이 출력한다
#   - 한글 경로·명령이 cp949 로 깨지지 않게 PYTHONUTF8=1

export PYTHONUTF8=1

# .claude/hooks 디렉터리 (맥 판 스크립트가 있는 곳)
HOOKS_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

find_python() {
  local c
  for c in python3 python py; do
    if command -v "$c" >/dev/null 2>&1 && "$c" -c 'import sys' >/dev/null 2>&1; then
      printf '%s' "$c"
      return 0
    fi
  done
  return 1
}

PY=$(find_python) || PY=""

# 훅 JSON($HOOK_INPUT)에서 점 경로로 값을 꺼낸다. 예: json_get tool_input.file_path
json_get() {
  printf '%s' "${HOOK_INPUT:-}" | "$PY" -c '
import sys, json
try:
    d = json.load(sys.stdin)
except Exception:
    sys.exit(0)
for k in sys.argv[1].split("."):
    d = d.get(k) if isinstance(d, dict) else None
sys.stdout.write("" if d is None else str(d))
' "$1"
}

# 'D:\a\b' → 'D:/a/b' (Git Bash 의 cd·grep 과 맥 판의 '/' 패턴이 그대로 통한다)
to_slash() {
  printf '%s' "${1//\\//}"
}
