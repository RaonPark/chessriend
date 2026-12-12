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

  let body
  if (isLoading) {
    body = (
      <div className="flex flex-col gap-6 md:flex-row md:items-start">
        <PatchNoteLnbSkeleton />
        <div className="w-full min-w-0 flex-1 rounded-xl border border-amber-200 bg-white dark:border-gray-700 dark:bg-gray-800">
          <LoadingSpinner />
        </div>
      </div>
    )
  } else if (error) {
    body = <ErrorMessage message="패치 노트를 불러오지 못했습니다." onRetry={() => refetch()} />
  } else if (!notes || notes.length === 0) {
    body = (
      <div className="rounded-xl border border-amber-200 bg-white px-8 py-16 text-center text-gray-500 dark:border-gray-700 dark:bg-gray-800 dark:text-gray-400">
        아직 패치 노트가 없습니다.
      </div>
    )
  } else {
    const current = notes.find((n) => n.version === selectedVersion) ?? notes[0]
    const index = notes.indexOf(current)
    body = (
      <div className="flex flex-col gap-6 md:flex-row md:items-start">
        <PatchNoteLnb notes={notes} selectedVersion={current.version} onSelect={select} />
        <div className="min-w-0 flex-1">
          <PatchNoteArticle
            key={current.version}
            note={current}
            isLatest={index === 0}
            older={notes[index + 1]}
            newer={notes[index - 1]}
            onSelect={select}
          />
        </div>
      </div>
    )
  }

  return (
    <div ref={topRef} className="scroll-mt-6 space-y-6">
      <div className="flex items-baseline gap-3">
        <h1 className="flex items-baseline gap-2 text-2xl font-bold text-amber-900 dark:text-amber-100">
          <span aria-hidden className="text-3xl">
            &#9820;
          </span>
          패치 노트
        </h1>
        {latest != null && (
          <span className="text-sm text-gray-500 dark:text-gray-400">
            현재 버전{' '}
            <span className="font-mono font-semibold text-amber-800 dark:text-amber-300">v{latest}</span>
          </span>
        )}
      </div>
      {body}
    </div>
  )
}
