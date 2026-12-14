import { GoogleAIBackend, Schema, getAI, getGenerativeModel } from 'firebase/ai';
import { getFirebaseBundle, readFirebaseWebEnv } from './config';
import { AnimalSex, AnimalSpecies, AnimalStatus, ParsedVoiceIntake } from '../types/models';

export const DEFAULT_MODEL_CANDIDATES: readonly string[] = [
  'gemini-3.5-flash-lite',
  'gemini-4-hydrogen',
  'gemini-3.8-flash'
];

const PREFERRED_MODEL_STORAGE_KEY = 'pawguard_ai_preferred_model_v1';
const UNAVAILABLE_MODELS_STORAGE_KEY = 'pawguard_ai_unavailable_models_v1';
const TRANSIENT_COOLDOWN_MS = 2 * 60 * 1000;
const DEPRECATED_MODEL_PATTERN = /^gemini-(?:1\.5|2\.0|2\.5)-/i;
const SUGGESTED_MODEL_PATTERN = /\bmodels\/(gemini-[a-z0-9][a-z0-9.-]*)\b/gi;
const PER_MODEL_TIMEOUT_MS = 25_000;

let preferredModelCache: string | null = null;
const unavailableModelsCache = new Set<string>();
const cooldownUntilCache = new Map<string, number>();
let storageHydrated = false;

function hydrateSessionModelState(): void {
  if (storageHydrated) return;
  storageHydrated = true;
  if (typeof window === 'undefined') return;
  try {
    const savedPreferred = window.sessionStorage.getItem(PREFERRED_MODEL_STORAGE_KEY)?.trim();
    if (savedPreferred && !DEPRECATED_MODEL_PATTERN.test(savedPreferred)) {
      preferredModelCache = savedPreferred;
    }
    const rawUnavailable = window.sessionStorage.getItem(UNAVAILABLE_MODELS_STORAGE_KEY);
    if (rawUnavailable) {
      const parsed = JSON.parse(rawUnavailable);
      if (Array.isArray(parsed)) {
        for (const item of parsed) {
          if (typeof item === 'string' && item.trim()) {
            unavailableModelsCache.add(item.trim());
          }
        }
      }
    }
  } catch {
    // Ignore storage access errors in private browsing or test environments.
  }
}

function persistSessionModelState(): void {
  if (typeof window === 'undefined') return;
  try {
    if (preferredModelCache) {
      window.sessionStorage.setItem(PREFERRED_MODEL_STORAGE_KEY, preferredModelCache);
    } else {
      window.sessionStorage.removeItem(PREFERRED_MODEL_STORAGE_KEY);
    }
    window.sessionStorage.setItem(
      UNAVAILABLE_MODELS_STORAGE_KEY,
      JSON.stringify(Array.from(unavailableModelsCache))
    );
  } catch {
    // Ignore storage quota / privacy errors.
  }
}

export function resetModelSwitcherStateForTest(): void {
  preferredModelCache = null;
  unavailableModelsCache.clear();
  cooldownUntilCache.clear();
  storageHydrated = true;
  if (typeof window !== 'undefined') {
    try {
      window.sessionStorage.removeItem(PREFERRED_MODEL_STORAGE_KEY);
      window.sessionStorage.removeItem(UNAVAILABLE_MODELS_STORAGE_KEY);
    } catch {
      // Ignore
    }
  }
}

export function getActivePreferredModel(): string | null {
  hydrateSessionModelState();
  return preferredModelCache;
}

export function isWebAiConfigured(): boolean {
  const env = readFirebaseWebEnv();
  return Boolean(env.apiKey && env.projectId && env.appId && env.appCheckSiteKey);
}

function getErrorMessage(err: unknown): string {
  return String((err as { message?: string })?.message ?? err ?? '');
}

export function isAppCheckOrAuthError(err: unknown): boolean {
  const msg = getErrorMessage(err).toLowerCase();
  return (
    msg.includes('app check') ||
    msg.includes('appcheck') ||
    msg.includes('attestation') ||
    msg.includes('unauthenticated') ||
    msg.includes('permission_denied') ||
    /\b(?:401|403)\b/.test(msg)
  );
}

