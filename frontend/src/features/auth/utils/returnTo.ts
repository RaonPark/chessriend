/**
 * 로그인하기 전에 가려던 주소. 구글에 다녀오는 동안 이 탭에만 남기고 서버에는 보내지 않는다.
 * 저장소를 못 쓰면(사생활 보호 모드 등) 기억하지 않을 뿐 로그인은 된다.
 */
const STORAGE_KEY = 'chessriend-return-to'

export function saveReturnTo(path: string): void {
  try {
    sessionStorage.setItem(STORAGE_KEY, path)
  } catch {
    // 기억하지 못해도 로그인 뒤 내 게임으로 간다
  }
}

export function peekReturnTo(): string | null {
  try {
    return sessionStorage.getItem(STORAGE_KEY)
  } catch {
    return null
  }
}

export function clearReturnTo(): void {
  try {
    sessionStorage.removeItem(STORAGE_KEY)
  } catch {
    // 저장소를 못 쓰면 지울 것도 없다
  }
}
