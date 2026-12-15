/**
 * PawGuard Bilingual Volunteer Verification Mailer ($0 Google Apps Script Web App)
 *
 * Sends a one-time localized Ukrainian (uk) or English (en) verification questionnaire
 * from the administrator's Gmail inbox whenever a brand-new `pending` volunteer signs up
 * on PawGuard (Android or Web/iPhone PWA).
 *
 * Security & Anti-Spam Protections (6 Server-Side Gates):
 *   1. Verifies caller's Firebase Auth ID token via Identity Toolkit (`accounts:lookup`).
 *      Recipient email is strictly derived from the verified Firebase token (never request body).
 *   2. Requires `email_verified === true` by default (`REQUIRE_EMAIL_VERIFIED = "true"`) so
 *      bots cannot email-bomb strangers through Email/Password sign-up.
 *   3. Verifies Firestore `/users/{uid}` exists and has `status === "pending"` using the
 *      caller's own Firebase ID token.
 *   4. LockService + Script Properties (`SENT_UIDS`, `SENT_EMAILS`) enforce at most 1 email
 *      ever per UID and per normalized email address.
 *   5. Hard rate caps (`MAX_EMAILS_PER_HOUR = 8`, `MAX_EMAILS_PER_DAY = 25`) plus a
 *      personal Gmail reserve (`MIN_GMAIL_QUOTA_RESERVE = 20`) keep the inbox safe from floods.
 *   6. Sends at most 1 admin burst-alert email per day if any rate limit trips.
 *
 * Required Script Properties (Apps Script -> Project Settings -> Script Properties):
 *   - FIREBASE_WEB_API_KEY   : Your Firebase Web API Key (starts with AIza...)
 *   - FIREBASE_PROJECT_ID    : gen-lang-client-0542576536
 *   - FIRESTORE_DATABASE_ID  : ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e
 *
 * Optional Script Properties (safe built-in defaults shown):
 *   - ADMIN_EMAIL             : punkfranuk@gmail.com
 *   - MAX_EMAILS_PER_HOUR     : 8
 *   - MAX_EMAILS_PER_DAY      : 25
 *   - MIN_GMAIL_QUOTA_RESERVE : 20
 *   - REQUIRE_EMAIL_VERIFIED  : true
 */

var DEFAULT_PROJECT_ID = 'gen-lang-client-0542576536';
var DEFAULT_DATABASE_ID = 'ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e';
var DEFAULT_ADMIN_EMAIL = 'punkfranuk@gmail.com';
var DEFAULT_MAX_PER_HOUR = 8;
var DEFAULT_MAX_PER_DAY = 25;
var DEFAULT_MIN_QUOTA_RESERVE = 20;
var MAX_PAYLOAD_BYTES = 16384;
var MAX_HISTORY_BYTES = 7500;

/**
 * Simple health probe (returns no secrets or user data).
 */
function doGet() {
  return jsonResponse_({
    ok: true,
    service: 'pawguard-verification-mailer'
  });
}

/**
 * Main webhook entry point.
 * Expects HTTPS POST with Content-Type: text/plain;charset=utf-8 and JSON body:
 *   { "idToken": "<Firebase ID token>", "language": "uk" | "en" }
 */