export function isModelUnavailableError(err: unknown): boolean {
  if (isAppCheckOrAuthError(err)) return false;
  const msg = getErrorMessage(err).toLowerCase();
  return (
    /\b404\b/.test(msg) ||
    msg.includes('no longer available') ||
    msg.includes('not found') ||
    msg.includes('is not supported') ||
    msg.includes('model not found') ||
    msg.includes('does not exist') ||
    msg.includes('deprecated') ||
    msg.includes('retired') ||
    msg.includes('invalid model')
  );
}

export function isTransientOverloadError(err: unknown): boolean {
  if (isAppCheckOrAuthError(err)) return false;
  const msg = getErrorMessage(err).toLowerCase();
  return (
    msg.includes('high demand') ||
    msg.includes('503') ||
    msg.includes('504') ||
    msg.includes('overloaded') ||
    msg.includes('unavailable') ||
    msg.includes('resource_exhausted') ||
    msg.includes('resource exhausted') ||
    msg.includes('429') ||
    msg.includes('rate limit') ||
    msg.includes('quota') ||
    msg.includes('timed out') ||
    msg.includes('deadline exceeded')
  );
}

/**
 * Extracts a replacement Gemini model ID when Google's 404 / retirement message
 * explicitly recommends one (e.g. "Please update your code to use models/gemini-3.5-flash-lite").
 */
export function extractSuggestedModelFromError(err: unknown, failedModel: string): string | null {
  const raw = getErrorMessage(err);
  if (!raw) return null;
  const failedLower = failedModel.trim().toLowerCase();
  let match: RegExpExecArray | null;
  SUGGESTED_MODEL_PATTERN.lastIndex = 0;
  while ((match = SUGGESTED_MODEL_PATTERN.exec(raw)) !== null) {
    const candidate = match[1]?.replace(/[.,;:!?)]+$/, '').trim();
    if (!candidate) continue;
    if (candidate.toLowerCase() === failedLower) continue;
    if (DEPRECATED_MODEL_PATTERN.test(candidate)) continue;
    return candidate;
  }
  return null;
}

export function buildCandidateModelQueue(
  configuredModels: Array<string | undefined> = [],
  nowMs: number = Date.now()
): string[] {
  hydrateSessionModelState();

  const rawList: string[] = [];
  if (preferredModelCache) {
    rawList.push(preferredModelCache);
  }
  for (const item of configuredModels) {
    const clean = (item ?? '').trim();
    if (clean && !DEPRECATED_MODEL_PATTERN.test(clean)) {
      rawList.push(clean);
    }
  }
  for (const fallback of DEFAULT_MODEL_CANDIDATES) {
    rawList.push(fallback);
  }

  const deduped: string[] = [];
  const seen = new Set<string>();
  for (const model of rawList) {
    if (!seen.has(model) && !unavailableModelsCache.has(model)) {
      seen.add(model);
      deduped.push(model);
    }
  }

  // If every known model was previously marked unavailable (e.g., temporary outage), retry defaults cleanly.
  const baseQueue = deduped.length > 0 ? deduped : [...DEFAULT_MODEL_CANDIDATES];

  const healthy: string[] = [];
  const coolingDown: string[] = [];
  for (const model of baseQueue) {
    const until = cooldownUntilCache.get(model) ?? 0;
    if (until > nowMs) {
      coolingDown.push(model);
    } else {
      if (until > 0) cooldownUntilCache.delete(model);
      healthy.push(model);
    }
  }
  return [...healthy, ...coolingDown];
}

function withAttemptTimeout<T>(promise: Promise<T>, timeoutMs: number): Promise<T> {
  if (timeoutMs <= 0) return promise;
  return new Promise<T>((resolve, reject) => {
    const timer = setTimeout(() => {
      reject(new Error(`AI request timed out after ${timeoutMs}ms`));
    }, timeoutMs);
    promise.then(
      (value) => {
        clearTimeout(timer);
        resolve(value);
      },
      (err) => {
        clearTimeout(timer);
        reject(err);
      }
    );
  });
}

