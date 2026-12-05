import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  compressPhotoForPawGuard,
  computeOrientedDimensions
} from '../utils/imageCompression';

describe('Photo orientation (portrait "book" vs horizontal landscape)', () => {
  const originalCreateImageBitmap = globalThis.createImageBitmap;
  const originalCreateElement = document.createElement.bind(document);

  afterEach(() => {
    vi.restoreAllMocks();
    if (originalCreateImageBitmap) {
      globalThis.createImageBitmap = originalCreateImageBitmap;
    } else {
      // @ts-expect-error cleanup test stub
      delete globalThis.createImageBitmap;
    }
  });

  it('preserves vertical portrait ("book") dimensions and horizontal landscape dimensions when scaling', () => {
    const portrait = computeOrientedDimensions(3000, 4000, 1024);
    expect(portrait).toEqual({ width: 768, height: 1024 });
    expect(portrait.height).toBeGreaterThan(portrait.width);

    const portraitCover = computeOrientedDimensions(3000, 4000, 480);
    expect(portraitCover).toEqual({ width: 360, height: 480 });
    expect(portraitCover.height).toBeGreaterThan(portraitCover.width);

    const landscape = computeOrientedDimensions(4000, 3000, 1024);
    expect(landscape).toEqual({ width: 1024, height: 768 });
    expect(landscape.width).toBeGreaterThan(landscape.height);

    const landscapeCover = computeOrientedDimensions(4000, 3000, 480);
    expect(landscapeCover).toEqual({ width: 480, height: 360 });
    expect(landscapeCover.width).toBeGreaterThan(landscapeCover.height);

    const smallPortrait = computeOrientedDimensions(320, 480, 1024);
    expect(smallPortrait).toEqual({ width: 320, height: 480 });
  });

  it('decodes EXIF from-image without resizeWidth/resizeHeight and keeps portrait ("book") vertical', async () => {
    const closeSpy = vi.fn();
    const createBitmapSpy = vi.fn(
      async (_src: ImageBitmapSource, _options?: ImageBitmapOptions) =>
        ({
          width: 3000,
          height: 4000,
          close: closeSpy
        }) as ImageBitmap
    );
    globalThis.createImageBitmap = createBitmapSpy as unknown as typeof globalThis.createImageBitmap;

    const drawnSizes: Array<{ width: number; height: number }> = [];
    vi.spyOn(document, 'createElement').mockImplementation(((tagName: string) => {
      if (tagName.toLowerCase() === 'canvas') {
        const fakeCanvas = {
          width: 0,
          height: 0,
          getContext: () => ({
            fillStyle: '',
            fillRect: vi.fn(),
            clearRect: vi.fn(),
            drawImage: vi.fn((_src: unknown, _x: number, _y: number, w: number, h: number) => {
              drawnSizes.push({ width: w, height: h });
            })
          }),
          toDataURL: () => 'data:image/jpeg;base64,AAAA'
        } as unknown as HTMLCanvasElement;
        return fakeCanvas;
      }
      return originalCreateElement(tagName);
    }) as typeof document.createElement);

    const file = new File([new Uint8Array([0xff, 0xd8, 0xff])], 'book_photo.jpg', {
      type: 'image/jpeg'
    });
    const result = await compressPhotoForPawGuard(file);

    expect(createBitmapSpy).toHaveBeenCalledTimes(1);
    const optionsArg = createBitmapSpy.mock.calls[0]?.[1];
    expect(optionsArg).toEqual({ imageOrientation: 'from-image' });
    expect(optionsArg).not.toHaveProperty('resizeWidth');
    expect(optionsArg).not.toHaveProperty('resizeHeight');
    expect(closeSpy).toHaveBeenCalledTimes(1);

    // Master (768x1024), gallery (768x1024), and cover (360x480) must all stay vertical
    expect(drawnSizes).toEqual([
      { width: 768, height: 1024 },
      { width: 768, height: 1024 },
      { width: 360, height: 480 }
    ]);
    expect(drawnSizes.every((s) => s.height > s.width)).toBe(true);
    expect(result.galleryBase64).toBe('AAAA');
    expect(result.coverBase64).toBe('AAAA');
  });

  it('keeps horizontal landscape photos strictly horizontal across gallery and cover canvases', async () => {
    const closeSpy = vi.fn();
    const createBitmapSpy = vi.fn(
      async (_src: ImageBitmapSource, _options?: ImageBitmapOptions) =>
        ({
          width: 4000,
          height: 3000,
          close: closeSpy
        }) as ImageBitmap
    );
    globalThis.createImageBitmap = createBitmapSpy as unknown as typeof globalThis.createImageBitmap;

    const drawnSizes: Array<{ width: number; height: number }> = [];
    vi.spyOn(document, 'createElement').mockImplementation(((tagName: string) => {
      if (tagName.toLowerCase() === 'canvas') {
        const fakeCanvas = {
          width: 0,
          height: 0,
          getContext: () => ({
            fillStyle: '',
            fillRect: vi.fn(),
            clearRect: vi.fn(),
            drawImage: vi.fn((_src: unknown, _x: number, _y: number, w: number, h: number) => {
              drawnSizes.push({ width: w, height: h });
            })
          }),
          toDataURL: () => 'data:image/jpeg;base64,BBBB'
        } as unknown as HTMLCanvasElement;
        return fakeCanvas;
      }
      return originalCreateElement(tagName);
    }) as typeof document.createElement);

    const file = new File([new Uint8Array([0xff, 0xd8, 0xff])], 'landscape_photo.jpg', {
      type: 'image/jpeg'
    });
    const result = await compressPhotoForPawGuard(file);

    expect(createBitmapSpy).toHaveBeenCalledTimes(1);
    expect(closeSpy).toHaveBeenCalledTimes(1);
    expect(drawnSizes).toEqual([
      { width: 1024, height: 768 },
      { width: 1024, height: 768 },
      { width: 480, height: 360 }
    ]);
    expect(drawnSizes.every((s) => s.width > s.height)).toBe(true);
    expect(result.galleryBase64).toBe('BBBB');
    expect(result.coverBase64).toBe('BBBB');
  });
});
