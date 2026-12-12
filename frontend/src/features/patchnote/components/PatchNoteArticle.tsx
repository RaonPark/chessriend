import { ErrorMessage } from '@/shared/components/ErrorMessage'
import { LoadingSpinner } from '@/shared/components/LoadingSpinner'
import { usePatchNote } from '../api/queries'
import type { PatchNoteSummary } from '../types/patchNote'
import { formatPatchDate } from '../utils/patchVersion'
import { LatestChip, PatchTypeChip, PatchVersionBadge } from './PatchNoteBadges'
import { PatchNoteInline, PatchNoteMarkdown } from './PatchNoteMarkdown'

interface PatchNoteArticleProps {
  /** 머리(버전·날짜·제목·예고)는 목록에 있던 값으로 바로 그리고, 본문만 따로 받는다 */
  note: PatchNoteSummary
  isLatest: boolean
  older?: PatchNoteSummary
  newer?: PatchNoteSummary
  onSelect: (version: string) => void
}

/** 패치 노트 화면 오른쪽 — 고른 버전의 글 + 이전·다음 버전 */
export function PatchNoteArticle({ note, isLatest, older, newer, onSelect }: PatchNoteArticleProps) {
  const { data, isLoading, error, refetch } = usePatchNote(note.version)

  return (
    <article className="rounded-xl border border-amber-200 bg-white px-5 py-6 shadow-sm sm:px-10 sm:py-8 dark:border-gray-700 dark:bg-gray-800">
      <header className="break-keep">
        <div className="flex flex-wrap items-center gap-2">
          <PatchVersionBadge version={note.version} />
          <PatchTypeChip type={note.type} />
          {isLatest && <LatestChip />}
          <span className="ml-auto text-sm text-gray-400 dark:text-gray-500">{formatPatchDate(note.date)}</span>
        </div>
        <h2 className="mt-3 text-2xl font-bold text-amber-900 dark:text-amber-100">{note.title}</h2>
        <p className="mt-1.5 text-gray-600 dark:text-gray-400">
          <PatchNoteInline text={note.summary} />
        </p>
      </header>

      <div className="mt-8">
        {isLoading ? (
          <LoadingSpinner />
        ) : error ? (
          <ErrorMessage message="패치 노트를 불러오지 못했습니다." onRetry={() => refetch()} />
        ) : (
          data && <PatchNoteMarkdown content={data.content} />
        )}
      </div>

      {(older || newer) && (
        <nav
          aria-label="이전·다음 버전"
          className="mt-12 grid grid-cols-2 gap-3 border-t border-amber-100 pt-5 dark:border-gray-700"
        >
          {older ? <SiblingButton note={older} label="← 이전 버전" onSelect={onSelect} /> : <span />}
          {newer && <SiblingButton note={newer} label="다음 버전 →" alignRight onSelect={onSelect} />}
        </nav>
      )}
    </article>
  )
}

function SiblingButton({
  note,
  label,
  alignRight = false,
  onSelect,
}: {
  note: PatchNoteSummary
  label: string
  alignRight?: boolean
  onSelect: (version: string) => void
}) {
  return (
    <button
      type="button"
      onClick={() => onSelect(note.version)}
      className={`rounded-lg border border-amber-200 px-4 py-3 transition hover:bg-amber-50 dark:border-gray-700 dark:hover:bg-gray-700/60 ${alignRight ? 'text-right' : 'text-left'}`}
    >
      <span className="block text-xs text-gray-400 dark:text-gray-500">{label}</span>
      <span className="mt-0.5 block truncate text-sm font-medium text-amber-900 dark:text-amber-200">
        <span className="font-mono">v{note.version}</span> {note.title}
      </span>
    </button>
  )
}
