import { useEffect, useRef, useState } from 'react'
import { ErrorMessage } from '@/shared/components/ErrorMessage'
import { LoadingSpinner } from '@/shared/components/LoadingSpinner'
import { usePatchNotes } from '../api/queries'
import { usePatchNoteStore } from '../stores/patchNoteStore'
import { PatchNoteArticle } from './PatchNoteArticle'
import { PatchNoteLnb, PatchNoteLnbSkeleton } from './PatchNoteLnb'

/**
 * 패치 노트 화면(`/patch-notes`). 주소는 하나뿐이고 버전은 화면 안에서 고른다 — 들어오면 최신 버전.
 * 열면 최신 버전을 본 것으로 기록한다(상단 메뉴 N 표시가 사라진다).
 */
export function PatchNotePage() {
  const { data: notes, isLoading, error, refetch } = usePatchNotes()
  const [selectedVersion, setSelectedVersion] = useState<string | null>(null)
  const markSeen = usePatchNoteStore((s) => s.markSeen)
  const topRef = useRef<HTMLDivElement>(null)
  const latest = notes?.[0]?.version

  useEffect(() => {
    if (latest != null) markSeen(latest)
  }, [latest, markSeen])

  function select(version: string) {
    setSelectedVersion(version)
    // 글 끝의 이전·다음 버튼으로 바꿨을 때 새 글을 처음부터 읽도록
    topRef.current?.scrollIntoView({ block: 'start' })
  }

  const title = (
    <div className="mb-4 flex items-baseline gap-3">
      <h1 className="text-[24px] font-extrabold tracking-tight text-stone-900 dark:text-stone-50">패치 노트</h1>
      {latest != null && (
        <span className="text-[14px] text-stone-400 dark:text-stone-500">
          현재 버전{' '}
          <span className="font-mono font-semibold text-stone-500 dark:text-stone-300">v{latest}</span>
        </span>
      )}
    </div>
  )

  if (error) {
    return (
      <div ref={topRef}>
        {title}
        <ErrorMessage message="패치 노트를 불러오지 못했습니다." onRetry={() => refetch()} />
      </div>
    )
  }

  if (!isLoading && (!notes || notes.length === 0)) {
    return (
      <div ref={topRef}>
        {title}
        <div className="rounded-lg bg-white px-8 py-16 text-center text-[14px] font-semibold text-stone-500 ring-1 ring-stone-200 dark:bg-surface-dark dark:text-stone-400 dark:ring-stone-800">
          아직 패치 노트가 없습니다.
        </div>
      </div>
    )
  }

  const current = notes?.find((n) => n.version === selectedVersion) ?? notes?.[0]
  const index = current && notes ? notes.indexOf(current) : -1

  // 왼쪽 메뉴는 제목 줄만큼 내려 글 머리와 맞춘다 (게임 목록과 같은 236px 칸)
  return (
    <div ref={topRef} className="grid scroll-mt-6 gap-7 md:grid-cols-[236px_minmax(0,1fr)]">
      <aside className="self-start md:sticky md:top-6 md:pt-[52px]">
        {notes && current ? (
          <PatchNoteLnb notes={notes} selectedVersion={current.version} onSelect={select} />
        ) : (
          <PatchNoteLnbSkeleton />
        )}
      </aside>
      <div className="min-w-0 max-w-[820px]">
        {title}
        {notes && current ? (
          <PatchNoteArticle
            key={current.version}
            note={current}
            isLatest={index === 0}
            older={notes[index + 1]}
            newer={notes[index - 1]}
            onSelect={select}
          />
        ) : (
          <div className="rounded-lg bg-white py-16 ring-1 ring-stone-200 dark:bg-surface-dark dark:ring-stone-800">
            <LoadingSpinner />
          </div>
        )}
      </div>
    </div>
  )
}
