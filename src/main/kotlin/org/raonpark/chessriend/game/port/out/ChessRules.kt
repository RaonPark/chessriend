package org.raonpark.chessriend.game.port.out

import org.raonpark.chessriend.game.domain.ParsedPgn
import org.raonpark.chessriend.game.domain.analysis.MoveContext

/**
 * 체스 규칙 처리 포트 — SAN 재생을 통한 FEN 재구성 + 희생 판정 + PGN 파싱 + UCI 수 적용(퍼즐 라인).
 * 도메인을 체스 라이브러리(chesslib)로부터 격리한다. 구현은 adapter/out/chess.
 */
interface ChessRules {

    /**
     * 표준 시작 포지션 PGN 문자열을 파싱하여 [ParsedPgn] 로 변환한다.
     * 메인라인 수순 + 코멘트 + 1단계 변형선 + 태그(플레이어/결과/시간/오프닝)를 추출한다.
     * 해석 불가한 PGN 이면 [IllegalArgumentException].
     */
    fun parsePgn(pgn: String): ParsedPgn
    /**
     * 시작 포지션부터 SAN 수열을 재생하여 각 포지션 FEN 목록을 반환.
     * 정상 재생 시 반환 길이 = sans.size + 1 (index 0 = 시작 포지션, index i+1 = sans[i] 적용 후).
     * 잘못된 수를 만나면 그 지점까지만 재생한 부분 목록을 반환한다.
     */
    fun reconstructFens(sans: List<String>): List<String>

    /**
     * [fenBefore] 에서 [san] 을 두었을 때의 희생 컨텍스트.
     * 파싱/적용 실패 시 null.
     */
    fun analyzeMove(fenBefore: String, san: String): MoveContext?

    /**
     * [fen] 에서 UCI 수([uci], 예: "e2e4", "e7e8q")를 둔 뒤의 FEN. 합법 수가 아니거나 해석 실패 시 null.
     */
    fun applyUci(fen: String, uci: String): String?

    /** 차례인 쪽이 둘 수 있는 합법 수가 없는지(체크메이트·스테일메이트). 해석 실패 시 true(더 진행하지 않음). */
    fun isGameOver(fen: String): Boolean
}
