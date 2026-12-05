import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import { VitePWA } from 'vite-plugin-pwa';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

function readSharedAppVersion(): string {
  const override = process.env.VITE_APP_VERSION?.trim();
  if (override) {
    return override.replace(/^v/, '');
  }
  try {
    const raw = readFileSync(resolve(__dirname, '../version.properties'), 'utf8');
    const major = raw.match(/VERSION_MAJOR\s*=\s*(\d+)/)?.[1];
    const minor = raw.match(/VERSION_MINOR\s*=\s*(\d+)/)?.[1];
    const patch = raw.match(/VERSION_PATCH\s*=\s*(\d+)/)?.[1];
    if (major && minor && patch) {
      return `${major}.${minor}.${patch}`;
    }
  } catch {
    // Fall back to package version if version.properties is unavailable
  }
  return '1.0.0';
}

export default defineConfig({
  define: {
    __APP_VERSION__: JSON.stringify(readSharedAppVersion())
  },
  plugins: [
    react(),
    VitePWA({
      registerType: 'prompt',
      includeAssets: [
        'apple-touch-icon.png',
        'favicon-32.png',
        'icon-192.png',
        'icon-512.png',
        'icon-maskable-512.png'
      ],
      manifest: {
        name: 'PawGuard',
        short_name: 'PawGuard',
        description:
          'Homeless dog & cat rescue companion synced in real time with PawGuard Android.',
        theme_color: '#1E4D3B',
        background_color: '#FBF8F3',
        display: 'standalone',
        orientation: 'portrait-primary',
        scope: '/',
        start_url: '/',
        icons: [
          {
            src: '/icon-192.png',
            sizes: '192x192',
            type: 'image/png',
            purpose: 'any'
          },
          {
            src: '/icon-512.png',
            sizes: '512x512',
            type: 'image/png',
            purpose: 'any'
          },
          {
            src: '/icon-maskable-512.png',
            sizes: '512x512',
            type: 'image/png',
            purpose: 'maskable'
          }
        ]
      },
      workbox: {
        globPatterns: ['**/*.{js,css,html,ico,png,svg,woff2}'],
        navigateFallback: '/index.html',
        // CRITICAL: Never intercept Firebase Auth (/__/auth/handler) or reserved Firebase paths.
        navigateFallbackDenylist: [/^\/__/],
        runtimeCaching: [
          {
            urlPattern: /^https:\/\/([a-z0-9-]+\.)?tile\.openstreetmap\.(org|de)\/.*$/i,
            handler: 'StaleWhileRevalidate',
            options: {
              cacheName: 'pawguard-map-tiles-v2',
              expiration: {
                maxEntries: 250,
                maxAgeSeconds: 60 * 60 * 24 * 7
              },
              cacheableResponse: {
                statuses: [0, 200]
              }
            }
          },
          {
            urlPattern: /^https:\/\/fonts\.(googleapis|gstatic)\.com\/.*/i,
            handler: 'CacheFirst',
            options: {
              cacheName: 'pawguard-google-fonts-v1',
              expiration: {
                maxEntries: 20,
                maxAgeSeconds: 60 * 60 * 24 * 30
              },
              cacheableResponse: {
                statuses: [0, 200]
              }
            }
          }
        ]
      }
    })
  ],
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./src/__tests__/setup.ts'],
    include: ['src/**/*.{test,spec}.{ts,tsx}'],
    exclude: ['e2e/**', 'node_modules/**', 'dist/**']
  }
});
