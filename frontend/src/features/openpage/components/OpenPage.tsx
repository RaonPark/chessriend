import { useState, type ComponentType } from 'react'
import { Link } from 'react-router-dom'
import { BTN_PRIMARY } from '@/shared/styles/buttonStyles'
import { GamesExample } from './GamesExample'
import { ImportExample } from './ImportExample'
import { PuzzleExample } from './PuzzleExample'
import { ReviewExample } from './ReviewExample'
import '../openpage.css'

const FEATURES: { key: string; label: string; Example: ComponentType; /** 좁은 화면에서 내용만큼 길어진다 */ tall?: boolean }[] = [
  { key: 'review', label: '복기', Example: ReviewExample },
  { key: 'games', label: '내 게임', Example: GamesExample },
  { key: 'puzzle', label: '퍼즐', Example: PuzzleExample },
  { key: 'import', label: '가져오기', Example: ImportExample, tall: true },
]

/**
 * 로그인하지 않은 방문자의 첫 화면. 시안 docs/mockups/open-page-ui.html B안.
 * 기능 이름을 누르면 예시 화면이 바뀌고 움직임이 한 번 재생된다. 예시 화면은 그림이라 누를 수 없다
 */
export function OpenPage() {
  // 같은 항목을 다시 눌러도 처음부터 재생되게 누른 횟수를 key에 넣는다
  const [shown, setShown] = useState({ index: 0, plays: 0 })
  const { key, label, Example, tall } = FEATURES[shown.index]

  return (
    <div className="-mx-2 grid items-start gap-7 pt-3 sm:mx-0 lg:grid-cols-[340px_minmax(0,1fr)] lg:grid-rows-[auto_1fr] lg:gap-x-12 lg:gap-y-9 lg:pt-6">
      <div>
        <h1 className="break-keep text-[30px] font-extrabold leading-[1.22] tracking-tight text-stone-900 lg:text-[34px] dark:text-stone-50">
          내 게임이니까
          <br />더 애정을 가질 수 있게
        </h1>
        <p className="mt-4 break-keep text-[16px] leading-7 text-stone-700 dark:text-stone-300">
          Lichess·Chess.com에서 둔 게임을 가져와 분석하고, 수마다 메모를 남깁니다.
        </p>
        <Link to="/login" className={`${BTN_PRIMARY} mt-6 h-12 w-full text-[15px]`}>
          무료로 시작하기
        </Link>
      </div>
      {/* 넓은 화면은 세로 목록, 좁은 화면은 가로 네 칸 */}
      <div role="tablist" aria-label="기능" className="flex gap-1 rounded-md bg-stone-200/70 p-0.5 lg:block lg:space-y-1 lg:bg-transparent lg:p-0 dark:bg-white/[0.06] lg:dark:bg-transparent">
        {FEATURES.map((feature, index) => (
          <button
            key={feature.key}
            type="button"
            role="tab"
            id={`feature-${feature.key}`}
            aria-selected={index === shown.index}
            aria-controls="feature-example"
            onClick={() => setShown({ index, plays: shown.plays + 1 })}
            className={`h-9 flex-1 whitespace-nowrap rounded-[5px] text-[13px] transition-colors lg:block lg:h-auto lg:w-full lg:rounded-md lg:px-3 lg:py-2.5 lg:text-left lg:text-[15px] ${
              index === shown.index
                ? 'bg-white font-bold text-stone-900 shadow-sm lg:bg-board-light/60 lg:text-board-ink lg:shadow-none dark:bg-stone-700 dark:text-white lg:dark:bg-board-dark/25 lg:dark:text-board-light'
                : 'text-stone-600 lg:text-stone-700 lg:hover:bg-stone-200/60 dark:text-stone-300 lg:dark:hover:bg-white/[0.06]'
            }`}
          >
            {feature.label}
          </button>
        ))}
      </div>
      <div role="tabpanel" id="feature-example" aria-labelledby={`feature-${key}`} className="@container min-w-0 lg:col-start-2 lg:row-span-2 lg:row-start-1">
        <div
          role="img"
          aria-label={`${label} 예시 화면`}
          className={`ex-stage pointer-events-none relative select-none rounded-2xl border-[1.5px] border-dashed border-board-dark/70 bg-board-light/25 @[560px]:aspect-[16/10] dark:border-stone-600 dark:bg-white/[0.03] ${tall ? '' : 'aspect-[10/11]'}`}
        >
          <span className="absolute -top-3 left-5 z-10 rounded-full bg-board-light px-2.5 py-0.5 text-[12px] font-bold text-board-ink dark:bg-[#3b2f25] dark:text-board-light">
            예시
          </span>
          <div key={shown.plays} className={`ex-enter inset-0 p-4 ${tall ? '@[560px]:absolute @[560px]:p-6' : 'absolute @[560px]:p-8'}`}>
            <Example />
          </div>
        </div>
      </div>
    </div>
  )
}
