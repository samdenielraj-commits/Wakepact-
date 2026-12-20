require('dotenv').config();
const crypto = require('crypto');
const express = require('express');
const cors = require('cors');

const app = express();
app.disable('x-powered-by');

// Attach a unique requestId to every incoming request for tracing
app.use((req, res, next) => {
  const incomingId = typeof req.headers['x-request-id'] === 'string'
    ? req.headers['x-request-id'].trim().slice(0, 64)
    : '';
  req.requestId = incomingId || crypto.randomUUID();
  res.setHeader('X-Request-Id', req.requestId);
  next();
});

// Configure CORS cleanly for web/APK origins without using wildcard CORS with credentials
const allowedOrigins = (process.env.CORS_ORIGIN || '')
  .split(',')
  .map((o) => o.trim().replace(/\/+$/, ''))
  .filter(Boolean);

const corsOptions = {
  origin(origin, callback) {
    // Allow requests without an Origin header (native Android APK / OkHttp / curl / server-to-server)
    if (!origin) return callback(null, true);
    const normalized = origin.trim().replace(/\/+$/, '');
    if (allowedOrigins.includes(normalized)) {
      return callback(null, true);
    }
    const err = new Error(`Origin "${origin}" is not allowed by CORS policy.`);
    err.statusCode = 403;
    return callback(err);
  },
  methods: ['GET', 'POST', 'OPTIONS'],
  allowedHeaders: ['Content-Type', 'Authorization', 'X-API-Key', 'X-Request-Id'],
  maxAge: 600,
};

app.use(cors(corsOptions));
app.options('*', cors(corsOptions));

app.use(express.json({ limit: '16kb' }));

// Handle malformed JSON and CORS rejections with clean JSON errors (no silent catches or stack leaks)
app.use((err, req, res, next) => {
  if (!err) return next();
  const statusCode = err.type === 'entity.parse.failed'
    ? 400
    : (Number(err.statusCode) || 500);
  const message = err.type === 'entity.parse.failed'
    ? 'Invalid JSON request body.'
    : (err.message || 'Request rejected.');
  logEvent('WARN', req.requestId, 'request_rejected', { statusCode, error: message });
  return res.status(statusCode).json({
    ok: false,
    requestId: req.requestId,
    status: 'FAILED',
    error: message,
  });
});

// Lightweight in-memory rate limiter (20 SMS requests per 15 min per IP)
const rateBuckets = new Map();
const RATE_WINDOW_MS = 15 * 60 * 1000;
const RATE_MAX_REQUESTS = 20;

function checkRateLimit(req, res, next) {
  const ip = req.headers['x-forwarded-for']?.toString().split(',')[0].trim() || req.ip || 'unknown';
  const now = Date.now();
  const bucket = rateBuckets.get(ip);
  if (!bucket || now - bucket.windowStart > RATE_WINDOW_MS) {
    rateBuckets.set(ip, { windowStart: now, count: 1 });
    return next();
  }
  if (bucket.count >= RATE_MAX_REQUESTS) {
    logEvent('WARN', req.requestId, 'rate_limited', { statusCode: 429 });
    return res.status(429).json({
      ok: false,
      requestId: req.requestId,
      status: 'FAILED',
      provider: getProvider() || 'unconfigured',
      error: 'Too many SMS requests. Please wait before trying again.',
    });
  }
  bucket.count += 1;
  return next();
}

function logEvent(level, requestId, event, details = {}) {
  const entry = {
    ts: new Date().toISOString(),
    level,
    requestId,
    event,
    ...details,
  };
  const line = JSON.stringify(entry);
  if (level === 'ERROR') {
    console.error(line);
  } else if (level === 'WARN') {
    console.warn(line);
  } else {
    console.log(line);
  }
}

function maskPhone(phone) {
  const s = String(phone || '');
  if (s.length <= 4) return '****';
  return `${'*'.repeat(s.length - 4)}${s.slice(-4)}`;
}