function doPost(e) {
  try {
    if (!e || !e.postData || !e.postData.contents) {
      return jsonResponse_({ ok: false, status: 'invalid_request' });
    }

    var rawBody = String(e.postData.contents);
    if (rawBody.length > MAX_PAYLOAD_BYTES) {
      return jsonResponse_({ ok: false, status: 'payload_too_large' });
    }

    var payload;
    try {
      payload = JSON.parse(rawBody);
    } catch (parseErr) {
      return jsonResponse_({ ok: false, status: 'invalid_json' });
    }

    var idToken = typeof payload.idToken === 'string' ? payload.idToken.trim() : '';
    var requestedLang = normalizeLanguage_(payload.language);
    if (!idToken || idToken.length < 32) {
      return jsonResponse_({ ok: false, status: 'unauthorized' });
    }

    var props = PropertiesService.getScriptProperties();
    var config = readConfig_(props);
    if (!config.firebaseWebApiKey) {
      console.error('PawGuard mailer misconfigured: missing FIREBASE_WEB_API_KEY script property.');
      return jsonResponse_({ ok: false, status: 'server_not_configured' });
    }

    // Gate 1: Verify Firebase Auth ID token server-side
    var verifiedUser = verifyFirebaseIdToken_(config.firebaseWebApiKey, idToken);
    if (!verifiedUser) {
      console.log('Outcome: unauthorized');
      return jsonResponse_({ ok: false, status: 'unauthorized' });
    }

    // Gate 2: Require verified email by default (prevents fake Email/Password email-bombing)
    if (config.requireEmailVerified && !verifiedUser.emailVerified) {
      console.log('Outcome: awaiting_email_verification');
      return jsonResponse_({ ok: true, status: 'awaiting_email_verification' });
    }

    // Gate 3: Confirm Firestore /users/{uid} exists and status == "pending"
    var profileInfo = fetchPendingUserProfile_(
      config.projectId,
      config.databaseId,
      verifiedUser.uid,
      idToken
    );
    if (!profileInfo || profileInfo.status !== 'pending') {
      console.log('Outcome: not_pending');
      return jsonResponse_({ ok: true, status: 'not_pending' });
    }

    var effectiveLanguage = requestedLang || profileInfo.preferredLanguage || 'uk';
    var normalizedEmail = verifiedUser.email.toLowerCase().trim();

    // Gates 4 & 5 run inside a global script lock to prevent race-condition bursts
    var lock = LockService.getScriptLock();
    if (!lock.tryLock(10000)) {
      console.log('Outcome: busy');
      return jsonResponse_({ ok: false, status: 'rate_limited' });
    }

    try {
      // Gate 4: Per-UID & per-email idempotency (max 1 email ever per volunteer)
      var sentUids = readStringList_(props, 'SENT_UIDS');
      var sentEmails = readStringList_(props, 'SENT_EMAILS');
      if (sentUids.indexOf(verifiedUser.uid) !== -1 || sentEmails.indexOf(normalizedEmail) !== -1) {
        console.log('Outcome: already_sent');
        return jsonResponse_({ ok: true, status: 'already_sent' });
      }

      // Gate 5: Hourly cap, daily cap, and personal Gmail quota reserve
      var now = new Date();
      var hourKey = Utilities.formatDate(now, 'UTC', 'yyyy-MM-dd-HH');
      var dayKey = Utilities.formatDate(now, 'UTC', 'yyyy-MM-dd');

      var hourCount = props.getProperty('RATE_HOUR_KEY') === hourKey
        ? parseIntOrDefault_(props.getProperty('RATE_HOUR_COUNT'), 0)
        : 0;
      var dayCount = props.getProperty('RATE_DAY_KEY') === dayKey
        ? parseIntOrDefault_(props.getProperty('RATE_DAY_COUNT'), 0)
        : 0;
      var remainingQuota = MailApp.getRemainingDailyQuota();

      var limitReason = null;
      if (hourCount >= config.maxPerHour) {
        limitReason = 'hourly_cap_reached (' + hourCount + '/' + config.maxPerHour + ')';
      } else if (dayCount >= config.maxPerDay) {
        limitReason = 'daily_cap_reached (' + dayCount + '/' + config.maxPerDay + ')';
      } else if (remainingQuota < config.minQuotaReserve) {
        limitReason = 'gmail_quota_reserve_protected (remaining=' + remainingQuota + ', reserve=' + config.minQuotaReserve + ')';
      }

      if (limitReason) {
        console.warn('Outcome: rate_limited - ' + limitReason);
        sendAdminBurstAlertOncePerDay_(props, config.adminEmail, dayKey, limitReason, remainingQuota);
        return jsonResponse_({ ok: false, status: 'rate_limited' });
      }

      // Gate 6: Build localized email & send via admin Gmail
      var template = buildVerificationEmail_(effectiveLanguage);
      GmailApp.sendEmail(verifiedUser.email, template.subject, template.body, {
        name: 'PawGuard',
        replyTo: config.adminEmail
      });

      // Persist idempotency markers and updated rate counters
      sentUids.push(verifiedUser.uid);
      sentEmails.push(normalizedEmail);
      writeStringList_(props, 'SENT_UIDS', sentUids);
      writeStringList_(props, 'SENT_EMAILS', sentEmails);

      props.setProperties({
        RATE_HOUR_KEY: hourKey,
        RATE_HOUR_COUNT: String(hourCount + 1),
        RATE_DAY_KEY: dayKey,
        RATE_DAY_COUNT: String(dayCount + 1)
      });

      console.log('Outcome: sent (' + effectiveLanguage + ')');
      return jsonResponse_({ ok: true, status: 'sent', language: effectiveLanguage });
    } finally {
      lock.releaseLock();
    }
  } catch (err) {
    console.error('PawGuard mailer unexpected error: ' + (err && err.message ? err.message : String(err)));
    return jsonResponse_({ ok: false, status: 'internal_error' });
  }
}

/**
 * Builds the exact Ukrainian or English verification questionnaire email.
 */
