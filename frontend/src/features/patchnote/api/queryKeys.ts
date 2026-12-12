export const patchNoteKeys = {
  all: ['patchNotes'] as const,
  list: () => [...patchNoteKeys.all, 'list'] as const,
  detail: (version: string) => [...patchNoteKeys.all, 'detail', version] as const,
}
