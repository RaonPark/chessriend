-- 내 실수 퍼즐: 실전에서 내가 실수(mistake/blunder)한 장면에서, 그 수 대신 엔진 최선수를 찾는 퍼즐.
-- 전술 퍼즐과 같은 puzzles 테이블·풀이 기록(puzzle_attempts)을 쓰고 mode 로 나눈다.
-- 기존 행은 모두 전술 퍼즐(TACTIC)이다.

ALTER TABLE puzzles ADD COLUMN mode VARCHAR(10) NOT NULL DEFAULT 'TACTIC';  -- TACTIC | MISTAKE
ALTER TABLE puzzles ALTER COLUMN mode DROP DEFAULT;

-- 내 실수 퍼즐은 상대 실수에서 시작하지 않는다
ALTER TABLE puzzles ALTER COLUMN opponent_classification DROP NOT NULL;

-- 아래는 MISTAKE 에만 채운다 (TACTIC 은 null)
ALTER TABLE puzzles ADD COLUMN played_classification VARCHAR(20);  -- 실전에서 둔 내 수의 분류: mistake | blunder
ALTER TABLE puzzles ADD COLUMN phase VARCHAR(12);                  -- 장면 단계: OPENING | MIDDLEGAME | ENDGAME
ALTER TABLE puzzles ADD COLUMN candidates JSONB;                   -- 엔진 후보 [{move, cp, mate, grade}] — 점수는 백 기준, grade 는 BEST | GOOD | BAD. 판정을 생성 때 굳혀 둔다
ALTER TABLE puzzles ADD COLUMN best_line TEXT;                     -- 최선수부터 이어지는 엔진 수순 (UCI, 공백 구분)

-- 전술 퍼즐과 내 실수 퍼즐이 같은 자리에 함께 있을 수 있다 (상대 실수 직후 내가 또 실수한 장면)
ALTER TABLE puzzles DROP CONSTRAINT uq_puzzles_game_move;
ALTER TABLE puzzles ADD CONSTRAINT uq_puzzles_game_mode_move UNIQUE (game_id, mode, move_index);

-- 생성 완료 표시를 종류별로 나눈다 → 이미 분석된 게임도 서버 시작 시 내 실수 퍼즐이 백필된다
ALTER TABLE puzzle_generations ADD COLUMN mode VARCHAR(10) NOT NULL DEFAULT 'TACTIC';
ALTER TABLE puzzle_generations ALTER COLUMN mode DROP DEFAULT;
ALTER TABLE puzzle_generations DROP CONSTRAINT puzzle_generations_pkey;
ALTER TABLE puzzle_generations ADD PRIMARY KEY (game_id, mode);
