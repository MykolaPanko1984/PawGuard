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

/**
 * Scales natural upright dimensions while strictly preserving portrait ("book": height > width)
 * vs landscape (horizontal: width > height) orientation.
 */
export function computeOrientedDimensions(
  naturalWidth: number,
  naturalHeight: number,
  maxEdge: number
): { width: number; height: number } {
  const safeW = Math.max(1, naturalWidth);
  const safeH = Math.max(1, naturalHeight);
  const scale = Math.min(1, maxEdge / Math.max(safeW, safeH));
  return {
    width: Math.max(1, Math.round(safeW * scale)),
    height: Math.max(1, Math.round(safeH * scale))
  };
}

/**
 * Decodes an image Blob in its true upright EXIF orientation (`from-image`) WITHOUT passing
 * `resizeWidth`/`resizeHeight` to `createImageBitmap` (which swaps/distorts portrait EXIF photos
 * on several Chrome & WebKit builds).
 */
async function decodeUprightDrawable(blob: Blob): Promise<{
  source: CanvasImageSource;
  width: number;
  height: number;
  cleanup: () => void;
}> {
  if (typeof createImageBitmap === 'function') {
    try {
      const bmp = await createImageBitmap(blob, { imageOrientation: 'from-image' });
      return {
        source: bmp,
        width: bmp.width,
        height: bmp.height,
        cleanup: () => bmp.close()
      };
    } catch {
      try {
        const fallbackBmp = await createImageBitmap(blob);
        return {
          source: fallbackBmp,
          width: fallbackBmp.width,
          height: fallbackBmp.height,
          cleanup: () => fallbackBmp.close()
        };
      } catch {
        // Fall through to HTMLImageElement decoding
      }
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

function drawToBoundedCanvas(
  source: CanvasImageSource,
  sourceWidth: number,
  sourceHeight: number,
  maxEdge: number
): HTMLCanvasElement {
  const { width, height } = computeOrientedDimensions(sourceWidth, sourceHeight, maxEdge);
  const canvas = document.createElement('canvas');
  canvas.width = width;
  canvas.height = height;

  const ctx = canvas.getContext('2d');
  if (!ctx) {
    releaseCanvas(canvas);
    throw new Error('Canvas 2D context unavailable');
  }
  ctx.fillStyle = '#FFFFFF';
  ctx.fillRect(0, 0, width, height);
  ctx.drawImage(source, 0, 0, width, height);
  return canvas;
}

function encodeCanvasWithinBudget(
  baseCanvas: HTMLCanvasElement,
  initialMaxEdge: number,
  targetChars: number,
  hardCeilingChars: number
): string {
  let maxEdge = initialMaxEdge;
  let lastBase64 = '';

  for (let pass = 0; pass < 4; pass++) {
    const workingCanvas = drawToBoundedCanvas(
      baseCanvas,
      baseCanvas.width,
      baseCanvas.height,
      maxEdge
    );
    try {
      for (const quality of [0.82, 0.72, 0.62, 0.5, 0.4]) {
        const dataUrl = workingCanvas.toDataURL('image/jpeg', quality);
        const raw = stripDataUrlPrefix(dataUrl);
        lastBase64 = raw;
        if (raw.length <= targetChars && raw.length <= hardCeilingChars) {
          return raw;
        }
      }
    } finally {
      releaseCanvas(workingCanvas);
    }
    maxEdge = Math.max(240, Math.round(maxEdge * 0.72));
  }

  if (lastBase64.length > hardCeilingChars) {
    throw new Error('Image could not be compressed under Firestore size limit');
  }
  return lastBase64;
}

/**
 * Decodes a photo once in its upright EXIF orientation (`from-image`), draws it into a single
 * bounded upright canvas (preserving vertical portrait vs horizontal landscape), and produces:
 *  - galleryBase64 <= 205,000 chars (under 220,000 firestore.rules cap)
 *  - coverBase64   <=  60,000 chars (well under 220,000 firestore.rules cap & 4x lower egress)
 */
export async function compressPhotoForPawGuard(file: File): Promise<CompressedPhotoPair> {
  const decoded = await decodeUprightDrawable(file);
  let uprightMaster: HTMLCanvasElement | null = null;
  try {
    uprightMaster = drawToBoundedCanvas(decoded.source, decoded.width, decoded.height, 1024);
  } finally {
    // Immediately free the full-resolution camera bitmap before encoding JPEG passes
    decoded.cleanup();
  }

  try {
    const galleryBase64 = encodeCanvasWithinBudget(
      uprightMaster,
      1024,
      TARGET_MEDIA_BASE64_CHARS,
      MAX_MEDIA_BASE64_RULE_CHARS
    );

    const coverBase64 = encodeCanvasWithinBudget(
      uprightMaster,
      480,
      TARGET_COVER_BASE64_CHARS,
      MAX_COVER_BASE64_RULE_CHARS
    );

    return {
      galleryBase64,
      coverBase64,
      mimeType: 'image/jpeg'
    };
  } finally {
    releaseCanvas(uprightMaster);
  }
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