/**
 * Automatically switches across available Gemini models on the fly:
 * - On 404 / retired / unsupported model: remembers the model as unavailable, injects any
 *   replacement model suggested by the API error text, and switches immediately.
 * - On 429 / 503 / 504 / timeout overload: cools down the busy model and fails over immediately.
 * - On App Check / Auth (401/403) or non-model errors: surfaces immediately without masking.
 * - Remembers the working model for subsequent requests in the same session.
 */
export async function runWithAvailableModel<T>(
  initialQueue: string[],
  invoke: (modelName: string) => Promise<T>,
  options: { nowMs?: () => number; perAttemptTimeoutMs?: number } = {}
): Promise<{ result: T; modelUsed: string }> {
  const now = options.nowMs ?? (() => Date.now());
  const timeoutMs = options.perAttemptTimeoutMs ?? 0;

  const queue = [...initialQueue];
  const tried = new Set<string>();
  let lastError: unknown = null;

  while (queue.length > 0) {
    const modelName = queue.shift()!;
    if (tried.has(modelName)) continue;
    tried.add(modelName);

    try {
      const attemptTimeout = queue.length > 0 ? timeoutMs : 0;
      const result = await withAttemptTimeout(invoke(modelName), attemptTimeout);
      preferredModelCache = modelName;
      unavailableModelsCache.delete(modelName);
      cooldownUntilCache.delete(modelName);
      persistSessionModelState();
      return { result, modelUsed: modelName };
    } catch (err) {
      lastError = err;

      if (isModelUnavailableError(err)) {
        unavailableModelsCache.add(modelName);
        if (preferredModelCache === modelName) {
          preferredModelCache = null;
        }
        persistSessionModelState();

        const suggested = extractSuggestedModelFromError(err, modelName);
        if (suggested && !tried.has(suggested) && !unavailableModelsCache.has(suggested)) {
          queue.unshift(suggested);
        }
        console.warn(`Gemini model "${modelName}" is unavailable; switching on the fly.`, err);
        continue;
      }

      if (isTransientOverloadError(err)) {
        cooldownUntilCache.set(modelName, now() + TRANSIENT_COOLDOWN_MS);
        console.warn(`Gemini model "${modelName}" is busy/overloaded; switching on the fly.`, err);
        continue;
      }

      // Fatal error (App Check 403, Auth 401, invalid input, etc.) — fail fast.
      throw err;
    }
  }

  throw lastError ?? new Error('No available Gemini models succeeded.');
}

export function getPreferredAudioMimeType(): string {
  if (typeof MediaRecorder === 'undefined') return 'audio/mp4';
  const candidates = ['audio/mp4', 'audio/webm;codecs=opus', 'audio/webm', 'audio/aac'];
  for (const mime of candidates) {
    if (MediaRecorder.isTypeSupported(mime)) return mime;
  }
  return 'audio/mp4';
}

function blobToBase64(blob: Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onloadend = () => {
      const result = String(reader.result ?? '');
      const idx = result.indexOf(',');
      resolve(idx >= 0 ? result.slice(idx + 1) : result);
    };
    reader.onerror = () => reject(new Error('Failed to encode audio recording'));
    reader.readAsDataURL(blob);
  });
}

const VOICE_INTAKE_SCHEMA = Schema.object({
  properties: {
    name: Schema.string(),
    species: Schema.string(),
    age: Schema.string(),
    sex: Schema.string(),
    tagNumber: Schema.string(),
    healthNotes: Schema.string(),
    vaccinations: Schema.array({ items: Schema.string() }),
    urgentAdoption: Schema.boolean(),
    urgentReason: Schema.string(),
    locationLabel: Schema.string(),
    status: Schema.string(),
    shelterName: Schema.string(),
    rawTranscript: Schema.string()
  }
});

