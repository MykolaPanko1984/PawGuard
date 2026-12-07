import { afterEach, describe, expect, it, vi } from 'vitest';
import { commitBatchWithOfflineSupport } from '../firebase/repository';
import { resolveCatalogSyncState } from '../utils/syncStatus';
import { EN_STRINGS, UK_STRINGS } from '../i18n/strings';

const originalOnLine = Object.getOwnPropertyDescriptor(window.navigator, 'onLine');

function setOnline(value: boolean): void {
  Object.defineProperty(window.navigator, 'onLine', {
    configurable: true,
    value
  });
}

afterEach(() => {
  if (originalOnLine) {
    Object.defineProperty(window.navigator, 'onLine', originalOnLine);
  } else {
    Reflect.deleteProperty(window.navigator, 'onLine');
  }
});

describe('commitBatchWithOfflineSupport', () => {
  it('uses the exact bilingual sync labels required by the catalog header', () => {
    expect(EN_STRINGS.syncOffline).toBe('Offline');
    expect(EN_STRINGS.syncSyncing).toBe('Syncing');
    expect(EN_STRINGS.syncSynced).toBe('Synced');
    expect(UK_STRINGS.syncOffline).toBe('Офлайн');
    expect(UK_STRINGS.syncSyncing).toBe('Синхронізація...');
    expect(UK_STRINGS.syncSynced).toBe('Синхронізовано');
  });

  it('uses offline, cache/pending, and server-backed snapshot precedence', () => {
    expect(resolveCatalogSyncState({ isOnline: false, isFromCache: false, hasPendingWrites: false, accountStatus: 'approved', animalsLoading: false })).toBe('offline');
    expect(resolveCatalogSyncState({ isOnline: false, isFromCache: true, hasPendingWrites: true, accountStatus: 'approved', animalsLoading: false })).toBe('offline');
    expect(resolveCatalogSyncState({ isOnline: true, isFromCache: true, hasPendingWrites: false, accountStatus: 'approved', animalsLoading: false })).toBe('syncing');
    expect(resolveCatalogSyncState({ isOnline: true, isFromCache: false, hasPendingWrites: true, accountStatus: 'approved', animalsLoading: false })).toBe('syncing');
    expect(resolveCatalogSyncState({ isOnline: true, isFromCache: false, hasPendingWrites: false, accountStatus: 'approved', animalsLoading: false })).toBe('synced');
  });

  it('hides catalog sync semantics while loading or for unapproved accounts', () => {
    expect(resolveCatalogSyncState({ isOnline: true, isFromCache: false, hasPendingWrites: false, accountStatus: 'loading', animalsLoading: true })).toBe('hidden');
    expect(resolveCatalogSyncState({ isOnline: true, isFromCache: false, hasPendingWrites: false, accountStatus: 'pending', animalsLoading: false })).toBe('hidden');
    expect(resolveCatalogSyncState({ isOnline: true, isFromCache: false, hasPendingWrites: false, accountStatus: 'blocked', animalsLoading: false })).toBe('hidden');
    expect(resolveCatalogSyncState({ isOnline: true, isFromCache: false, hasPendingWrites: false, accountStatus: 'approved', animalsLoading: true })).toBe('syncing');
  });

  it('surfaces a delayed offline commit rejection to its caller', async () => {
    setOnline(false);
    let rejectCommit: (error: Error) => void = () => {
      throw new Error('Commit promise was not initialized.');
    };
    const commit = new Promise<void>((_resolve, reject) => {
      rejectCommit = reject;
    });
    const onFailure = vi.fn();

    await commitBatchWithOfflineSupport(
      { commit: () => commit },
      { onFailure }
    );
    expect(onFailure).not.toHaveBeenCalled();

    const failure = new Error('Permission denied after reconnect.');
    rejectCommit(failure);
    await new Promise((resolve) => setTimeout(resolve, 0));

    expect(onFailure).toHaveBeenCalledOnce();
    expect(onFailure).toHaveBeenCalledWith(failure);
  });

  it('clears pending state only after the offline commit is acknowledged', async () => {
    setOnline(false);
    let resolveCommit: () => void = () => {
      throw new Error('Commit promise was not initialized.');
    };
    const commit = new Promise<void>((resolve) => {
      resolveCommit = resolve;
    });
    const onAcknowledged = vi.fn();

    await commitBatchWithOfflineSupport(
      { commit: () => commit },
      { onAcknowledged, onFailure: vi.fn() }
    );
    expect(onAcknowledged).not.toHaveBeenCalled();

    resolveCommit();
    await new Promise((resolve) => setTimeout(resolve, 0));

    expect(onAcknowledged).toHaveBeenCalledOnce();
  });
});
