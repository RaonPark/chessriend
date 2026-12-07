-- 전술 퍼즐: 내 게임에서 상대가 실수(mistake/blunder)한 직후, 내가 유리해지는 전술 기회가 있던 포지션.
-- 실전에서 내가 그 수를 찾았든 놓쳤든 저장하고(found_in_game), 게임을 지우면 함께 지워진다(ON DELETE CASCADE).
CREATE TABLE puzzles (
    id                       BIGINT       PRIMARY KEY,
    game_id                  BIGINT       NOT NULL REFERENCES games(id) ON DELETE CASCADE,
    move_index               INT          NOT NULL,   -- 퍼즐 자리에서 실전에 둔 내 수의 메인라인 ply 인덱스 (0-based)
    color                    VARCHAR(5)   NOT NULL,   -- 푸는 쪽 (WHITE/BLACK)
    fen                      TEXT         NOT NULL,   -- 시작 포지션 (상대 실수 직후, 내 차례)
    last_move                VARCHAR(5)   NOT NULL,   -- 상대의 실수 (UCI, 보드 강조용)
    last_move_san            VARCHAR(10)  NOT NULL,   -- 상대의 실수 (SAN)
    opponent_classification  VARCHAR(20)  NOT NULL,   -- 상대 실수 분류: mistake | blunder
    solution                 TEXT         NOT NULL,   -- 정답 UCI 수열, 공백 구분 (리체스 퍼즐 DB 관례). 항상 내 수로 끝남
    played_san               VARCHAR(10)  NOT NULL,   -- 실전에서 내가 둔 수
    found_in_game            BOOLEAN      NOT NULL,   -- 실전에서 정답을 찾았는지
    themes                   VARCHAR(30)[] NOT NULL DEFAULT '{}', -- 전술 테마 (PuzzleTheme 이름, 예: {FORK,HANGING_PIECE}). 테마 필터에 사용
    created_at               TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT uq_puzzles_game_move UNIQUE (game_id, move_index)
);

-- 게임별 퍼즐 생성 완료 표시. 퍼즐이 0개여도 남겨서 서버 시작 시 백필이 같은 게임을 다시 처리하지 않게 한다.
CREATE TABLE puzzle_generations (
    game_id       BIGINT       PRIMARY KEY REFERENCES games(id) ON DELETE CASCADE,
    puzzle_count  INT          NOT NULL,
    generated_at  TIMESTAMPTZ  NOT NULL
);
