#!/bin/bash
# Windows(Git Bash)판 — 맥 판 ../eslint-check.sh 와 같은 검사.
# Frontend lint guard: run ESLint on edited frontend files.
# Triggered on PostToolUse for Edit/Write. Exit 2 sends stderr back to Claude.

set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_lib.sh"

HOOK_INPUT=$(cat)
[[ -n "$PY" ]] || exit 0

file_path=$(to_slash "$(json_get tool_input.file_path)")

[[ -z "$file_path" ]] && exit 0
# 프론트엔드 소스 파일만 대상 (eslint.config.js 가 있는 frontend/)
[[ "$file_path" == *"/frontend/"*.ts || "$file_path" == *"/frontend/"*.tsx \
   || "$file_path" == *"/frontend/"*.js || "$file_path" == *"/frontend/"*.jsx ]] || exit 0
[[ -f "$file_path" ]] || exit 0

project_dir=$(to_slash "${CLAUDE_PROJECT_DIR:-$(pwd)}")
frontend_dir="$project_dir/frontend"
[[ -d "$frontend_dir" ]] || exit 0
# 의존성 설치 전(pnpm install 안 함)이면 eslint 가 없어 'command not found' 가 린트 위반처럼 돌아간다 → 건너뜀
[[ -d "$frontend_dir/node_modules" ]] || exit 0

# 변경된 파일 1개에 대해서만 eslint 실행 (빠름)
output=$(cd "$frontend_dir" && pnpm exec eslint "$file_path" 2>&1) || {
  {
    echo "ESLint found issues in $file_path"
    echo ""
    echo "$output"
    echo ""
    echo "Fix the lint errors above before continuing."
  } >&2
  exit 2
}

exit 0
