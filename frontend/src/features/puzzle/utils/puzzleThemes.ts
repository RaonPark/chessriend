import type { PuzzleTheme } from '../types/puzzle'

/** 테마 한글 이름과 한 줄 설명 (칩·결과 패널) */
export const PUZZLE_THEMES: Record<PuzzleTheme, { label: string; description: string }> = {
  CHECKMATE: { label: '체크메이트', description: '정답 라인이 체크메이트로 끝납니다' },
  DOUBLE_CHECK: { label: '더블 체크', description: '두 기물이 동시에 체크해 킹이 피할 수밖에 없습니다' },
  DISCOVERED_CHECK: { label: '디스커버드 체크', description: '기물이 비키면서 뒤에 있던 기물이 체크합니다' },
  DISCOVERED_ATTACK: { label: '디스커버드 어택', description: '기물이 비키면서 뒤의 원거리 기물이 공격선을 엽니다' },
  FORK: { label: '포크', description: '한 기물이 두 목표를 동시에 노립니다' },
  HANGING_PIECE: { label: '지켜지지 않은 기물', description: '아무도 지키지 않는 기물을 그냥 잡습니다' },
  ABSOLUTE_PIN: { label: '절대 핀', description: '킹에 묶여 움직일 수 없는 기물을 노립니다' },
  RELATIVE_PIN: { label: '상대 핀', description: '비키면 뒤의 더 비싼 기물을 잃는 기물을 노립니다' },
  SKEWER: { label: '스큐어', description: '비싼 기물을 비키게 한 뒤 그 뒤의 기물을 잡습니다' },
  X_RAY: { label: 'X-ray', description: '상대 기물을 꿰뚫어 그 너머 칸을 노립니다' },
  TRAPPED_PIECE: { label: '기물 트래핑', description: '도망칠 칸이 없는 기물을 가둬 잡습니다' },
  ATTRACTION: { label: '유인(디코이)', description: '희생으로 상대 기물을 나쁜 칸으로 끌어들입니다' },
  DEFLECTION: { label: '디플렉션', description: '수비 기물을 끌어내 지키던 칸을 노립니다' },
  CLEARANCE: { label: '정리 희생', description: '칸이나 줄을 비워 다른 기물이 쓰게 합니다' },
  INTERFERENCE: { label: '간섭', description: '수비 기물의 줄 사이에 끼어들어 수비를 끊습니다' },
  INTERMEZZO: { label: '사잇수', description: '바로 되잡지 않고 더 강한 수를 먼저 둡니다' },
  QUIET_MOVE: { label: '조용한 수', description: '체크도 잡기도 아닌 조용한 수가 결정적입니다' },
  ZUGZWANG: { label: '추크츠방', description: '상대가 어떤 수를 둬도 손해인 상황을 만듭니다' },
}

/** 결과 패널용 테마 이름. 체크메이트는 "N수 메이트"로 구체화 */
export function themeLabel(theme: PuzzleTheme, playerMoveCount: number): string {
  if (theme === 'CHECKMATE') return `${playerMoveCount}수 메이트`
  return PUZZLE_THEMES[theme].label
}
