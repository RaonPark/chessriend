#!/usr/bin/python3
# PreToolUse(Bash) 확인: 기능 브랜치에서 git commit 할 때 그 브랜치의 작업내역이 없으면 사용자에게 묻는다(ask) (docs.md).
#   - 대상 브랜치: feat/ feature/ fix/ bugfix/ update/
#     chore/·docs/ 브랜치는 Claude 설정·문서 정리처럼 작업내역을 쓰지 않는 일이 많아 건너뛴다.
#   - 찾는 파일: docs/work-logs/<영역>/<브랜치 이름의 / 를 _ 로 바꾼 것>_작업내역.md
#   - 막지 않는다. 확인 창에서 그대로 커밋할 수 있다.
# Windows 판(windows/worklog-check.sh)도 이 파일을 Windows 의 python 으로 실행한다. 규칙은 여기 한 곳에서 관리한다.
import json
import os
import re
import subprocess
import sys
import unicodedata

try:
    data = json.loads(sys.stdin.buffer.read().decode("utf-8"))
except Exception:
    sys.exit(0)

cmd = (data.get("tool_input", {}) or {}).get("command", "") or ""
if data.get("tool_name") != "Bash" or not re.search(r"\bgit(\s+-[cC]\s+\S+)*\s+commit\b", cmd):
    sys.exit(0)

root = os.environ.get("CLAUDE_PROJECT_DIR") or data.get("cwd") or os.getcwd()
try:
    branch = subprocess.run(
        ["git", "-C", root, "rev-parse", "--abbrev-ref", "HEAD"],
        capture_output=True, text=True, timeout=5,
    ).stdout.strip()
except Exception:
    sys.exit(0)

if not re.match(r"^(feat|feature|fix|bugfix|update)/.+", branch):
    sys.exit(0)

expected = unicodedata.normalize("NFC", branch.replace("/", "_") + "_작업내역.md")
logs_dir = os.path.join(root, "docs", "work-logs")
try:
    areas = [os.path.join(logs_dir, a) for a in os.listdir(logs_dir)]
except OSError:
    areas = []

# 맥에서는 한글 파일 이름이 NFD 로 나올 수 있어 NFC 로 맞춰 비교한다
for area in areas:
    if os.path.isdir(area) and any(unicodedata.normalize("NFC", f) == expected for f in os.listdir(area)):
        sys.exit(0)

print(json.dumps({
    "hookSpecificOutput": {
        "hookEventName": "PreToolUse",
        "permissionDecision": "ask",
        "permissionDecisionReason": (
            f"'{branch}' 브랜치의 작업내역이 없습니다. "
            f"docs/work-logs/<영역>/{expected} 를 먼저 쓰거나(.claude/rules/docs.md), 작업내역 없이 커밋하려면 승인하세요."
        ),
    }
}, ensure_ascii=False))
