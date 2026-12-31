export const authKeys = {
  me: () => ['auth', 'me'] as const,
  account: () => ['auth', 'account'] as const,
}