// In-memory 120-second deduplication store for identical SMS requests
const recentSends = new Map();
const DEDUPE_WINDOW_MS = 120 * 1000;

function pruneExpiredDedupeEntries(now) {
  if (recentSends.size < 200) return;
  for (const [key, entry] of recentSends.entries()) {
    if (now - entry.ts >= DEDUPE_WINDOW_MS) {
      recentSends.delete(key);
    }
  }
}

function buildDedupeKey({ e164, message, alarmLabel, triggeredAt }) {
  return crypto
    .createHash('sha256')
    .update(`${e164}|${message}|${alarmLabel}|${triggeredAt}`)
    .digest('hex');
}

function getProvider() {
  return (process.env.SMS_PROVIDER || 'msg91').trim().toLowerCase() || 'msg91';
}

function isProviderConfigured(provider) {
  if (provider === 'twilio') {
    return Boolean(
      (process.env.TWILIO_ACCOUNT_SID || '').trim() &&
        (process.env.TWILIO_AUTH_TOKEN || '').trim() &&
        (process.env.TWILIO_PHONE_NUMBER || '').trim()
    );
  }
  if (provider === 'msg91') {
    return Boolean(
      (process.env.MSG91_AUTHKEY || '').trim() &&
        (process.env.MSG91_TEMPLATE_ID || '').trim()
    );
  }
  return false;
}

function timingSafeEqualsString(expected, actual) {
  const expectedBuf = Buffer.from(expected, 'utf8');
  const actualBuf = Buffer.from(actual, 'utf8');
  if (expectedBuf.length !== actualBuf.length) return false;
  return crypto.timingSafeEqual(expectedBuf, actualBuf);
}

function verifyOptionalApiKey(req, res, next) {
  const expectedKey = (process.env.WAKEPACT_API_KEY || '').trim();
  if (!expectedKey) return next();

  const headerApiKey = typeof req.headers['x-api-key'] === 'string'
    ? req.headers['x-api-key'].trim()
    : '';
  const authHeader = typeof req.headers.authorization === 'string'
    ? req.headers.authorization
    : '';
  const bearerToken = authHeader.toLowerCase().startsWith('bearer ')
    ? authHeader.slice(7).trim()
    : '';

  const providedKey = headerApiKey || bearerToken;
  if (!providedKey || !timingSafeEqualsString(expectedKey, providedKey)) {
    logEvent('WARN', req.requestId, 'unauthorized', {
      statusCode: 401,
      authMethod: headerApiKey ? 'x-api-key' : (bearerToken ? 'bearer' : 'none'),
    });
    return res.status(401).json({
      ok: false,
      requestId: req.requestId,
      status: 'FAILED',
      provider: getProvider(),
      error: 'Unauthorized: provide a valid x-api-key header or Authorization: Bearer token.',
    });
  }
  return next();
}

/**
 * Validates and normalizes phone numbers into strict E.164 format (+[country][subscriber]).
 * Handles:
 * - Standard E.164 numbers (e.g., +15551234567, +919876543210)
 * - Indian 10-digit mobile numbers starting with 6-9 (normalized to +91XXXXXXXXXX)
 * - Indian 12-digit numbers starting with 91[6-9]XXXXXXXXX (normalized to +91XXXXXXXXXX)
 */
