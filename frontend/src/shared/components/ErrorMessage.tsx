import { BTN_SECONDARY } from '@/shared/styles/buttonStyles'

interface ErrorMessageProps {
  message: string
  onRetry?: () => void
}

/** 불러오기 실패 안내 + 다시 시도 (판 안에 그대로 놓는다 — 테두리 상자 없음) */
export function ErrorMessage({ message, onRetry }: ErrorMessageProps) {
  return (
    <div role="alert" className="flex flex-col items-center px-6 py-16 text-center">
      <p className="text-[15px] font-bold text-red-600 dark:text-red-400">{message}</p>
      {onRetry && (
        <button type="button" onClick={onRetry} className={`${BTN_SECONDARY} mt-4`}>
          다시 시도
        </button>
      )}
    </div>
  )
}
