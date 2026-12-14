import { beforeEach, describe, expect, it } from 'vitest';
import {
  DEFAULT_MODEL_CANDIDATES,
  buildCandidateModelQueue,
  extractSuggestedModelFromError,
  getActivePreferredModel,
  isModelUnavailableError,
  isTransientOverloadError,
  resetModelSwitcherStateForTest,
  runWithAvailableModel
} from '../firebase/aiIntake';

describe('PWA on-the-fly AI model switcher', () => {
  beforeEach(() => {
    resetModelSwitcherStateForTest();
  });

  it('extracts suggested replacement model from Google 404 deprecation errors', () => {
    const err = new Error(
      'Error fetching from https://firebasevertexai.googleapis.com/v1beta/projects/p/models/gemini-2.5-flash:generateContent: [404 ] This model models/gemini-2.5-flash is no longer available to new users. Please update your code to use models/gemini-3.5-flash-lite for the latest features.'
    );
    expect(isModelUnavailableError(err)).toBe(true);
    expect(extractSuggestedModelFromError(err, 'gemini-2.5-flash')).toBe('gemini-3.5-flash-lite');
  });

  it('dynamically switches to a newly suggested replacement model on 404 and remembers it', async () => {
    const attempts: string[] = [];

    const first = await runWithAvailableModel(['gemini-3.5-flash-lite', 'gemini-4-hydrogen'], async (model) => {
      attempts.push(model);
      if (model === 'gemini-3.5-flash-lite') {
        throw new Error(
          '[404 ] This model models/gemini-3.5-flash-lite is no longer available. Please update your code to use models/gemini-4.2-flash-lite.'
        );
      }
      return `ok:${model}`;
    });

    expect(first.modelUsed).toBe('gemini-4.2-flash-lite');
    expect(first.result).toBe('ok:gemini-4.2-flash-lite');
    expect(attempts).toEqual(['gemini-3.5-flash-lite', 'gemini-4.2-flash-lite']);
    expect(getActivePreferredModel()).toBe('gemini-4.2-flash-lite');

    // Subsequent queue prioritizes the working replacement and skips the retired model
    const nextQueue = buildCandidateModelQueue();
    expect(nextQueue[0]).toBe('gemini-4.2-flash-lite');
    expect(nextQueue).not.toContain('gemini-3.5-flash-lite');
  });

  it('switches on transient 503/429 overload and cools down the overloaded model', async () => {
    let fakeNow = 1_000_000;
    const attempts: string[] = [];

    const outcome = await runWithAvailableModel(
      ['gemini-3.5-flash-lite', 'gemini-4-hydrogen', 'gemini-3.8-flash'],
      async (model) => {
        attempts.push(model);
        if (model === 'gemini-3.5-flash-lite') {
          throw new Error('503 Service Unavailable: model is overloaded due to high demand');
        }
        return `parsed:${model}`;
      },
      { nowMs: () => fakeNow }
    );

    expect(isTransientOverloadError(new Error('429 RESOURCE_EXHAUSTED'))).toBe(true);
    expect(outcome.modelUsed).toBe('gemini-4-hydrogen');
    expect(attempts).toEqual(['gemini-3.5-flash-lite', 'gemini-4-hydrogen']);

    // While in cooldown, the busy model is moved behind healthy candidates
    const queueDuringCooldown = buildCandidateModelQueue([], fakeNow + 10_000);
    expect(queueDuringCooldown[0]).toBe('gemini-4-hydrogen');
    expect(queueDuringCooldown[queueDuringCooldown.length - 1]).toBe('gemini-3.5-flash-lite');
  });

  it('fails fast on App Check 403 errors without switching models', async () => {
    const attempts: string[] = [];

    await expect(
      runWithAvailableModel(['gemini-3.5-flash-lite', 'gemini-4-hydrogen'], async (model) => {
        attempts.push(model);
        throw new Error('403 Firebase App Check token is invalid.');
      })
    ).rejects.toThrow(/App Check/i);

    expect(attempts).toEqual(['gemini-3.5-flash-lite']);
  });

  it('filters deprecated env overrides out of the initial candidate queue', () => {
    const queue = buildCandidateModelQueue(['gemini-2.5-flash', 'gemini-2.0-flash']);
    expect(queue).toEqual([...DEFAULT_MODEL_CANDIDATES]);
  });
});