function buildVerificationEmail_(language) {
  if (language === 'en') {
    return {
      subject: 'PawGuard — Volunteer Account Verification',
      body: [
        'Hello!',
        '',
        'Thank you for registering in the PawGuard app. Because the platform contains exact geolocations of stray animals, we grant access to the map only after verifying each participant to keep animals safe.',
        '',
        'So that we can approve your account, please reply to this email with answers to a few quick questions:',
        '',
        '1. Who are you and what city are you from? Please tell us briefly about yourself and your experience helping stray animals.',
        '2. What is your goal for using PawGuard and how do you plan to participate (feeding, sterilization, medical treatment, fostering/curation, etc.)?',
        '3. Can other volunteers, shelters, or animal welfare initiatives recommend you or confirm your activity? If so, please share their contacts.',
        '4. Please include a link to your active social media profile (Facebook, Instagram, or Telegram) so we can verify that the profile is real.',
        '',
        'As soon as we receive your reply, we will review the information and unlock access to the app.',
        '',
        'Best regards,',
        'Mykola',
        'PawGuard Administrator'
      ].join('\n')
    };
  }

  return {
    subject: 'PawGuard — Підтвердження облікового запису волонтера',
    body: [
      'Вітаю!',
      '',
      'Дякуємо за реєстрацію в застосунку PawGuard. Оскільки платформа містить точні геолокації безпритульних тварин, ми надаємо доступ до мапи лише після попередньої перевірки кожного учасника задля безпеки тварин.',
      '',
      'Щоб ми могли схвалити ваш обліковий запис, будь ласка, дайте відповідь на кілька запитань у відповідь на цей лист:',
      '',
      '1. Хто ви та з якого ви міста? Розкажіть коротко про себе та ваш досвід допомоги безпритульним тваринам.',
      '2. Яка ваша мета використання PawGuard і як саме плануєте долучатися (годування, стерилізація, лікування, кураторство тощо)?',
      '3. Чи можуть вас порекомендувати або підтвердити вашу діяльність інші волонтери, притулки чи зоозахисні ініціативи? Якщо так, вкажіть їхні контакти.',
      '4. Залиште, будь ласка, посилання на вашу активну сторінку в соцмережах (Facebook, Instagram або Telegram), щоб ми могли переконатися, що профіль реальний.',
      '',
      'Щойно отримаємо вашу відповідь, ми перевіримо інформацію та відкриємо доступ до застосунку.',
      '',
      'З повагою,',
      'Микола',
      'Адміністратор PawGuard'
    ].join('\n')
  };
}

function verifyFirebaseIdToken_(apiKey, idToken) {
  var url = 'https://identitytoolkit.googleapis.com/v1/accounts:lookup?key=' + encodeURIComponent(apiKey);
  var res = UrlFetchApp.fetch(url, {
    method: 'post',
    contentType: 'application/json',
    payload: JSON.stringify({ idToken: idToken }),
    muteHttpExceptions: true
  });

  if (res.getResponseCode() !== 200) {
    return null;
  }

  var parsed = JSON.parse(res.getContentText());
  var users = parsed && parsed.users;
  if (!users || !users.length) {
    return null;
  }

  var user = users[0];
  if (!user.localId || !user.email) {
    return null;
  }

  return {
    uid: String(user.localId),
    email: String(user.email).trim(),
    emailVerified: Boolean(user.emailVerified)
  };
}

function fetchPendingUserProfile_(projectId, databaseId, uid, idToken) {
  var url =
    'https://firestore.googleapis.com/v1/projects/' +
    encodeURIComponent(projectId) +
    '/databases/' +
    encodeURIComponent(databaseId) +
    '/documents/users/' +
    encodeURIComponent(uid);

  var res = UrlFetchApp.fetch(url, {
    method: 'get',
    headers: {
      Authorization: 'Bearer ' + idToken
    },
    muteHttpExceptions: true
  });

  if (res.getResponseCode() !== 200) {
    return null;
  }

  var doc = JSON.parse(res.getContentText());
  var fields = doc && doc.fields ? doc.fields : {};
  var status = fields.status && fields.status.stringValue ? String(fields.status.stringValue) : '';
  var preferredLang =
    fields.preferredLanguage && fields.preferredLanguage.stringValue
      ? normalizeLanguage_(fields.preferredLanguage.stringValue)
      : '';

  return {
    status: status,
    preferredLanguage: preferredLang
  };
}

