/**
 * Shared Appium UiAutomator2 selector and gesture helpers for PawGuard's Jetpack Compose UI.
 *
 * PawGuard enables `Modifier.semantics { testTagsAsResourceId = true }` at the root Surface,
 * exposing every `Modifier.testTag("<tag>")` directly as Android `resource-id="<tag>"`
 * without a `<package>:id/` prefix. Using `UiSelector().resourceId(...)` avoids UiAutomator2's
 * automatic package-prefixing behavior on standard `id=` selectors.
 */

export const TEST_ACCOUNT = {
  email: (process.env.E2E_ANDROID_EMAIL || 'e2e-android@pawguard.test').trim(),
  password: process.env.E2E_ANDROID_PASSWORD || 'PawGuardTest123!'
};

export const ADMIN_ACCOUNT = {
  email: (process.env.E2E_ANDROID_ADMIN_EMAIL || 'e2e-admin@pawguard.test').trim(),
  password: process.env.E2E_ANDROID_ADMIN_PASSWORD || 'PawGuardAdmin123!'
};

export const SEEDED_ANIMALS = {
  maleDog: {
    id: 'appium-seed-dog-male',
    name: 'Rex Appium',
    species: 'DOG',
    sex: 'MALE'
  },
  femaleCat: {
    id: 'appium-seed-cat-female',
    name: 'Luna Appium',
    species: 'CAT',
    sex: 'FEMALE'
  }
};

