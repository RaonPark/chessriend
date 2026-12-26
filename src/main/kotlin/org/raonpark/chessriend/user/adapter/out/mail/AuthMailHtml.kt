package org.raonpark.chessriend.user.adapter.out.mail

import org.raonpark.chessriend.user.domain.SignupCode
import java.net.URI

/**
 * 인증 메일의 HTML. 시안은 docs/mockups/auth-mail-ui.html A안.
 *
 * Gmail·Outlook 은 웹폰트·SVG·flex 를 지우므로 표와 태그 안 스타일로만 그린다.
 * `<style>` 은 다크 모드를 지원하는 메일 앱에서만 쓰이고, 지워져도 라이트 모습은 그대로다.
 */
internal object AuthMailHtml {

    fun signupCode(title: String, code: SignupCode, notes: List<String>) =
        page(title, """<div class="code" style="white-space:nowrap;font-size:0">${digits(code.value)}</div>""", notes)

    fun link(title: String, label: String, link: URI, notes: List<String>) = page(
        title,
        """<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0"><tr><td class="btn" align="center" bgcolor="#7a4a24" style="border-radius:6px;background-color:#7a4a24"><a class="btn-a" href="$link" style="display:block;padding:13px 16px;font-size:15px;line-height:20px;font-weight:700;color:#ffffff;text-decoration:none">$label</a></td></tr></table>""",
        notes,
    )

    /** 숫자 사이에 공백을 넣지 않는다. 넣으면 드래그해서 복사한 코드가 띄어져 나온다 */
    private fun digits(code: String) = code.mapIndexed { index, digit ->
        val gap = if (index < code.lastIndex) "margin-right:6px;" else ""
        """<span style="display:inline-block;width:36px;height:48px;line-height:48px;${gap}border-bottom:2px solid #a8a29e;text-align:center;font-size:28px;font-weight:800;color:#1c1917">$digit</span>"""
    }.joinToString("")

    /** 맨 앞의 숨긴 글은 받은편지함 목록에서 제목 옆에 보이는 미리보기다 */
    private fun page(title: String, main: String, notes: List<String>) = """
        <!DOCTYPE html>
        <html lang="ko">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <meta name="color-scheme" content="light dark">
        <title>$title</title>
        <style>
        @media (prefers-color-scheme: dark) {
          .page { background-color:#1b1917 !important }
          .card { background-color:#232120 !important; border-color:#44403c !important }
          .logo { color:#d9a877 !important }
          .title { color:#fafaf9 !important }
          .note { color:#d6d3d1 !important }
          .code span { color:#fafaf9 !important; border-color:#78716c !important }
          .btn { background-color:#d9a877 !important }
          .btn-a { color:#1b1917 !important }
        }
        </style>
        </head>
        <body class="page" style="margin:0;padding:0;background-color:#f5f5f4">
        <div style="display:none;max-height:0;overflow:hidden">${notes.joinToString(" ")}</div>
        <table class="page" role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#f5f5f4" style="background-color:#f5f5f4;font-family:-apple-system,BlinkMacSystemFont,'Apple SD Gothic Neo','Malgun Gothic',sans-serif;word-break:keep-all">
        <tr><td align="center" style="padding:28px 8px">
          <table class="card" role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#ffffff" style="max-width:420px;background-color:#ffffff;border:1px solid #e7e5e4;border-radius:8px;border-collapse:separate;text-align:left">
            <tr><td style="padding:28px 24px 0"><span class="logo" style="font-size:16px;line-height:24px;font-weight:800;color:#7a4a24"><span style="font-size:20px">&#9822;&#xFE0E;</span>&nbsp;Chessriend</span></td></tr>
            <tr><td class="title" style="padding:20px 24px 0;font-size:24px;line-height:32px;font-weight:800;color:#1c1917">$title</td></tr>
            <tr><td style="padding:16px 24px 0">$main</td></tr>
            <tr><td class="note" style="padding:24px 24px 28px;font-size:14px;line-height:22px;color:#57534e">${notes.joinToString("<br>")}</td></tr>
          </table>
        </td></tr>
        </table>
        </body>
        </html>
    """.trimIndent()
}
