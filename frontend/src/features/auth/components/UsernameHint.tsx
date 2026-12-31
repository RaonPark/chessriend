/** 비밀번호 관리자가 어느 계정의 비밀번호인지 알게 하는 보이지 않는 칸 */
export function UsernameHint({ email }: { email: string }) {
  return <input type="email" name="email" autoComplete="username" value={email} readOnly hidden />
}