function sendAdminBurstAlertOncePerDay_(props, adminEmail, dayKey, reason, remainingQuota) {
  if (!adminEmail) return;
  if (props.getProperty('LAST_ALERT_DAY') === dayKey) {
    return;
  }
  if (remainingQuota < 2) {
    return;
  }
  try {
    GmailApp.sendEmail(
      adminEmail,
      'PawGuard Alert — Verification email rate limit reached',
      [
        'PawGuard automated verification emails were temporarily paused by your anti-spam circuit breaker.',
        '',
        'Reason: ' + reason,
        'Remaining Gmail daily quota: ' + remainingQuota,
        'UTC Date: ' + dayKey,
        '',
        'New volunteers can still sign up as Pending Approval and appear in your PawGuard Admin tab.',
        'You will receive at most one alert like this per day.'
      ].join('\n'),
      { name: 'PawGuard Security Guard' }
    );
    props.setProperty('LAST_ALERT_DAY', dayKey);
  } catch (alertErr) {
    console.warn('Could not send admin burst alert: ' + String(alertErr));
  }
}

function readConfig_(props) {
  var requireVerifiedRaw = props.getProperty('REQUIRE_EMAIL_VERIFIED');
  var requireEmailVerified =
    requireVerifiedRaw === null || requireVerifiedRaw === ''
      ? true
      : String(requireVerifiedRaw).toLowerCase() !== 'false';

  return {
    firebaseWebApiKey: (props.getProperty('FIREBASE_WEB_API_KEY') || '').trim(),
    projectId: (props.getProperty('FIREBASE_PROJECT_ID') || DEFAULT_PROJECT_ID).trim(),
    databaseId: (props.getProperty('FIRESTORE_DATABASE_ID') || DEFAULT_DATABASE_ID).trim(),
    adminEmail: (props.getProperty('ADMIN_EMAIL') || DEFAULT_ADMIN_EMAIL).trim(),
    maxPerHour: parseIntOrDefault_(props.getProperty('MAX_EMAILS_PER_HOUR'), DEFAULT_MAX_PER_HOUR),
    maxPerDay: parseIntOrDefault_(props.getProperty('MAX_EMAILS_PER_DAY'), DEFAULT_MAX_PER_DAY),
    minQuotaReserve: parseIntOrDefault_(
      props.getProperty('MIN_GMAIL_QUOTA_RESERVE'),
      DEFAULT_MIN_QUOTA_RESERVE
    ),
    requireEmailVerified: requireEmailVerified
  };
}

function normalizeLanguage_(value) {
  if (typeof value !== 'string') return '';
  var lower = value.trim().toLowerCase();
  if (lower === 'uk' || lower.indexOf('uk') === 0) return 'uk';
  if (lower === 'en' || lower.indexOf('en') === 0) return 'en';
  return '';
}

function parseIntOrDefault_(raw, fallback) {
  var parsed = parseInt(String(raw || ''), 10);
  return isNaN(parsed) || parsed < 0 ? fallback : parsed;
}

function readStringList_(props, key) {
  var raw = props.getProperty(key);
  if (!raw) return [];
  try {
    var parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch (e) {
    return [];
  }
}

function writeStringList_(props, key, list) {
  var copy = list.slice();
  var serialized = JSON.stringify(copy);
  while (serialized.length > MAX_HISTORY_BYTES && copy.length > 1) {
    copy.shift();
    serialized = JSON.stringify(copy);
  }
  props.setProperty(key, serialized);
}

function jsonResponse_(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}

/**
 * Optional Admin Helper (run manually inside Apps Script IDE):
 * Prints current rate counters and remaining daily Gmail quota to Executions log.
 */
function getMailerStatus() {
  var props = PropertiesService.getScriptProperties();
  var status = {
    hourKey: props.getProperty('RATE_HOUR_KEY'),
    hourCount: props.getProperty('RATE_HOUR_COUNT') || '0',
    dayKey: props.getProperty('RATE_DAY_KEY'),
    dayCount: props.getProperty('RATE_DAY_COUNT') || '0',
    sentUidCount: readStringList_(props, 'SENT_UIDS').length,
    sentEmailCount: readStringList_(props, 'SENT_EMAILS').length,
    remainingGmailDailyQuota: MailApp.getRemainingDailyQuota()
  };
  console.log(JSON.stringify(status, null, 2));
  return status;
}

/**
 * Optional Admin Helper (run manually inside Apps Script IDE):
 * Removes a test email/UID from SENT_EMAILS/SENT_UIDS so you can re-test onboarding.
 */
function resetSentHistoryForTesting(testEmail, testUid) {
  var props = PropertiesService.getScriptProperties();
  if (testEmail) {
    var targetEmail = String(testEmail).toLowerCase().trim();
    var emails = readStringList_(props, 'SENT_EMAILS').filter(function (e) {
      return e !== targetEmail;
    });
    writeStringList_(props, 'SENT_EMAILS', emails);
  }
  if (testUid) {
    var targetUid = String(testUid).trim();
    var uids = readStringList_(props, 'SENT_UIDS').filter(function (u) {
      return u !== targetUid;
    });
    writeStringList_(props, 'SENT_UIDS', uids);
  }
  console.log('Reset completed.');
}