const INTAKE_PROMPT =
  'You are an animal rescue assistant for PawGuard (Ukrainian & English). Extract structured animal rescue record fields from the provided voice recording or field note. ' +
  'Allowed species: DOG, CAT, or empty string if unspecified. ' +
  'Allowed sex: MALE, FEMALE, or UNKNOWN. ' +
  'Allowed status: ON_STREET, IN_SHELTER, IN_FOSTER, PLACED, or empty string if unspecified. ' +
  'Always preserve the original language for names, notes, and locationLabel, and put the full transcript in rawTranscript.';

function normalizeParsedIntake(raw: Record<string, unknown>, fallbackText: string): ParsedVoiceIntake {
  const sp = String(raw.species ?? '').toUpperCase();
  const species: AnimalSpecies | null = sp === 'DOG' || sp === 'CAT' ? sp : null;
  const sx = String(raw.sex ?? '').toUpperCase();
  const sex: AnimalSex = sx === 'MALE' || sx === 'FEMALE' ? sx : 'UNKNOWN';
  const st = String(raw.status ?? '').toUpperCase();
  const status: AnimalStatus | null =
    st === 'ON_STREET' || st === 'IN_SHELTER' || st === 'IN_FOSTER' || st === 'PLACED' ? st : null;

  return {
    name: String(raw.name ?? '').trim().slice(0, 80),
    species,
    age: String(raw.age ?? '').trim().slice(0, 40),
    sex,
    tagNumber: String(raw.tagNumber ?? '').trim().slice(0, 60),
    healthNotes: String(raw.healthNotes ?? '').trim().slice(0, 2000),
    vaccinations: Array.isArray(raw.vaccinations)
      ? raw.vaccinations.map((v) => String(v).trim()).filter(Boolean).slice(0, 30)
      : [],
    urgentAdoption: Boolean(raw.urgentAdoption),
    urgentReason: String(raw.urgentReason ?? '').trim().slice(0, 300),
    locationLabel: String(raw.locationLabel ?? '').trim().slice(0, 200),
    status,
    shelterName: String(raw.shelterName ?? '').trim().slice(0, 150),
    rawTranscript: String(raw.rawTranscript ?? fallbackText).trim()
  };
}

/**
 * Multimodal Gemini intake with automatic on-the-fly model switching across
 * supported Firebase AI Logic models (and dynamic replacement discovery on 404).
 */
export async function parseRescueIntakeWithGemini(input: {
  audioBlob?: Blob | null;
  textNote?: string;
}): Promise<ParsedVoiceIntake> {
  const bundle = getFirebaseBundle();
  if (!bundle) {
    throw new Error('Firebase is not configured');
  }

  const ai = getAI(bundle.app, { backend: new GoogleAIBackend() });

  const parts: Array<string | { inlineData: { mimeType: string; data: string } }> = [INTAKE_PROMPT];
  const cleanText = (input.textNote ?? '').trim();
  if (cleanText) {
    parts.push(`Field note: ${cleanText}`);
  }
  if (input.audioBlob && input.audioBlob.size > 0) {
    const base64Audio = await blobToBase64(input.audioBlob);
    parts.push({
      inlineData: {
        mimeType: input.audioBlob.type || 'audio/mp4',
        data: base64Audio
      }
    });
  }

  const candidates = buildCandidateModelQueue([
    import.meta.env.VITE_GEMINI_MODEL,
    import.meta.env.VITE_GEMINI_FALLBACK_MODEL
  ]);

  const { result } = await runWithAvailableModel(
    candidates,
    async (modelName) => {
      const model = getGenerativeModel(ai, {
        model: modelName,
        generationConfig: {
          responseMimeType: 'application/json',
          responseSchema: VOICE_INTAKE_SCHEMA
        }
      });
      const res = await model.generateContent(parts);
      const jsonText = res.response.text();
      return normalizeParsedIntake(JSON.parse(jsonText) as Record<string, unknown>, cleanText);
    },
    { perAttemptTimeoutMs: PER_MODEL_TIMEOUT_MS }
  );

  return result;
}
