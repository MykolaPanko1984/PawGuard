import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { Firestore } from 'firebase/firestore';
import { getStrings } from '../i18n/strings';

const mockLimit = vi.fn((n: number) => ({ __type: 'limit', n }));
const mockOrderBy = vi.fn((field: string, dir?: string) => ({ __type: 'orderBy', field, dir }));
const mockWhere = vi.fn((field: string, op: string, value: unknown) => ({
  __type: 'where',
  field,
  op,
  value
}));
const mockQuery = vi.fn((...args: unknown[]) => ({ __type: 'query', args }));
const mockCollection = vi.fn((_db: unknown, ...segments: string[]) => ({
  __type: 'collection',
  path: segments.join('/')
}));
const mockOnSnapshot = vi.fn((..._args: unknown[]) => () => {});

vi.mock('firebase/firestore', async () => {
  const actual = await vi.importActual<typeof import('firebase/firestore')>('firebase/firestore');
  return {
    ...actual,
    collection: (...args: unknown[]) => mockCollection(args[0], ...(args.slice(1) as string[])),
    query: (...args: unknown[]) => mockQuery(...args),
    where: (f: string, op: string, v: unknown) => mockWhere(f, op, v),
    orderBy: (f: string, dir?: string) => mockOrderBy(f, dir),
    limit: (n: number) => mockLimit(n),
    onSnapshot: (...args: unknown[]) => mockOnSnapshot(...args)
  };
});

import { isQuotaExceededError, observeActivityLogs } from '../firebase/repository';

describe('Firestore quota fallback & read limiting', () => {
  beforeEach(() => {
    mockLimit.mockClear();
    mockOrderBy.mockClear();
    mockWhere.mockClear();
    mockQuery.mockClear();
    mockCollection.mockClear();
    mockOnSnapshot.mockClear();
  });

  it('detects Firestore resource-exhausted codes and quota error messages', () => {
    expect(isQuotaExceededError({ code: 'resource-exhausted', message: 'Quota' })).toBe(true);
    expect(
      isQuotaExceededError(
        new Error('RESOURCE_EXHAUSTED: Quota limit exceeded for Free daily read units')
      )
    ).toBe(true);
    expect(isQuotaExceededError(new Error('Missing or insufficient permissions'))).toBe(false);
    expect(isQuotaExceededError(null)).toBe(false);
  });

  it('caps admin and non-admin activity_logs queries with server-side limit(60)', () => {
    const fakeDb = {} as Firestore;

    observeActivityLogs(fakeDb, 'admin_1', true, vi.fn(), vi.fn());
    expect(mockOrderBy).toHaveBeenCalledWith('createdAt', 'desc');
    expect(mockLimit).toHaveBeenCalledWith(60);

    mockLimit.mockClear();
    mockOrderBy.mockClear();
    mockWhere.mockClear();

    observeActivityLogs(fakeDb, 'vol_1', false, vi.fn(), vi.fn());
    expect(mockWhere).toHaveBeenCalledWith('actorUid', '==', 'vol_1');
    expect(mockLimit).toHaveBeenCalledWith(60);
    expect(mockOrderBy).not.toHaveBeenCalled();
  });

  it('provides localized English and Ukrainian quota banner copy', () => {
    expect(getStrings('en').quotaExceededBanner).toContain('limit');
    expect(getStrings('uk').quotaExceededBanner).toContain('ліміт');
  });
});
