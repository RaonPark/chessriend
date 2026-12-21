import { useEffect } from 'react'
import { Icon } from '@/shared/components/Icon'
import { BTN_SECONDARY } from '@/shared/styles/buttonStyles'
import { useBoardStore } from '../stores/boardStore'

// 한 줄에 같은 크기 버튼 4개
const BTN = `${BTN_SECONDARY} h-9 flex-1 !px-0`

export function BoardControls() {
  const currentIndex = useBoardStore((s) => s.currentIndex)
  const mainlineMoves = useBoardStore((s) => s.mainlineMoves)
  const isInVariation = useBoardStore((s) => s.isInVariation)
  const variationIndex = useBoardStore((s) => s.variationIndex)
  const variationMoves = useBoardStore((s) => s.variationMoves)
  const goToStart = useBoardStore((s) => s.goToStart)
  const goPrev = useBoardStore((s) => s.goPrev)
  const goNext = useBoardStore((s) => s.goNext)
  const goToEnd = useBoardStore((s) => s.goToEnd)
  const exitVariation = useBoardStore((s) => s.exitVariation)

  const isStart = isInVariation ? variationIndex < 0 && currentIndex < 0 : currentIndex < 0
  const isEnd = isInVariation
    ? variationIndex >= variationMoves.length - 1
    : currentIndex >= mainlineMoves.length - 1

  // 키보드 네비게이션
  useEffect(() => {
    function handleKeyDown(e: KeyboardEvent) {
      // 다이얼로그(설정·확인 창) 안에서 누른 키는 보드 단축키로 쓰지 않음
      // — Esc가 다이얼로그 대신 변형선을 닫거나, 방향키가 뒤의 수를 넘기는 문제 방지
      if (e.target instanceof Element && e.target.closest('dialog')) return
      if (e.key === 'ArrowLeft') { e.preventDefault(); goPrev() }
      if (e.key === 'ArrowRight') { e.preventDefault(); goNext() }
      if (e.key === 'ArrowUp') { e.preventDefault(); goToStart() }
      if (e.key === 'ArrowDown') { e.preventDefault(); goToEnd() }
      if (e.key === 'Escape' && isInVariation) { e.preventDefault(); exitVariation() }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [goPrev, goNext, goToStart, goToEnd, isInVariation, exitVariation])

  return (
    <div className="shrink-0 border-t border-stone-200 p-2.5 dark:border-stone-800">
      <div className="flex gap-1.5">
        <button type="button" onClick={goToStart} disabled={isStart} className={BTN} aria-label="처음으로" title="처음으로 (↑)">
          <Icon name="chevronsLeft" className="h-[18px] w-[18px]" />
        </button>
        <button type="button" onClick={goPrev} disabled={isStart} className={BTN} aria-label="이전 수" title="이전 수 (←)">
          <Icon name="chevronLeft" className="h-[18px] w-[18px]" />
        </button>
        <button type="button" onClick={goNext} disabled={isEnd} className={BTN} aria-label="다음 수" title="다음 수 (→)">
          <Icon name="chevronRight" className="h-[18px] w-[18px]" />
        </button>
        <button type="button" onClick={goToEnd} disabled={isEnd} className={BTN} aria-label="마지막으로" title="마지막으로 (↓)">
          <Icon name="chevronsRight" className="h-[18px] w-[18px]" />
        </button>
      </div>

      {isInVariation && (
        <button
          type="button"
          onClick={exitVariation}
          className="mt-1.5 flex h-8 w-full items-center justify-center rounded-md border border-indigo-300 text-[12px] font-semibold text-indigo-600 transition hover:bg-indigo-50 dark:border-indigo-700 dark:text-indigo-300 dark:hover:bg-indigo-950/40"
        >
          원래 기보로 복귀 (Esc)
        </button>
      )}
    </div>
  )
}
