export function LoadingSpinner() {
  return (
    <div className="flex items-center justify-center py-12">
      <div className="h-8 w-8 animate-spin rounded-full border-4 border-stone-200 border-t-brand dark:border-stone-700 dark:border-t-brand-dark" />
    </div>
  )
}
