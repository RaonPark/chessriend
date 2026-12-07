-- 퍼즐 풀이 기록: 방문자(로그인 전이라 브라우저 익명 ID)별 퍼즐 결과.
-- 결과가 정해지는 순간(첫 오답·정답 보기·한 번에 풂) 기록하고, 기록이 있는 퍼즐은 그 방문자에게 다시 내지 않는다.
-- 첫 기록만 남긴다("다시 풀기"는 기록을 바꾸지 않음).
-- 로그인이 생기면 visitor_id 의 기록을 계정으로 옮긴다.
CREATE TABLE puzzle_attempts (
    visitor_id    UUID         NOT NULL,   -- 브라우저 익명 ID (X-Visitor-Id 헤더)
    puzzle_id     BIGINT       NOT NULL REFERENCES puzzles(id) ON DELETE CASCADE,
    outcome       VARCHAR(10)  NOT NULL,   -- SOLVED(한 번에 풂) | FAILED(한 번이라도 틀림) | REVEALED(정답 보기)
    hint_used     BOOLEAN      NOT NULL,
    attempted_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),

    PRIMARY KEY (visitor_id, puzzle_id)
);

-- 퍼즐 삭제(게임 삭제·재생성) 시 CASCADE 조회용
CREATE INDEX idx_puzzle_attempts_puzzle_id ON puzzle_attempts (puzzle_id);
