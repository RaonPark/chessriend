#!/bin/bash
# Windows(Git Bash)판 데스크톱 알림 — 맥 판 ../notify.sh(osascript)에 대응하는 Windows 토스트 알림.
# Wired to:
#   - Notification : Claude 가 사용자 입력/권한을 기다릴 때
#   - Stop         : Claude 가 응답(작업)을 마쳤을 때
# 알림은 부가 기능이라 실패해도 항상 exit 0. PowerShell 기동(~1초)이 턴 종료를 늦추지 않게 백그라운드로 띄운다.
set -uo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_lib.sh"

HOOK_INPUT=$(cat)

event=""
message=""
if [[ -n "$PY" ]]; then
  event=$(json_get hook_event_name)
  message=$(json_get message)
fi

case "$event" in
  Notification)
    title="Claude Code — 입력 필요"
    body="${message:-확인이 필요해요}"
    ;;
  Stop)
    title="Claude Code — 작업 완료"
    body="응답을 마쳤어요"
    ;;
  *)
    title="Claude Code"
    body="${event:-알림}"
    ;;
esac

# 한글이 코드페이지(cp949) 변환에서 깨지지 않게 제목·본문은 UTF-8 base64 로(환경변수),
# PowerShell 스크립트는 -EncodedCommand(UTF-16LE base64)로 넘긴다 → 따옴표·인젝션 문제도 없다.
# WinRT 토스트는 Windows PowerShell 5.1(powershell.exe)에서만 된다(pwsh 7 은 미지원).
b64() { printf '%s' "$1" | base64 | tr -d '\r\n'; }

read -r -d '' ps <<'PS1'
$dec = { param($s) [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($s)) }
$title = & $dec $env:CLAUDE_NOTIFY_TITLE
$body = & $dec $env:CLAUDE_NOTIFY_BODY
[void][Windows.UI.Notifications.ToastNotificationManager, Windows.UI.Notifications, ContentType = WindowsRuntime]
$xml = [Windows.UI.Notifications.ToastNotificationManager]::GetTemplateContent([Windows.UI.Notifications.ToastTemplateType]::ToastText02)
$text = $xml.GetElementsByTagName('text')
[void]$text.Item(0).AppendChild($xml.CreateTextNode($title))
[void]$text.Item(1).AppendChild($xml.CreateTextNode($body))
$appId = '{1AC14E77-02E7-4E5D-B744-2EB1AE5198B7}\WindowsPowerShell\v1.0\powershell.exe'
$toast = New-Object Windows.UI.Notifications.ToastNotification $xml
[Windows.UI.Notifications.ToastNotificationManager]::CreateToastNotifier($appId).Show($toast)
PS1

encoded=$(printf '%s' "$ps" | iconv -f UTF-8 -t UTF-16LE | base64 | tr -d '\r\n')

CLAUDE_NOTIFY_TITLE=$(b64 "$title") CLAUDE_NOTIFY_BODY=$(b64 "$body") \
  powershell.exe -NoProfile -NonInteractive -EncodedCommand "$encoded" </dev/null >/dev/null 2>&1 &

exit 0
