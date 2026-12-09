#!/usr/bin/python3
# PreToolUse(Edit|Write) 가드: 백엔드 테스트에 JUnit5 `@Test`가 새로 들어오는 것을 막는다 (testing.md).
#   - 막는 경우: 편집 결과에 JUnit 테스트 import가 있고,
#       (a) 새로 만드는 파일이거나
#       (b) 결과에 `@SpringBootTest`가 없을 때 (Spring을 띄우지 않는 테스트는 DescribeSpec)
#   - 허용: 아직 JUnit5로 남은 기존 `@SpringBootTest` 파일 8개의 편집
#     → 8개를 Kotest로 다 옮기면 (b)의 `@SpringBootTest` 예외를 없앤다.
# Windows 판(windows/test-style-guard.sh)도 이 파일을 Windows 의 python 으로 실행한다. 규칙은 여기 한 곳에서 관리한다.
import json
import os
import re
import sys

try:
    data = json.load(sys.stdin)
except Exception:
    sys.exit(0)

tool = data.get("tool_name", "")
inp = data.get("tool_input", {}) or {}
path = (inp.get("file_path", "") or "").replace("\\", "/")

if tool not in ("Edit", "Write") or "/src/test/kotlin/" not in path or not path.endswith(".kt"):
    sys.exit(0)

exists = os.path.isfile(path)
current = ""
if exists:
    try:
        with open(path, encoding="utf-8") as f:
            current = f.read()
    except Exception:
        sys.exit(0)

# 편집이 끝난 뒤의 내용을 만든다
if tool == "Write":
    result = inp.get("content", "") or ""
else:
    old = inp.get("old_string", "") or ""
    new = inp.get("new_string", "") or ""
    if not old or old not in current:
        sys.exit(0)  # Edit 자체가 실패할 편집 — 판단하지 않는다
    result = current.replace(old, new) if inp.get("replace_all") else current.replace(old, new, 1)

JUNIT_TEST = re.compile(
    r"^\s*import\s+org\.junit\.jupiter\.(api\.(Test|\*)|params\.(ParameterizedTest|\*))\s*$"
    r"|@org\.junit\.jupiter\.api\.Test\b",
    re.MULTILINE,
)
if not JUNIT_TEST.search(result):
    sys.exit(0)

spring = "@SpringBootTest" in result
if exists and spring:
    sys.exit(0)  # JUnit5로 남은 기존 @SpringBootTest 파일 — 옮기기 전까지 허용

why = "새 테스트 파일" if not exists else "Spring을 띄우지 않는 테스트"
how = (
    "`@SpringBootTest`면 `DescribeSpec` + `@ApplyExtension(SpringExtension::class)` + 생성자 주입 (예: FolderPersistenceAdapterTest)"
    if spring
    else "`DescribeSpec`(describe → it) + MockK"
)
print(json.dumps({
    "hookSpecificOutput": {
        "hookEventName": "PreToolUse",
        "permissionDecision": "deny",
        "permissionDecisionReason": (
            f"{why}에 JUnit5 @Test를 쓰려고 합니다. 이 프로젝트의 백엔드 테스트는 Kotest입니다: {how}. "
            "기준은 .claude/rules/testing.md. JUnit5는 아직 옮기지 않은 기존 @SpringBootTest 8개에만 남아 있습니다."
        ),
    }
}, ensure_ascii=False))
sys.exit(0)
