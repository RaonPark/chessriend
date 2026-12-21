import { Link } from 'react-router-dom'
import { usePatchNotes } from '../api/queries'

/** 꼬리말의 현재 버전(`v1.2.1`) — 누르면 패치 노트. 목록을 못 받았으면 아무것도 그리지 않는다 */
export function CurrentVersionLink() {
  const { data: notes } = usePatchNotes()
  const latest = notes?.[0]?.version
  if (latest == null) return null
  return (
    <Link
      to="/patch-notes"
      className="font-mono underline decoration-stone-300 underline-offset-2 hover:text-stone-700 dark:decoration-stone-600 dark:hover:text-stone-300"
    >
      v{latest}
    </Link>
  )
}
