-- Stockfish 포지션(FEN) 평가 영속 캐시 (로컬 환경 Caffeine L1 뒤의 L2 저장소).
-- 같은 정규화 FEN(앞 4필드: 기물배치·차례·캐슬링·앙파상) + depth + multi_pv 는 항상 동일한 평가 결과를 반환한다.
-- 자연 복합키 캐시이므로 Snowflake ID 없이 (fen_key, depth, multi_pv) 를 PK 로 둔다.
CREATE TABLE position_eval_cache (
    fen_key          VARCHAR(128) NOT NULL,
    depth            INT          NOT NULL,
    multi_pv         INT          NOT NULL,
    eval_json        JSONB        NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    last_accessed_at TIMESTAMPTZ  NOT NULL DEFAULT now(),

    PRIMARY KEY (fen_key, depth, multi_pv)
);

-- 오래 사용하지 않은 포지션 정리/eviction 조회용
CREATE INDEX idx_position_eval_cache_last_accessed_at ON position_eval_cache (last_accessed_at);
