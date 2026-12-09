#!/bin/bash
# Windows(Git Bash)판 — 맥 판 ../tsc-check.sh 와 같은 동작.
# 프론트엔드 타입체크 (턴 종료 시 1회).
# Stop 이벤트에서 동작: 변경된 프론트 .ts/.tsx 가 있을 때만 tsc 로 프로젝트 전체 타입 검사.
# 타입 에러가 있으면 exit 2 로 stderr 를 Claude 에 돌려 턴을 멈추지 않고 수정하게 함.
set -euo pipefail

HOOK_INPUT=$(cat)

# Stop 훅 재진입(무한 루프) 방지: 이미 stop-hook 처리 중이면 통과.
# python 이 없어도 동작하도록 JSON 원문에서 직접 확인한다.
if [[ "$HOOK_INPUT" =~ \"stop_hook_active\"[[:space:]]*:[[:space:]]*true ]]; then
  exit 0
fi

project_dir="${CLAUDE_PROJECT_DIR:-$(pwd)}"
project_dir="${project_dir//\\//}"
frontend_dir="$project_dir/frontend"
[[ -d "$frontend_dir" ]] || exit 0
# 의존성 설치 전(pnpm install 안 함)이면 tsc 가 없어 검사할 수 없다 → 건너뜀
[[ -d "$frontend_dir/node_modules" ]] || exit 0

# 변경(스테이지/언스테이지/untracked)된 프론트 ts/tsx 가 없으면 검사 생략
changed=$(cd "$project_dir" && git status --porcelain 2>/dev/null | grep -E 'frontend/.*\.(ts|tsx)$' || true)
[[ -z "$changed" ]] && exit 0

output=$(cd "$frontend_dir" && pnpm exec tsc -b --noEmit 2>&1) || {
  {
    echo "TypeScript 타입 에러 (변경된 프론트 파일에 대한 프로젝트 전체 검사):"
    echo ""
    echo "$output"
    echo ""
    echo "타입 에러를 수정한 뒤 마무리하세요."
  } >&2
  exit 2
}
exit 0
