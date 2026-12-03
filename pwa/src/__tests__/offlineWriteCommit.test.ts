import { afterEach, describe, expect, it, vi } from 'vitest';
import { commitBatchWithOfflineSupport } from '../firebase/repository';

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
