export type CatalogSyncState = 'offline' | 'syncing' | 'synced';

export function resolveCatalogSyncState({
  isOnline,
  isFromCache,
  hasPendingWrites
}: {
  isOnline: boolean;
  isFromCache: boolean;
  hasPendingWrites: boolean;
}): CatalogSyncState {
  if (!isOnline) return 'offline';
  if (hasPendingWrites || isFromCache) return 'syncing';
  return 'synced';
}