function normalizeAndValidatePhone(rawPhone) {
  if (typeof rawPhone !== 'string') return { valid: false, error: 'Phone number must be a string.' };
  const trimmed = rawPhone.trim();
  if (!trimmed) return { valid: false, error: 'Recipient phone number ("to") is required.' };

  // Allow only digits, optional leading '+', spaces, hyphens, and parentheses
  if (!/^\+?[\d\s\-()]+$/.test(trimmed)) {
    return { valid: false, error: 'Phone number contains invalid characters.' };
  }

  const hasPlus = trimmed.startsWith('+');
  const digits = trimmed.replace(/\D/g, '');
  if (digits.length < 7 || digits.length > 15) {
    return { valid: false, error: 'Phone number must contain between 7 and 15 digits.' };
  }

  const defaultCc = (process.env.DEFAULT_COUNTRY_CODE || '+91').replace(/\D/g, '') || '91';

  let e164;
  if (hasPlus) {
    e164 = `+${digits}`;
  } else if (digits.length === 11 && digits.startsWith('0') && /^[6-9]\d{9}$/.test(digits.slice(1)) && defaultCc === '91') {
    e164 = `+91${digits.slice(1)}`;
  } else if (digits.length === 10 && /^[6-9]\d{9}$/.test(digits) && defaultCc === '91') {
    e164 = `+91${digits}`;
  } else if (digits.length === 12 && /^91[6-9]\d{9}$/.test(digits)) {
    e164 = `+${digits}`;
  } else if (digits.length === 10) {
    e164 = `+${defaultCc}${digits}`;
  } else {
    e164 = `+${digits}`;
  }

  // Strict E.164 validation
  if (!/^\+[1-9]\d{6,14}$/.test(e164)) {
    return { valid: false, error: 'Phone number must be a valid E.164 number (e.g., +919876543210).' };
  }

  // Additional Indian mobile sanity check when country code is +91
  if (e164.startsWith('+91')) {
    const localIndian = e164.slice(3);
    if (!/^[6-9]\d{9}$/.test(localIndian)) {
      return {
        valid: false,
        error: 'Indian (+91) mobile numbers must be 10 digits starting with 6, 7, 8, or 9.',
      };
    }
  }

  return {
    valid: true,
    e164,
    msg91Mobile: e164.slice(1), // Digits only, no leading '+' (e.g. 91XXXXXXXXXX)
  };
}

async function sendViaTwilio({ toE164, message }) {
  const sid = (process.env.TWILIO_ACCOUNT_SID || '').trim();
  const token = (process.env.TWILIO_AUTH_TOKEN || '').trim();
  const fromCheck = normalizeAndValidatePhone(process.env.TWILIO_PHONE_NUMBER || '');

  if (!sid || !token || !fromCheck.valid) {
    const err = new Error('Twilio environment variables are missing or invalid (TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, TWILIO_PHONE_NUMBER).');
    err.statusCode = 500;
    err.providerCode = 'CONFIG_INCOMPLETE';
    throw err;
  }

  const twilio = require('twilio');
  const client = twilio(sid, token);
  const result = await client.messages.create({
    body: message,
    from: fromCheck.e164,
    to: toE164,
  });

  return {
    ok: true,
    status: 'SENT',
    provider: 'twilio',
    messageId: result.sid || '',
    providerStatus: result.status || 'queued',
    to: toE164,
  };
}

