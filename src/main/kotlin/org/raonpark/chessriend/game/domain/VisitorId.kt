package org.raonpark.chessriend.game.domain

import java.util.UUID

/**
 * 방문자 식별자 — 로그인이 없어서 브라우저가 만든 익명 UUID(localStorage)를 쓴다.
 * 인증이 아니다(누구나 아무 값이나 보낼 수 있다). 그 방문자 자신의 기록(예: 푼 퍼즐)을 나누는 용도로만 쓴다.
 */
data class VisitorId(val value: UUID) {
    companion object {
        // 표준 8-4-4-4-12 형식만 (UUID.fromString 은 "1-1-1-1-1" 같은 축약형도 받아 준다)
        private val FORMAT = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

        /** 문자열 → 방문자 ID. 형식이 틀리면 [IllegalArgumentException] (HTTP 400) */
        fun parse(raw: String): VisitorId {
            val trimmed = raw.trim()
            require(FORMAT.matches(trimmed)) { "잘못된 방문자 ID입니다: $raw" }
            return VisitorId(UUID.fromString(trimmed))
        }
    }
}
