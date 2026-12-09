#!/bin/bash
# Windows(Git Bash)판 — 맥 판 ../flyway-guard.sh 와 같은 동작.
#   - PreToolUse  : 이미 main(또는 origin/main)에 병합된 V*__*.sql 수정 차단.
#                   Flyway 는 체크섬을 검증하므로 적용된 마이그레이션을 고치면 기동 실패.
#   - PostToolUse : 마이그레이션이 추가/변경되면 ./gradlew generateJooq 재생성을 Claude 에 환기.
# 맥 판과 다른 점: file_path 의 '\' 정규화, 드라이브 문자 대소문자 무시 비교, JSON 은 bash 에서 직접 출력.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_lib.sh"

HOOK_INPUT=$(cat)
[[ -n "$PY" ]] || exit 0

event=$(json_get hook_event_name)
file_path=$(to_slash "$(json_get tool_input.file_path)")

[[ -z "$file_path" ]] && exit 0
# db/migration/ 아래 .sql 만 대상
[[ "$file_path" == *"/db/migration/"*.sql ]] || exit 0

case "$event" in
  PreToolUse)
    repo_root=$(git rev-parse --show-toplevel 2>/dev/null) || exit 0 # 예: D:/chessriend
    # 'd:/...' 와 'D:/...' 가 섞여 올 수 있어 대소문자 무시로 접두어 비교
    shopt -s nocasematch
    [[ "$file_path" == "$repo_root/"* ]] || exit 0
    shopt -u nocasematch
    rel=${file_path:${#repo_root}+1}

    base=""
    for b in main origin/main; do
      if git rev-parse --verify "$b" >/dev/null 2>&1; then base="$b"; break; fi
    done
    [[ -z "$base" ]] && exit 0

    # base 브랜치에 이미 존재하면 = 병합된 마이그레이션 → 불변
    if git cat-file -e "$base:$rel" 2>/dev/null; then
      reason="이미 '$base'에 병합된 Flyway 마이그레이션($rel)입니다. 수정하면 체크섬 불일치로 기동이 실패합니다. 대신 새 버전 파일(V<다음번호>__...sql)을 추가하세요."
      printf '{"hookSpecificOutput":{"hookEventName":"PreToolUse","permissionDecision":"deny","permissionDecisionReason":"%s"}}\n' "$reason"
    fi
    exit 0
    ;;
  PostToolUse)
    context="Flyway 마이그레이션이 변경되었습니다. 스키마가 바뀌었다면 './gradlew generateJooq'로 jOOQ 생성 코드를 재생성하세요 (database.md 규칙)."
    printf '{"hookSpecificOutput":{"hookEventName":"PostToolUse","additionalContext":"%s"}}\n' "$context"
    exit 0
    ;;
esac
exit 0