async function sendViaMsg91({ msg91Mobile, message, alarmLabel, triggeredAt }) {
  const authkey = (process.env.MSG91_AUTHKEY || '').trim();
  const templateId = (process.env.MSG91_TEMPLATE_ID || '').trim();
  const sender = (process.env.MSG91_SENDER_ID || '').trim();

  if (!authkey || !templateId) {
    const err = new Error('MSG91 environment variables are incomplete (MSG91_AUTHKEY, MSG91_TEMPLATE_ID).');
    err.statusCode = 500;
    err.providerCode = 'CONFIG_INCOMPLETE';
    throw err;
  }

  const payload = {
    template_id: templateId,
    short_url: '0',
    recipients: [
      {
        mobiles: msg91Mobile,
        message,
        alarmLabel: alarmLabel || 'Alarm',
        triggeredAt: triggeredAt || '',
        time: triggeredAt || '',
      },
    ],
  };
  if (sender) {
    payload.sender = sender;
  }

  const response = await fetch('https://control.msg91.com/api/v5/flow', {
    method: 'POST',
    headers: {
      accept: 'application/json',
      'content-type': 'application/json',
      authkey,
    },
    body: JSON.stringify(payload),
    signal: AbortSignal.timeout(10000),
  });

  const rawText = await response.text();
  let data = {};
  if (rawText) {
    try {
      data = JSON.parse(rawText);
    } catch (parseErr) {
      const err = new Error(`MSG91 returned non-JSON response (HTTP ${response.status}): ${parseErr.message}`);
      err.statusCode = 502;
      err.providerStatus = response.status;
      throw err;
    }
  }

  const isSuccess = response.ok && String(data.type || '').toLowerCase() !== 'error';
  if (!isSuccess) {
    const msg = data.message || `MSG91 returned HTTP ${response.status}`;
    const err = new Error(msg);
    err.statusCode = 502;
    err.providerStatus = response.status;
    err.providerCode = data.type || 'MSG91_ERROR';
    err.providerDetail = rawText.slice(0, 300);
    throw err;
  }

  return {
    ok: true,
    status: 'SENT',
    provider: 'msg91',
    messageId: data.request_id || data.message || '',
    providerStatus: data.type || 'success',
    to: `+${msg91Mobile}`,
  };
}

// Required health route: returns { ok: true, provider, configured } without exposing secrets
app.get('/api/sms-health', (req, res) => {
  const provider = getProvider();
  const configured = isProviderConfigured(provider);
  logEvent('INFO', req.requestId, 'sms_health_check', {
    statusCode: 200,
    provider,
    configured,
  });
  return res.status(200).json({
    ok: true,
    provider,
    configured,
  });
});

// Existing health route kept intact for backwards compatibility
app.get('/health', (_req, res) => {
  const provider = getProvider();
  return res.status(200).json({
    ok: true,
    service: 'sr-wakepact-sms-server',
    provider: provider || 'unconfigured',
    configured: isProviderConfigured(provider),
  });
});

