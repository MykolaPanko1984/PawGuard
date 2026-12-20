import { readFile } from 'node:fs/promises';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const MAX_DIFF_CHARS = 150_000;
const REVIEW_MARKER = '<!-- pawguard-ai-review -->';
const GEMINI_MODEL = process.env.GEMINI_MODEL || 'gemini-3.5-flash-lite';
const API_URL = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(GEMINI_MODEL)}:generateContent`;
const SCRIPT_DIR = path.dirname(fileURLToPath(import.meta.url));
const REVIEW_RULES_PATH = path.resolve(
  SCRIPT_DIR,
  '../agents/pr-reviewer.agent.md'
);

function extractReviewRules(markdown) {
  const withoutFrontmatter = markdown.replace(
    /^---\r?\n[\s\S]*?\r?\n---(?:\r?\n|$)/,
    ''
  );
  const lines = withoutFrontmatter.split(/\r?\n/);
  for (const headingPattern of [
    /^##\s+Pre-PR Local Test Gate\b/i,
    /^##\s+Defect Logging on Review Rejection\b/i
  ]) {
    const sectionStart = lines.findIndex((line) => headingPattern.test(line));
    if (sectionStart !== -1) {
      let sectionEnd = lines.length;
      for (let index = sectionStart + 1; index < lines.length; index += 1) {
        if (/^##\s+/.test(lines[index])) {
          sectionEnd = index;
          break;
        }
      }
      lines.splice(sectionStart, sectionEnd - sectionStart);
    }
  }

  return lines.join('\n').trim();
}

function runGit(args) {
  const result = spawnSync('git', args, {
    encoding: 'utf8',
    maxBuffer: 16 * 1024 * 1024
  });

  if (result.error) {
    throw new Error(`Could not run git: ${result.error.message}`);
  }
  if (result.status !== 0) {
    throw new Error(
      `git ${args.join(' ')} failed: ${(result.stderr || '').trim()}`
    );
  }
  return result.stdout;
}

function isExcludedDiffPath(filePath) {
  const normalizedPath = filePath.replaceAll('\\', '/');
  const baseName = path.posix.basename(normalizedPath).toLowerCase();
  const extension = path.posix.extname(normalizedPath).toLowerCase();

  if (/(^|\/)(build|dist)(\/|$)/i.test(normalizedPath)) return true;
  if (baseName.includes('lock')) return true;

  return new Set([
    '.7z',
    '.aab',
    '.apk',
    '.avif',
    '.class',
    '.gif',
    '.heic',
    '.ico',
    '.jar',
    '.jpeg',
    '.jpg',
    '.mov',
    '.mp3',
    '.mp4',
    '.otf',
    '.pdf',
    '.png',
    '.svg',
    '.tar',
    '.ttf',
    '.wasm',
    '.wav',
    '.webm',
    '.webp',
    '.woff',
    '.woff2',
    '.zip'
  ]).has(extension);
}

function isSecurityPriorityPath(filePath) {
  const normalizedPath = filePath.replaceAll('\\', '/');
  return (
    normalizedPath === 'firestore.rules' ||
    normalizedPath === 'firestore.indexes.json' ||
    normalizedPath === 'firestore.test.js' ||
    normalizedPath === 'storage.rules' ||
    normalizedPath.startsWith('.github/workflows/') ||
    normalizedPath.startsWith('scripts/')
  );
}

function diffForPaths(paths) {
  if (paths.length === 0) return '';
  const pathspecs = paths.map((filePath) => `:(literal)${filePath}`);
  return runGit([
    'diff',
    '--no-ext-diff',
    '--no-textconv',
    '--unified=3',
    'origin/main...HEAD',
    '--',
    ...pathspecs
  ]).trimEnd();
}

function collectDiff() {
  const changedPaths = runGit([
    'diff',
    '--name-only',
    '--diff-filter=ACMRT',
    'origin/main...HEAD'
  ])
    .split(/\r?\n/)
    .filter(Boolean)
    .filter((filePath) => !isExcludedDiffPath(filePath));

  if (changedPaths.length === 0) {
    return { files: [], text: '(No reviewable changed files.)' };
  }

  const priorityPaths = changedPaths.filter(isSecurityPriorityPath);
  const otherPaths = changedPaths.filter((p) => !isSecurityPriorityPath(p));
  const fullDiff = [diffForPaths(priorityPaths), diffForPaths(otherPaths)]
    .filter(Boolean)
    .join('\n');
  const truncated = fullDiff.length > MAX_DIFF_CHARS;
  const text = truncated
    ? `${fullDiff.slice(0, MAX_DIFF_CHARS)}\n\n[Diff truncated at ${MAX_DIFF_CHARS} characters.]`
    : fullDiff || '(No textual diff available for changed files.)';

  return { files: changedPaths, text };
}

function buildReviewPrompt(rules, diff) {
  return [
    'Review the following pull request diff using the repository rules below.',
    'Return exactly four Markdown sections named Summary, Detailed Findings, What\'s Good, and Verdict.',
    'In Detailed Findings, use the exact severity labels from the rules and include file/line evidence where available.',
    'In Verdict, choose exactly APPROVE, COMMENT, or REQUEST CHANGES. Use REQUEST CHANGES only when a 🔴 [BLOCKER] or 🟠 [MAJOR] finding exists.',
    'If the Git Diff section is truncated, do NOT emit a 🔴 [BLOCKER] or 🟠 [MAJOR] solely because a file listed in Changed Files was omitted by truncation; only report concrete defects evidenced in the visible diff.',
    'Do not claim tests were run; CI statuses are reported separately.',
    '',
    '## Review Rules',
    rules,
    '',
    `## Changed Files (${diff.files.length})`,
    diff.files.map((filePath) => `- ${filePath}`).join('\n') || '- None',
    '',
    '## Git Diff',
    diff.text
  ].join('\n');
}

