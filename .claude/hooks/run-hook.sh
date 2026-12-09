#!/bin/bash
# OS별 훅 디스패처 — settings.local.json 의 모든 훅 명령이 이 파일을 거친다.
#   사용: bash "${CLAUDE_PROJECT_DIR}/.claude/hooks/run-hook.sh" <훅이름>
#
#   macOS 등 (기본)    → .claude/hooks/<훅이름>.sh          기존 맥 스크립트를 그대로 실행 (내용·경로 변경 없음)
#   Windows (Git Bash) → .claude/hooks/windows/<훅이름>.sh  Windows 판
#
# 맥 스크립트는 /usr/bin/python3 · osascript · '/' 경로를 전제로 해서 Windows 에서 돌리면 깨진다.
# 특히 bash-guard 는 PreToolUse 에서 exit 2(=차단)로 죽어 모든 Bash 호출을 막는다.
# stdin(훅 JSON)과 CLAUDE_PROJECT_DIR 는 exec 로 그대로 넘어간다.

name="${1:?usage: run-hook.sh <hook-name>}"
dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

case "$(uname -s)" in
  MINGW* | MSYS* | CYGWIN*)
    target="$dir/windows/$name.sh"
    # Windows 판이 없는 훅은 건너뛴다 (맥 판으로 대신 돌리면 깨질 수 있음)
    [[ -f "$target" ]] || exit 0
    exec bash "$target"
    ;;
  *)
    exec "$dir/$name.sh"
    ;;
esac
