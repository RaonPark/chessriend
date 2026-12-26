import { useSecondsUntil } from '../hooks/useSecondsUntil'
import { AUTH_BTN_PRIMARY, AUTH_BTN_SECONDARY } from './authStyles'

interface ResendButtonProps {
  label: string
  /** 다시 보낼 수 있는 시각 (ms). 그때까지 버튼을 끄고 남은 초를 보여 준다 */
  resendAt: number
  pending: boolean
  onClick: () => void
  /** 이 화면에서 할 수 있는 일이 다시 받기뿐일 때 */
  primary?: boolean
}

export function ResendButton({ label, resendAt, pending, onClick, primary = false }: ResendButtonProps) {
  const seconds = useSecondsUntil(resendAt)
  return (
    <button
      type="button"
      onClick={onClick}
      disabled={pending || seconds > 0}
      className={primary ? AUTH_BTN_PRIMARY : AUTH_BTN_SECONDARY}
    >
      {pending ? '보내는 중...' : label}
      {!pending && seconds > 0 && <span className="tabular-nums">{seconds}초</span>}
    </button>
  )
}
