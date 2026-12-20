import { mkdirSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const repoRoot = path.resolve(__dirname, '..');

const resultsRoot = path.resolve(repoRoot, 'appium-results');
const junitDir = path.join(resultsRoot, 'junit');
const screenshotsDir = path.join(resultsRoot, 'screenshots');
const logsDir = path.join(resultsRoot, 'logs');

mkdirSync(junitDir, { recursive: true });
mkdirSync(screenshotsDir, { recursive: true });
mkdirSync(logsDir, { recursive: true });

const defaultApkPath = path.resolve(
  repoRoot,
  'app/build/outputs/apk/debug/app-debug.apk'
);
const apkPath = process.env.APPIUM_APP_PATH?.trim() || defaultApkPath;
const useExternalAppium =
  (process.env.APPIUM_EXTERNAL_SERVER ?? '').toLowerCase() === 'true';

const specFilter = (process.env.APPIUM_SPEC ?? 'all').trim().toLowerCase();
const specMap: Record<string, string[]> = {
  all: ['./src/specs/**/*.spec.ts'],
  login: ['./src/specs/01-login-and-navigation.spec.ts'],
  create: ['./src/specs/02-create-pet-validation.spec.ts'],
  filters: ['./src/specs/03-list-filters-search-sex-species.spec.ts'],
  teams: ['./src/specs/04-admin-teams-lifecycle.spec.ts']
};

export const config: WebdriverIO.Config = {
  runner: 'local',
  hostname: process.env.APPIUM_HOST || '127.0.0.1',
  port: Number(process.env.APPIUM_PORT || 4723),
  path: '/',

  specs: specMap[specFilter] ?? specMap.all,
  maxInstances: 1,

  capabilities: [
    {
      platformName: 'Android',
      'appium:automationName': 'UiAutomator2',
      'appium:deviceName': process.env.APPIUM_DEVICE_NAME || 'AndroidEmulator',
      'appium:platformVersion': process.env.APPIUM_PLATFORM_VERSION || '13',
      'appium:app': apkPath,
      'appium:appPackage': 'com.aistudio.pawguard.kxtrzm',
      'appium:appActivity': 'com.example.MainActivity',
      'appium:appWaitActivity': '*',
      'appium:autoGrantPermissions': true,
      'appium:noReset': false,
      'appium:newCommandTimeout': 180,
      'appium:adbExecTimeout': 60000,
      'appium:uiautomator2ServerLaunchTimeout': 60000,
      'appium:uiautomator2ServerInstallTimeout': 60000,
      'appium:disableWindowAnimation': true,
      // Ensure classic W3C WebDriver protocol compatibility with Appium UiAutomator2 in WDIO v9
      'wdio:enforceWebDriverClassic': true
    } as WebdriverIO.Capabilities
  ],

  logLevel: (process.env.WDIO_LOG_LEVEL as WebdriverIO.Config['logLevel']) || 'warn',
  bail: 0,
  waitforTimeout: 20000,
  connectionRetryTimeout: 120000,
  connectionRetryCount: 3,

  services: useExternalAppium
    ? []
    : [
        [
          'appium',
          {
            command: 'appium',
            logPath: logsDir,
            args: {
              address: process.env.APPIUM_HOST || '127.0.0.1',
              port: Number(process.env.APPIUM_PORT || 4723),
              relaxedSecurity: false
            }
          }
        ]
      ],

  framework: 'mocha',
  mochaOpts: {
    ui: 'bdd',
    timeout: 180000
  },

  reporters: [
    'spec',
    [
      'junit',
      {
        outputDir: junitDir,
        outputFileFormat: (opts: { cid: string }) =>
          `appium-results-${opts.cid}.xml`
      }
    ]
  ],

  async afterTest(test, _context, { error, passed }) {
    if (!passed || error) {
      const safeName = `${test.parent}_${test.title}`
        .replace(/[^a-zA-Z0-9_-]+/g, '_')
        .slice(0, 120);
      const screenshotPath = path.join(screenshotsDir, `FAIL_${safeName}.png`);
      const xmlPath = path.join(logsDir, `FAIL_${safeName}.xml`);
      try {
        await browser.saveScreenshot(screenshotPath);
      } catch {
        // Ignore screenshot failures if the driver session already terminated
      }
      try {
        const xml = await driver.getPageSource();
        writeFileSync(xmlPath, xml, 'utf8');
        const entries = Array.from(
          xml.matchAll(/(?:resource-id="([^"]+)"|text="([^"]+)")/g),
          (m) => (m[1] ? `id=${m[1]}` : `text="${m[2]}"`)
        ).slice(0, 60);
        console.error(`[afterTest] UI hierarchy summary (${safeName}): ${entries.join(' | ')}`);
      } catch {
        // Ignore page source failures if the driver session already terminated
      }
    }
  }
};
