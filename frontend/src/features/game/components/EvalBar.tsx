import type { EvalResult } from '../utils/engineSearch'

interface EvalBarProps {
  evaluation: EvalResult | null
  isEvaluating: boolean
  orientation?: 'white' | 'black'
}

function evalToWhitePercent(evaluation: EvalResult | null): number {
  if (!evaluation) return 50

  if (evaluation.mate !== null) {
    // mate=0이면 부호로는 승자 판별 불가 → mateWinner 사용
    if (evaluation.mate === 0 && evaluation.mateWinner) {
      return evaluation.mateWinner === 'white' ? 100 : 0
    }
    // mate: 양수=백 메이트 유리, 음수=흑 메이트 유리
    return evaluation.mate > 0 ? 100 : 0
  }

  if (evaluation.cp !== null) {
    // cp를 0~100%로 변환 (sigmoid-like)
    // lichess 스타일: ±400cp에서 거의 끝단
    const cp = Math.max(-1000, Math.min(1000, evaluation.cp))
    return 50 + 50 * (2 / (1 + Math.exp(-0.004 * cp)) - 1)
  }

  return 50
}

function formatEval(evaluation: EvalResult | null): string {
  if (!evaluation) return ''

  if (evaluation.mate !== null) {
    // 이미 메이트 → 게임 결과로 표시
    if (evaluation.mate === 0 && evaluation.mateWinner) {
      return evaluation.mateWinner === 'white' ? '1-0' : '0-1'
    }
    return `M${Math.abs(evaluation.mate)}`
  }

  if (evaluation.cp !== null) {
    const value = Math.abs(evaluation.cp) / 100
    return value.toFixed(1)
  }

  return ''
}

export function EvalBar({ evaluation, isEvaluating, orientation = 'white' }: EvalBarProps) {
  const whitePercent = evalToWhitePercent(evaluation)
  const isFlipped = orientation === 'black'

  // 보드 방향에 따라 바 방향 조정
  // orientation='white': 상단=흑, 하단=백 → topPercent = 흑 비율
  // orientation='black': 상단=백, 하단=흑 → topPercent = 백 비율
  const topPercent = isFlipped ? whitePercent : (100 - whitePercent)

  // 새 장면의 첫 값은 몇 ms 뒤에 온다. 그동안 50%로 움직이기 시작하면 수를 넘길 때마다 막대가 출렁여 잠깐 기다린다
  const topTransition = `transition-all duration-300 ease-out ${evaluation ? '' : 'delay-150'}`

  // 상단/하단 색상도 orientation에 따라 뒤집기
  const topColor = isFlipped ? 'bg-white dark:bg-stone-200' : 'bg-stone-800 dark:bg-stone-950'
  const bottomColor = isFlipped
    ? 'bg-stone-800 dark:bg-stone-950'
    : 'bg-white dark:bg-stone-200'

  const isWhiteAdvantage = evaluation != null && (
    (evaluation.cp !== null && evaluation.cp > 0) ||
    (evaluation.mate !== null && evaluation.mate > 0) ||
    evaluation.mateWinner === 'white'
  )

  // 유리한 쪽 영역에 숫자 표시
  // orientation='white': 백 유리 → 하단(백 영역), 흑 유리 → 상단(흑 영역)
  // orientation='black': 백 유리 → 상단(백 영역), 흑 유리 → 하단(흑 영역)
  const showOnBottom = isFlipped ? !isWhiteAdvantage : isWhiteAdvantage

  // 텍스트 색상: 배경이 밝으면 어두운 글씨, 배경이 어두우면 밝은 글씨
  const topIsDark = !isFlipped
  const textColor = showOnBottom
    ? (topIsDark ? 'text-stone-700' : 'text-stone-100')   // bottom: flipped면 어두운 배경, 아니면 밝은 배경
    : (topIsDark ? 'text-stone-100' : 'text-stone-700')   // top

  return (
    <div className="relative flex h-full w-6 flex-col overflow-hidden rounded-md ring-1 ring-stone-300 dark:ring-stone-700" title={evaluation ? `Depth ${evaluation.depth}` : ''}>
      {/* 상단 영역 */}
      <div
        className={`${topColor} ${topTransition}`}
        style={{ height: `${topPercent}%` }}
      />
      {/* 하단 영역 */}
      <div
        className={`flex-1 ${bottomColor}`}
      />

      {/* 평가치 텍스트: 유리한 쪽 영역에 고정 */}
      <div className={`absolute inset-x-0 flex items-center justify-center ${
        showOnBottom ? 'bottom-1' : 'top-1'
      }`}>
        <span className={`text-[9px] font-bold tabular-nums ${textColor}`}>
          {isEvaluating && !evaluation ? '...' : formatEval(evaluation)}
        </span>
      </div>
    </div>
  )
}
