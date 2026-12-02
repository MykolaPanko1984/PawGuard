import imageCompression from 'browser-image-compression';
import {
  MAX_COVER_BASE64_RULE_CHARS,
  MAX_MEDIA_BASE64_RULE_CHARS,
  PendingPhotoDraft,
  TARGET_COVER_BASE64_CHARS,
  TARGET_MEDIA_BASE64_CHARS
} from '../types/models';

export interface CompressedPhotoPair {
  galleryBase64: string;
  coverBase64: string;
  mimeType: 'image/jpeg';
}

function stripDataUrlPrefix(dataUrl: string): string {
  const idx = dataUrl.indexOf(',');
  return idx >= 0 ? dataUrl.slice(idx + 1) : dataUrl;
}

function releaseCanvas(canvas: HTMLCanvasElement): void {
  const ctx = canvas.getContext('2d');
  if (ctx) {
    ctx.clearRect(0, 0, canvas.width, canvas.height);
  }
  // Explicitly shrink canvas backing store to release iOS WebKit GPU memory immediately
  canvas.width = 0;
  canvas.height = 0;
}

async function decodeToDrawable(
  blob: Blob,
  maxDimension: number
): Promise<{
  source: CanvasImageSource;
  width: number;
  height: number;
  cleanup: () => void;
}> {
  if (typeof createImageBitmap === 'function') {
    try {
      const probe = await createImageBitmap(blob);
      const scale = Math.min(1, maxDimension / Math.max(probe.width, probe.height));
      const targetW = Math.max(1, Math.round(probe.width * scale));
      const targetH = Math.max(1, Math.round(probe.height * scale));
      if (scale < 1) {
        probe.close();
        try {
          const resized = await createImageBitmap(blob, {
            resizeWidth: targetW,
            resizeHeight: targetH,
            resizeQuality: 'high'
          });
          return {
            source: resized,
            width: resized.width,
            height: resized.height,
            cleanup: () => resized.close()
          };
        } catch {
          // Fallback to standard decode when Safari lacks resizeWidth option
          const fallbackBmp = await createImageBitmap(blob);
          return {
            source: fallbackBmp,
            width: fallbackBmp.width,
            height: fallbackBmp.height,
            cleanup: () => fallbackBmp.close()
          };
        }
      }
      return {
        source: probe,
        width: probe.width,
        height: probe.height,
        cleanup: () => probe.close()
      };
    } catch {
      // Fall through to HTMLImageElement decoding
    }
  }

  const objectUrl = URL.createObjectURL(blob);
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.onload = () => {
      resolve({
        source: img,
        width: img.naturalWidth || img.width,
        height: img.naturalHeight || img.height,
        cleanup: () => URL.revokeObjectURL(objectUrl)
      });
    };
    img.onerror = () => {
      URL.revokeObjectURL(objectUrl);
      reject(new Error('Failed to decode selected image'));
    };
    img.src = objectUrl;
  });
}

async function encodeWithinBase64Budget(
  sourceBlob: Blob,
  initialMaxEdge: number,
  targetChars: number,
  hardCeilingChars: number
): Promise<string> {
  let maxEdge = initialMaxEdge;
  let lastBase64 = '';

  for (let pass = 0; pass < 4; pass++) {
    const decoded = await decodeToDrawable(sourceBlob, maxEdge);
    const canvas = document.createElement('canvas');
    try {
      const scale = Math.min(1, maxEdge / Math.max(decoded.width, decoded.height));
      canvas.width = Math.max(1, Math.round(decoded.width * scale));
      canvas.height = Math.max(1, Math.round(decoded.height * scale));

      const ctx = canvas.getContext('2d');
      if (!ctx) throw new Error('Canvas 2D context unavailable');
      ctx.fillStyle = '#FFFFFF';
      ctx.fillRect(0, 0, canvas.width, canvas.height);
      ctx.drawImage(decoded.source, 0, 0, canvas.width, canvas.height);

      for (const quality of [0.82, 0.72, 0.62, 0.5, 0.4]) {
        const dataUrl = canvas.toDataURL('image/jpeg', quality);
        const raw = stripDataUrlPrefix(dataUrl);
        lastBase64 = raw;
        if (raw.length <= targetChars && raw.length <= hardCeilingChars) {
          return raw;
        }
      }
    } finally {
      decoded.cleanup();
      releaseCanvas(canvas);
    }
    maxEdge = Math.max(240, Math.round(maxEdge * 0.72));
  }

  if (lastBase64.length > hardCeilingChars) {
    throw new Error('Image could not be compressed under Firestore size limit');
  }
  return lastBase64;
}

/**
 * Progressively downscales 12–48 MP iPhone photos one-by-one before Canvas JPEG encoding
 * to prevent iOS Safari WebKit canvas memory crashes, producing:
 *  - galleryBase64 <= 205,000 chars (under 220,000 firestore.rules cap)
 *  - coverBase64   <=  60,000 chars (well under 180,000 firestore.rules cap & 4x lower egress)
 */
export async function compressPhotoForPawGuard(file: File): Promise<CompressedPhotoPair> {
  let workingBlob: Blob = file;

  // Step 1: Use browser-image-compression progressive downscaling on large files (> 1.5 MB)
  // to safely shrink 12–48 MP iPhone photos before touching Canvas.
  if (file.size > 1_500_000) {
    try {
      workingBlob = await imageCompression(file, {
        maxSizeMB: 0.8,
        maxWidthOrHeight: 1280,
        useWebWorker: false,
        fileType: 'image/jpeg'
      });
    } catch {
      workingBlob = file;
    }
  }

  const galleryBase64 = await encodeWithinBase64Budget(
    workingBlob,
    1024,
    TARGET_MEDIA_BASE64_CHARS,
    MAX_MEDIA_BASE64_RULE_CHARS
  );

  const coverBase64 = await encodeWithinBase64Budget(
    workingBlob,
    480,
    TARGET_COVER_BASE64_CHARS,
    MAX_COVER_BASE64_RULE_CHARS
  );

  return {
    galleryBase64,
    coverBase64,
    mimeType: 'image/jpeg'
  };
}

/**
 * Processes selected files SEQUENTIALLY (never Promise.all) so iOS WebKit only decodes
 * one high-resolution image in memory at a time.
 */
export async function compressPhotoBatchSequentially(
  files: File[],
  maxRemaining: number
): Promise<PendingPhotoDraft[]> {
  const limited = files.slice(0, Math.max(0, maxRemaining));
  const drafts: PendingPhotoDraft[] = [];

  for (let i = 0; i < limited.length; i++) {
    const file = limited[i];
    const pair = await compressPhotoForPawGuard(file);
    const safeName = (file.name || `photo_${Date.now()}_${i}.jpg`)
      .replace(/\.[^.]+$/, '.jpg')
      .slice(0, 140);
    drafts.push({
      id: `media_${Date.now()}_${i}_${Math.random().toString(36).slice(2, 8)}`,
      fileName: safeName,
      mimeType: pair.mimeType,
      galleryBase64: pair.galleryBase64,
      coverBase64: pair.coverBase64
    });
  }

  return drafts;
}
