const BOX = 'break-keep rounded-md px-3 py-2.5 text-[13px] font-semibold'

export function AuthError({ children }: { children: string }) {
  return (
    <p role="alert" className={`${BOX} bg-loss/[0.08] text-loss dark:bg-loss-dark/[0.12] dark:text-loss-dark`}>
      {children}
    </p>
  )
}

export function AuthDone({ children }: { children: string }) {
  return (
    <p role="status" className={`${BOX} bg-win/[0.08] text-win dark:bg-win-dark/[0.12] dark:text-win-dark`}>
      {children}
    </p>
  )
}