function summarizeApiError(status, rawBody) {
  let apiMessage = '';
  try {
    const parsed = JSON.parse(rawBody);
    apiMessage = parsed?.error?.message || '';
  } catch {
    apiMessage = rawBody;
  }
  const compact = apiMessage.replace(/\s+/g, ' ').trim().slice(0, 300);
  const prefix =
    status === 429
      ? 'Gemini API free-tier quota or rate limit exceeded (HTTP 429)'
      : `Gemini API returned HTTP ${status}`;
  return compact ? `${prefix}: ${compact}` : prefix;
}

async function requestAiReview(prompt, apiKey) {
  let response;
  try {
    response = await fetch(`${API_URL}?key=${encodeURIComponent(apiKey)}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      signal: AbortSignal.timeout(90_000),
      body: JSON.stringify({
        contents: [{ role: 'user', parts: [{ text: prompt }] }],
        generationConfig: { temperature: 0.2, maxOutputTokens: 8192 }
      })
    });
  } catch (error) {
    return {
      skipped: true,
      reason: `Network or timeout error calling Gemini API: ${error.message}`
    };
  }

  if (!response.ok) {
    const rawBody = await response.text().catch(() => '');
    return {
      skipped: true,
      reason: summarizeApiError(response.status, rawBody)
    };
  }

  let result;
  try {
    result = await response.json();
  } catch (error) {
    return {
      skipped: true,
      reason: `Invalid JSON response from Gemini API: ${error.message}`
    };
  }

  const review = result.candidates?.[0]?.content?.parts
    ?.map((part) => part.text)
    .filter(Boolean)
    .join('\n')
    .trim();

  if (!review) {
    return {
      skipped: true,
      reason: 'Gemini API returned no review text.'
    };
  }

  return { skipped: false, review };
}

async function readPullRequestContext() {
  const eventPath = process.env.GITHUB_EVENT_PATH;
  if (!eventPath) {
    throw new Error('GITHUB_EVENT_PATH is required in CI mode.');
  }

  let event;
  try {
    event = JSON.parse(await readFile(eventPath, 'utf8'));
  } catch (error) {
    throw new Error(`Could not read GitHub event payload: ${error.message}`);
  }

  const pullNumber = process.env.PR_NUMBER || event.pull_request?.number;
  const repository = process.env.REPO || process.env.GITHUB_REPOSITORY;
  if (!/^\d+$/.test(String(pullNumber ?? ''))) {
    throw new Error('PR_NUMBER is missing or invalid.');
  }
  if (!/^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(repository || '')) {
    throw new Error('REPO must be in owner/repository format.');
  }
  if (!process.env.GITHUB_TOKEN) {
    throw new Error('GITHUB_TOKEN is required to publish the PR review comment.');
  }

  return {
    pullNumber: String(pullNumber),
    repository,
    webStatus: process.env.WEB_TEST_STATUS || 'unknown',
    cypressStatus: process.env.CYPRESS_TEST_STATUS || 'skipped',
    androidStatus: process.env.ANDROID_TEST_STATUS || 'unknown',
    token: process.env.GITHUB_TOKEN
  };
}

function statusLabel(status) {
  const labels = {
    success: '✅ Passed',
    failure: '❌ Failed',
    cancelled: '⚪ Cancelled',
    skipped: '⏭️ Skipped',
    neutral: '⚪ Neutral'
  };
  return labels[status] || `⚪ ${status}`;
}

function makeComment(review, context) {
  return [
    REVIEW_MARKER,
    '## CI Verification',
    '',
    '| Web Tests | Cypress E2E | Android Tests |',
    '|---|---|---|',
    `| ${statusLabel(context.webStatus)} | ${statusLabel(context.cypressStatus)} | ${statusLabel(context.androidStatus)} |`,
    '',
    '## AI Review',
    '',
    review
  ].join('\n');
}

async function githubRequest(url, token, options = {}) {
  const response = await fetch(url, {
    ...options,
    headers: {
      Accept: 'application/vnd.github+json',
      Authorization: `Bearer ${token}`,
      'X-GitHub-Api-Version': '2022-11-28',
      'User-Agent': 'PawGuard-AI-PR-Review',
      ...(options.body ? { 'Content-Type': 'application/json' } : {}),
      ...options.headers
    }
  });

  if (!response.ok) {
    const details = (await response.text()).slice(0, 2000);
    throw new Error(
      `GitHub API returned ${response.status} for ${new URL(url).pathname}: ${details}`
    );
  }
  return response;
}

async function upsertStickyComment(review, context) {
  const endpoint = `https://api.github.com/repos/${context.repository}/issues/${context.pullNumber}/comments`;
  let pageUrl = `${endpoint}?per_page=100`;
  let existingComment;

  while (pageUrl) {
    const response = await githubRequest(pageUrl, context.token);
    const comments = await response.json();
    existingComment = comments.find((comment) =>
      comment.body?.includes(REVIEW_MARKER)
    );
    if (existingComment) break;

    const nextLink = response.headers
      .get('link')
      ?.split(',')
      .map((part) => part.trim())
      .find((part) => /;\s*rel="next"/.test(part));
    pageUrl = nextLink?.match(/<([^>]+)>/)?.[1] || '';
  }

  const commentBody = makeComment(review, context);
  if (existingComment) {
    await githubRequest(
      `https://api.github.com/repos/${context.repository}/issues/comments/${existingComment.id}`,
      context.token,
      { method: 'PATCH', body: JSON.stringify({ body: commentBody }) }
    );
    console.log(`Updated PawGuard AI review comment on PR #${context.pullNumber}.`);
  } else {
    await githubRequest(endpoint, context.token, {
      method: 'POST',
      body: JSON.stringify({ body: commentBody })
    });
    console.log(`Created PawGuard AI review comment on PR #${context.pullNumber}.`);
  }
}

function hasBlockingVerdict(review) {
  const lines = review.split(/\r?\n/);
  const verdictStart = lines.findIndex((line) =>
    /^\s*(?:#{1,6}\s*)?Verdict\b/i.test(line)
  );
  if (verdictStart === -1) return false;

  let verdictEnd = lines.length;
  for (let index = verdictStart + 1; index < lines.length; index += 1) {
    if (/^\s*#{1,6}\s+/.test(lines[index])) {
      verdictEnd = index;
      break;
    }
  }
  const verdict = lines.slice(verdictStart, verdictEnd).join('\n');
  return (
    /REQUEST\s+CHANGES/i.test(verdict) &&
    /🔴\s*\[BLOCKER\]/i.test(review)
  );
}

async function main() {
  const args = process.argv.slice(2);
  if (args.some((argument) => argument !== '--dry-run')) {
    throw new Error('The only supported argument is --dry-run.');
  }
  const dryRun = args.includes('--dry-run');
  const apiKey = process.env.GEMINI_API_KEY;

  if (!dryRun && !apiKey) {
    console.warn(
      '::warning::GEMINI_API_KEY is not configured; skipping automated AI PR review.'
    );
    return;
  }

  const markdown = await readFile(REVIEW_RULES_PATH, 'utf8');
  const rules = extractReviewRules(markdown);
  if (!rules) {
    throw new Error('No reusable review rules were found in the PR Reviewer agent file.');
  }

  const diff = collectDiff();
  const prompt = buildReviewPrompt(rules, diff);
  console.log(
    `Collected ${diff.files.length} reviewable changed file(s); diff section is capped at ${MAX_DIFF_CHARS} characters.`
  );

  if (dryRun && !apiKey) {
    console.log(
      'GEMINI_API_KEY is unset; displaying the extracted review prompt without calling Gemini or GitHub.'
    );
    console.log(`\n${prompt}`);
    return;
  }

  const result = await requestAiReview(prompt, apiKey);
  if (result.skipped) {
    console.warn(`::warning title=AI PR Review Skipped::${result.reason}`);
    if (!dryRun) {
      const context = await readPullRequestContext();
      const fallbackReview = [
        '### ⚠️ AI Review Skipped',
        '',
        'Automated code review was skipped because the Gemini API was unavailable or reached its free-tier quota limit:',
        `> ${result.reason}`,
        '',
        'Automated test statuses in **CI Verification** above remain the active merge gate.'
      ].join('\n');
      await upsertStickyComment(fallbackReview, context);
    }
    return;
  }

  if (dryRun) {
    console.log('\n--- AI PR Review (dry run) ---\n');
    console.log(result.review);
    return;
  }

  const context = await readPullRequestContext();
  await upsertStickyComment(result.review, context);
  if (hasBlockingVerdict(result.review)) {
    console.error('AI review verdict is REQUEST CHANGES with a 🔴 [BLOCKER] finding.');
    process.exitCode = 1;
  }
}

main().catch((error) => {
  console.error(`AI PR review failed: ${error.message}`);
  process.exitCode = 1;
});