app.post('/api/send-sms', checkRateLimit, verifyOptionalApiKey, async (req, res) => {
  const provider = getProvider();
  const rawTo = req.body?.to;
  const message = typeof req.body?.message === 'string' ? req.body.message.trim() : '';
  const alarmLabel = typeof req.body?.alarmLabel === 'string'
    ? req.body.alarmLabel.trim().slice(0, 80)
    : 'Alarm';
  const rawTriggeredAt = req.body?.triggeredAt ?? req.body?.time;
  const triggeredAt = typeof rawTriggeredAt === 'string'
    ? rawTriggeredAt.trim().slice(0, 64)
    : '';

  if (!message) {
    logEvent('WARN', req.requestId, 'sms_validation_failed', {
      statusCode: 400,
      reason: 'missing_message',
    });
    return res.status(400).json({
      ok: false,
      requestId: req.requestId,
      status: 'FAILED',
      provider: provider || 'unconfigured',
      error: 'The "message" field is required and must be a non-empty string.',
    });
  }

  if (message.length > 480) {
    logEvent('WARN', req.requestId, 'sms_validation_failed', {
      statusCode: 400,
      reason: 'message_too_long',
      length: message.length,
    });
    return res.status(400).json({
      ok: false,
      requestId: req.requestId,
      status: 'FAILED',
      provider: provider || 'unconfigured',
      error: 'Message must be 480 characters or fewer.',
    });
  }

  const phoneCheck = normalizeAndValidatePhone(rawTo);
  if (!phoneCheck.valid) {
    logEvent('WARN', req.requestId, 'sms_validation_failed', {
      statusCode: 400,
      reason: 'invalid_phone',
      error: phoneCheck.error,
    });
    return res.status(400).json({
      ok: false,
      requestId: req.requestId,
      status: 'FAILED',
      provider: provider || 'unconfigured',
      error: phoneCheck.error,
    });
  }

  if (!isProviderConfigured(provider)) {
    const errMsg = provider === 'twilio' || provider === 'msg91'
      ? `SMS provider "${provider}" is missing required environment secrets on the server.`
      : 'SMS provider is not configured. Set SMS_PROVIDER=twilio or SMS_PROVIDER=msg91 on the server.';
    logEvent('ERROR', req.requestId, 'sms_unconfigured', {
      statusCode: 500,
      provider: provider || 'unconfigured',
    });
    return res.status(500).json({
      ok: false,
      requestId: req.requestId,
      status: 'FAILED',
      provider: provider || 'unconfigured',
      error: errMsg,
    });
  }

  const now = Date.now();
  pruneExpiredDedupeEntries(now);
  const dedupeKey = buildDedupeKey({
    e164: phoneCheck.e164,
    message,
    alarmLabel,
    triggeredAt,
  });
  const existingEntry = recentSends.get(dedupeKey);
  if (existingEntry && (now - existingEntry.ts) < DEDUPE_WINDOW_MS) {
    logEvent('INFO', req.requestId, 'sms_deduplicated', {
      statusCode: 200,
      provider,
      to: maskPhone(phoneCheck.e164),
      alarmLabel,
      messageId: existingEntry.messageId || '',
    });
    return res.status(200).json({
      ok: true,
      requestId: req.requestId,
      status: 'SENT',
      deduplicated: true,
      provider,
      messageId: existingEntry.messageId || '',
      providerStatus: existingEntry.status === 'pending' ? 'in_flight' : 'deduplicated',
      to: phoneCheck.e164,
      triggeredAt: triggeredAt || new Date(existingEntry.ts).toISOString(),
    });
  }

  recentSends.set(dedupeKey, { status: 'pending', ts: now, messageId: '' });

  try {
    const outcome = provider === 'twilio'
      ? await sendViaTwilio({ toE164: phoneCheck.e164, message })
      : await sendViaMsg91({
          msg91Mobile: phoneCheck.msg91Mobile,
          message,
          alarmLabel,
          triggeredAt,
        });

    recentSends.set(dedupeKey, {
      status: 'sent',
      ts: Date.now(),
      messageId: outcome.messageId || '',
    });

    logEvent('INFO', req.requestId, 'sms_sent', {
      statusCode: 200,
      provider: outcome.provider,
      messageId: outcome.messageId,
      providerStatus: outcome.providerStatus,
      to: maskPhone(outcome.to),
      alarmLabel,
    });

    return res.status(200).json({
      ...outcome,
      deduplicated: false,
      requestId: req.requestId,
      triggeredAt: triggeredAt || new Date().toISOString(),
    });
  } catch (err) {
    recentSends.delete(dedupeKey);
    const statusCode = Number(err.statusCode) || 502;
    const errorMessage = err.message || 'SMS provider error.';
    logEvent('ERROR', req.requestId, 'sms_provider_error', {
      statusCode,
      provider,
      providerCode: err.code || err.providerCode || 'UNKNOWN',
      providerStatus: err.status || err.providerStatus || null,
      providerDetail: err.providerDetail || null,
      to: maskPhone(phoneCheck.e164),
      error: errorMessage,
    });

    return res.status(statusCode).json({
      ok: false,
      requestId: req.requestId,
      status: 'FAILED',
      provider,
      error: errorMessage,
    });
  }
});

// Unknown route JSON 404
app.use((req, res) => {
  return res.status(404).json({
    ok: false,
    requestId: req.requestId,
    error: `Route not found: ${req.method} ${req.path}`,
  });
});

if (require.main === module) {
  const port = Number(process.env.PORT) || 8080;
  app.listen(port, () => {
    const provider = getProvider() || 'unconfigured';
    console.log(
      `SR WakePact SMS server listening on :${port} (provider=${provider}, configured=${isProviderConfigured(provider)})`
    );
  });
}

module.exports = { app, normalizeAndValidatePhone, isProviderConfigured };
