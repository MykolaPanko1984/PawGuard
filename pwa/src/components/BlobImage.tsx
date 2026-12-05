import React, { useEffect, useState } from 'react';
import { base64ToBlobUrl } from '../utils/ios';

interface BlobImageProps {
  base64: string | null | undefined;
  mimeType?: string;
  alt: string;
  className?: string;
  onDimensions?: (width: number, height: number) => void;
}

/**
 * Decodes Firestore base64 JPEG payloads into a managed Blob URL instead of placing
 * large base64 strings directly inside DOM attributes, lowering Safari memory overhead.
 */
export const BlobImage: React.FC<BlobImageProps> = ({
  base64,
  mimeType = 'image/jpeg',
  alt,
  className,
  onDimensions
}) => {
  const [src, setSrc] = useState<string | null>(null);

  useEffect(() => {
    if (!base64) {
      setSrc(null);
      return;
    }
    let url: string | null = null;
    try {
      url = base64ToBlobUrl(base64, mimeType);
      setSrc(url);
    } catch {
      setSrc(`data:${mimeType};base64,${base64}`);
    }
    return () => {
      if (url && url.startsWith('blob:')) {
        URL.revokeObjectURL(url);
      }
    };
  }, [base64, mimeType]);

  if (!src) return null;

  return (
    <img
      src={src}
      alt={alt}
      loading="lazy"
      decoding="async"
      style={{ imageOrientation: 'from-image' }}
      onLoad={(e) => {
        const w = e.currentTarget.naturalWidth;
        const h = e.currentTarget.naturalHeight;
        if (w > 0 && h > 0) {
          onDimensions?.(w, h);
        }
      }}
      className={className}
    />
  );
};
