/**
 * 코드 입력을 기다리는 가입. 메일 앱에 다녀오거나 새로고침해도 코드 입력 화면이 남게 이 탭에만 둔다.
 * 저장소를 못 쓰면(사생활 보호 모드 등) 새로고침할 때 처음부터 다시 하게 될 뿐 가입은 된다.
 */
export interface PendingSignup {
  signupId: string
  email: string
  /** 코드를 다시 받을 수 있는 시각 (ms) */
  resendAt: number
}

const STORAGE_KEY = 'chessriend-signup'

export function savePendingSignup(signup: PendingSignup): void {
  try {
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(signup))
  } catch {
    // 저장하지 못해도 지금 화면에서는 이어서 가입할 수 있다
  }
}

export function loadPendingSignup(): PendingSignup | null {
  try {
    const saved = JSON.parse(sessionStorage.getItem(STORAGE_KEY) ?? 'null')
    const valid = typeof saved?.signupId === 'string' && typeof saved.email === 'string' && typeof saved.resendAt === 'number'
    return valid ? saved : null
  } catch {
    return null
  }
}

export function clearPendingSignup(): void {
  try {
    sessionStorage.removeItem(STORAGE_KEY)
  } catch {
    // 저장소를 못 쓰면 지울 것도 없다
  }
}
