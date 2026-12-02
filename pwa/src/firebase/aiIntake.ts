import { GoogleAIBackend, Schema, getAI, getGenerativeModel } from 'firebase/ai';
import { getFirebaseBundle, readFirebaseWebEnv } from './config';
import { AnimalSex, AnimalSpecies, AnimalStatus, ParsedVoiceIntake } from '../types/models';

const DEFAULT_PRIMARY_MODEL = 'gemini-2.5-flash';
const DEFAULT_FALLBACK_MODEL = 'gemini-2.5-flash-lite';

export function isWebAiConfigured(): boolean {
  const env = readFirebaseWebEnv();
  return Boolean(env.apiKey && env.projectId && env.appId && env.appCheckSiteKey);
}

export function isTransientOverloadError(err: unknown): boolean {
  const msg = String((err as { message?: string })?.message ?? err ?? '').toLowerCase();
  return (
    msg.includes('high demand') ||
    msg.includes('503') ||
    msg.includes('overloaded') ||
    msg.includes('unavailable') ||
    msg.includes('resource_exhausted') ||
    msg.includes('429')
  );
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
 * Phase 2 multimodal Gemini intake using verified Firebase AI Logic model identifiers
 * (gemini-2.5-flash with automatic gemini-2.5-flash-lite fallback on transient overload).
 * Accepts either a MediaRecorder audio Blob (preferred on iOS Safari) or typed/dictated text.
 */
export async function parseRescueIntakeWithGemini(input: {
  audioBlob?: Blob | null;
  textNote?: string;
}): Promise<ParsedVoiceIntake> {
  const bundle = getFirebaseBundle();
  if (!bundle) {
    throw new Error('Firebase is not configured');
  }

  const primaryModel = (import.meta.env.VITE_GEMINI_MODEL ?? DEFAULT_PRIMARY_MODEL).trim();
  const fallbackModel = (
    import.meta.env.VITE_GEMINI_FALLBACK_MODEL ?? DEFAULT_FALLBACK_MODEL
  ).trim();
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

  const runModel = async (modelName: string) => {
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
  };

  try {
    return await runModel(primaryModel);
  } catch (err) {
    if (isTransientOverloadError(err) && fallbackModel && fallbackModel !== primaryModel) {
      return await runModel(fallbackModel);
    }
    throw err;
  }
}
