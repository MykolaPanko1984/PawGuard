export type CatalogSyncState = 'offline' | 'syncing' | 'synced' | 'hidden';

export function resolveCatalogSyncState({
  isOnline,
  isFromCache,
  hasPendingWrites,
  accountStatus,
  animalsLoading
}: {
  isOnline: boolean;
  isFromCache: boolean;
  hasPendingWrites: boolean;
  accountStatus: 'loading' | 'pending' | 'approved' | 'blocked';
  animalsLoading: boolean;
}): CatalogSyncState {
  if (accountStatus !== 'approved') return 'hidden';
  if (animalsLoading) return 'syncing';
  if (!isOnline) return 'offline';
  if (hasPendingWrites || isFromCache) return 'syncing';
  return 'synced';
}