function escapeUiSelectorString(value: string): string {
  return value.replace(/\\/g, '\\\\').replace(/"/g, '\\"');
}

export function byTestTag(tag: string): string {
  return `android=new UiSelector().resourceId("${escapeUiSelectorString(tag)}")`;
}

export function byTestTagMatches(regexPattern: string): string {
  return `android=new UiSelector().resourceIdMatches("${escapeUiSelectorString(regexPattern)}")`;
}

export function byTextContains(text: string): string {
  return `android=new UiSelector().textContains("${escapeUiSelectorString(text)}")`;
}

export async function waitForTestTag(
  tag: string,
  timeoutMs = 20000
): Promise<ChainablePromiseElement> {
  const el = $(byTestTag(tag));
  await el.waitForDisplayed({
    timeout: timeoutMs,
    timeoutMsg: `Expected Compose element with testTag="${tag}" to be displayed within ${timeoutMs}ms`
  });
  return el;
}

export async function isTestTagDisplayed(tag: string): Promise<boolean> {
  try {
    const el = $(byTestTag(tag));
    return await el.isDisplayed();
  } catch {
    return false;
  }
}

export async function isSelectorDisplayed(selector: string): Promise<boolean> {
  try {
    const el = $(selector);
    return await el.isDisplayed();
  } catch {
    return false;
  }
}

export async function hideKeyboardSafe(): Promise<void> {
  try {
    if (await driver.isKeyboardShown()) {
      await driver.hideKeyboard();
    }
  } catch {
    // Ignore when keyboard is already hidden or not dismissible via IME
  }
}

async function performSwipe(
  startX: number,
  startY: number,
  endX: number,
  endY: number,
  durationMs = 350
): Promise<void> {
  await driver.performActions([
    {
      type: 'pointer',
      id: 'finger1',
      parameters: { pointerType: 'touch' },
      actions: [
        { type: 'pointerMove', duration: 0, x: Math.round(startX), y: Math.round(startY) },
        { type: 'pointerDown', button: 0 },
        { type: 'pause', duration: 60 },
        { type: 'pointerMove', duration: durationMs, x: Math.round(endX), y: Math.round(endY) },
        { type: 'pointerUp', button: 0 }
      ]
    }
  ]);
  await driver.releaseActions();
}

/**
 * Vertically scrolls the current viewport until the element matching `selector` becomes visible.
 */
export async function scrollVerticallyToSelector(
  selector: string,
  direction: 'down' | 'up' = 'down',
  maxSwipes = 8
): Promise<ChainablePromiseElement> {
  const el = $(selector);
  for (let attempt = 0; attempt <= maxSwipes; attempt++) {
    if (await isSelectorDisplayed(selector)) {
      return el;
    }
    if (attempt === maxSwipes) break;
    const { width, height } = await driver.getWindowRect();
    const x = width * 0.5;
    const fromY = direction === 'down' ? height * 0.78 : height * 0.28;
    const toY = direction === 'down' ? height * 0.25 : height * 0.78;
    await performSwipe(x, fromY, x, toY);
  }
  await el.waitForDisplayed({
    timeout: 5000,
    timeoutMsg: `Element matching "${selector}" was not visible after ${maxSwipes} vertical swipes (${direction})`
  });
  return el;
}

/**
 * Vertically scrolls the current viewport until the element with `tag` becomes visible.
 */
export async function scrollVerticallyToTestTag(
  tag: string,
  direction: 'down' | 'up' = 'down',
  maxSwipes = 8
): Promise<ChainablePromiseElement> {
  return scrollVerticallyToSelector(byTestTag(tag), direction, maxSwipes);
}

/**
 * Vertically scrolls inside a specific scrollable container (e.g., Compose `LazyColumn`)
 * until `targetTag` becomes visible. Swipes stay strictly inside the container bounds so
 * sticky headers and bottom navigation bars are never accidentally dragged.
 */
export async function scrollContainerVerticallyToTestTag(
  containerTag: string,
  targetTag: string,
  timeoutMs = 15000,
  maxSwipesPerDirection = 4
): Promise<ChainablePromiseElement> {
  const deadline = Date.now() + timeoutMs;
  const container = await waitForTestTag(containerTag, timeoutMs);
  const target = $(byTestTag(targetTag));

  if (await isTestTagDisplayed(targetTag)) {
    return target;
  }

  // Wait briefly for in-flight Compose recomposition or Firestore snapshot updates before swiping
  const initialWaitMs = Math.min(1500, Math.max(0, deadline - Date.now()));
  if (initialWaitMs > 0) {
    const appearedImmediately = await browser
      .waitUntil(async () => isTestTagDisplayed(targetTag), {
        timeout: initialWaitMs,
        interval: 200
      })
      .catch(() => false);
    if (appearedImmediately) {
      return target;
    }
  }

  const { width: windowWidth, height: windowHeight } = await driver.getWindowRect();

  while (Date.now() < deadline) {
    const loc = await container.getLocation();
    const size = await container.getSize();
    const top = Math.max(loc.y, 0);
    const bottom = Math.min(loc.y + size.height, windowHeight - 1);
    const usableHeight = Math.max(bottom - top, 120);
    const centerX = Math.min(Math.max(loc.x + size.width * 0.5, 1), windowWidth - 1);
    const downStartY = top + usableHeight * 0.78;
    const downEndY = top + usableHeight * 0.22;
    const upStartY = top + usableHeight * 0.22;
    const upEndY = top + usableHeight * 0.78;

    for (let attempt = 0; attempt < maxSwipesPerDirection && Date.now() < deadline; attempt++) {
      await performSwipe(centerX, downStartY, centerX, downEndY);
      if (await isTestTagDisplayed(targetTag)) {
        return target;
      }
    }

    for (let attempt = 0; attempt < maxSwipesPerDirection && Date.now() < deadline; attempt++) {
      await performSwipe(centerX, upStartY, centerX, upEndY);
      if (await isTestTagDisplayed(targetTag)) {
        return target;
      }
    }

    if (Date.now() < deadline) {
      await browser.pause(350);
      if (await isTestTagDisplayed(targetTag)) {
        return target;
      }
    }
  }

  throw new Error(
    `Expected Compose element with testTag="${targetTag}" to be displayed inside "${containerTag}" within ${timeoutMs}ms (including vertical scrolling)`
  );
}

/**
 * Horizontally scrolls a Compose chip strip (anchored by one of `anchorTags` on the same row)
 * until `targetTag` becomes visible.
 */
export async function scrollHorizontallyToTestTag(
  anchorTags: string | string[],
  targetTag: string,
  maxSwipes = 6
): Promise<ChainablePromiseElement> {
  const target = $(byTestTag(targetTag));
  if (await isTestTagDisplayed(targetTag)) {
    return target;
  }

  const candidates = Array.isArray(anchorTags) ? anchorTags : [anchorTags];
  let anchor: ChainablePromiseElement | null = null;
  for (const tag of candidates) {
    if (await isTestTagDisplayed(tag)) {
      anchor = $(byTestTag(tag));
      break;
    }
  }
  if (!anchor) {
    anchor = await waitForTestTag(candidates[0], 10000);
  }

  const loc = await anchor.getLocation();
  const size = await anchor.getSize();
  const { width } = await driver.getWindowRect();
  const rowCenterY = loc.y + size.height / 2;

  for (let attempt = 0; attempt < maxSwipes; attempt++) {
    await performSwipe(width * 0.85, rowCenterY, width * 0.18, rowCenterY, 300);
    if (await isTestTagDisplayed(targetTag)) {
      return target;
    }
  }

  for (let attempt = 0; attempt < maxSwipes; attempt++) {
    await performSwipe(width * 0.18, rowCenterY, width * 0.85, rowCenterY, 300);
    if (await isTestTagDisplayed(targetTag)) {
      return target;
    }
  }

  await target.waitForDisplayed({
    timeout: 5000,
    timeoutMsg: `Chip with testTag="${targetTag}" not visible after horizontal swipes on row of "${candidates.join(', ')}"`
  });
  return target;
}

/**
 * Enters text reliably into a Compose OutlinedTextField on Android Emulator.
 */
export async function typeIntoTestTag(tag: string, value: string): Promise<void> {
  const field = await waitForTestTag(tag);
  await field.click();
  await field.clearValue();
  if (value.length > 0) {
    await field.setValue(value);
  }
  await hideKeyboardSafe();
}
