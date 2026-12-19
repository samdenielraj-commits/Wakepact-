require('dotenv').config();
const crypto = require('crypto');
const express = require('express');
const cors = require('cors');

const app = express();
app.disable('x-powered-by');
app.use(express.json({ limit: '16kb' }));

// Configure CORS allowlist only when CORS_ORIGIN is explicitly provided
const allowedOrigins = (process.env.CORS_ORIGIN || '')
  .split(',')
  .map((o) => o.trim())
  .filter(Boolean);

if (allowedOrigins.length > 0) {
  app.use(
    cors({
      origin(origin, callback) {
        if (!origin || allowedOrigins.includes(origin)) {
          return callback(null, true);
        }
        return callback(new Error('Origin not allowed by CORS'));
      },
      methods: ['GET', 'POST'],
      allowedHeaders: ['Content-Type', 'Authorization'],
    })
  );
}

// Lightweight in-memory rate limiter (20 requests per 15 min per IP)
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
    return res.status(429).json({
      ok: false,
      status: 'FAILED',
      provider: getProvider(),
      error: 'Too many SMS requests. Please wait before trying again.',
    });
  }
  bucket.count += 1;
  return next();
}

function getProvider() {
  return (process.env.SMS_PROVIDER || '').trim().toLowerCase();
}

function isProviderConfigured(provider) {
  if (provider === 'twilio') {
    return Boolean(
      process.env.TWILIO_ACCOUNT_SID &&
        process.env.TWILIO_AUTH_TOKEN &&
        process.env.TWILIO_PHONE_NUMBER
    );
  }
  if (provider === 'msg91') {
    return Boolean(process.env.MSG91_AUTHKEY && process.env.MSG91_TEMPLATE_ID);
  }
  return false;
}

function verifyOptionalApiKey(req, res, next) {
  const expectedKey = (process.env.WAKEPACT_API_KEY || '').trim();
  if (!expectedKey) return next();

  const authHeader = req.headers.authorization || '';
  const token = authHeader.startsWith('Bearer ') ? authHeader.slice(7).trim() : '';
  const expectedBuf = Buffer.from(expectedKey);
  const actualBuf = Buffer.from(token);

  if (expectedBuf.length !== actualBuf.length || !crypto.timingSafeEqual(expectedBuf, actualBuf)) {
    return res.status(401).json({
      ok: false,
      status: 'FAILED',
      provider: getProvider(),
      error: 'Unauthorized: missing or invalid API key.',
    });
  }
  return next();
}

/**
 * Formats a phone number into strict E.164 format (e.g., +15551234567 or +919876543210).
 */
function formatE164(rawPhone) {
  const cleaned = String(rawPhone || '').trim();
  if (!cleaned) return null;
  const hasPlus = cleaned.startsWith('+');
  const digits = cleaned.replace(/\D/g, '');
  if (digits.length < 7 || digits.length > 15) return null;

  if (hasPlus) {
    return `+${digits}`;
  }

  const defaultCc = (process.env.DEFAULT_COUNTRY_CODE || '+91').replace(/\D/g, '');
  if (digits.length === 10 && defaultCc) {
    return `+${defaultCc}${digits}`;
  }
  return `+${digits}`;
}

/**
 * Formats an Indian mobile number for MSG91 Flow API: 91XXXXXXXXXX (12 digits, no '+').
 */
function formatMsg91Mobile(rawPhone) {
  const digits = String(rawPhone || '').replace(/\D/g, '');
  const defaultCc = (process.env.MSG91_DEFAULT_COUNTRY_CODE || '91').replace(/\D/g, '') || '91';

  if (digits.length === 10) {
    return `${defaultCc}${digits}`;
  }
  if (digits.length === 12 && digits.startsWith('91')) {
    return digits;
  }
  if (digits.length >= 11 && digits.length <= 15) {
    return digits;
  }
  return null;
}

async function sendViaTwilio({ to, message }) {
  const sid = process.env.TWILIO_ACCOUNT_SID;
  const token = process.env.TWILIO_AUTH_TOKEN;
  const from = formatE164(process.env.TWILIO_PHONE_NUMBER);

  if (!sid || !token || !from) {
    const err = new Error('Twilio environment variables are incomplete (TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, TWILIO_PHONE_NUMBER).');
    err.statusCode = 503;
    throw err;
  }

  const toE164 = formatE164(to);
  if (!toE164) {
    const err = new Error('Invalid recipient phone number for E.164 format.');
    err.statusCode = 400;
    throw err;
  }

  const twilio = require('twilio');
  const client = twilio(sid, token);
  const result = await client.messages.create({
    body: message,
    from,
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

async function sendViaMsg91({ to, message, alarmLabel, time }) {
  const authkey = process.env.MSG91_AUTHKEY;
  const templateId = process.env.MSG91_TEMPLATE_ID;
  const sender = (process.env.MSG91_SENDER_ID || '').trim();

  if (!authkey || !templateId) {
    const err = new Error('MSG91 environment variables are incomplete (MSG91_AUTHKEY, MSG91_TEMPLATE_ID).');
    err.statusCode = 503;
    throw err;
  }

  const mobile = formatMsg91Mobile(to);
  if (!mobile) {
    const err = new Error('Invalid recipient phone number. Expected 91XXXXXXXXXX or 10-digit mobile number.');
    err.statusCode = 400;
    throw err;
  }

  const payload = {
    template_id: templateId,
    short_url: '0',
    recipients: [
      {
        mobiles: mobile,
        message,
        alarmLabel: alarmLabel || 'Alarm',
        time: time || '',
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

  const data = await response.json().catch(() => ({}));
  const isSuccess = response.ok && String(data.type || '').toLowerCase() !== 'error';

  if (!isSuccess) {
    const msg = data.message || `MSG91 returned HTTP ${response.status}`;
    const err = new Error(msg);
    err.statusCode = 502;
    throw err;
  }

  return {
    ok: true,
    status: 'SENT',
    provider: 'msg91',
    messageId: data.request_id || data.message || '',
    providerStatus: data.type || 'success',
    to: mobile,
  };
}

app.get('/health', (_req, res) => {
  const provider = getProvider();
  return res.json({
    ok: true,
    service: 'wakepact-sms-server',
    provider: provider || 'unconfigured',
    configured: isProviderConfigured(provider),
  });
});

app.post('/api/send-sms', checkRateLimit, verifyOptionalApiKey, async (req, res) => {
  const provider = getProvider();
  const to = typeof req.body?.to === 'string' ? req.body.to.trim() : '';
  const message = typeof req.body?.message === 'string' ? req.body.message.trim() : '';
  const alarmLabel = typeof req.body?.alarmLabel === 'string' ? req.body.alarmLabel.trim().slice(0, 80) : 'Alarm';
  const time = typeof req.body?.time === 'string' ? req.body.time.trim().slice(0, 40) : '';

  if (!to || !message) {
    return res.status(400).json({
      ok: false,
      status: 'FAILED',
      provider: provider || 'unconfigured',
      error: 'Both "to" and "message" fields are required.',
    });
  }

  if (message.length > 480) {
    return res.status(400).json({
      ok: false,
      status: 'FAILED',
      provider: provider || 'unconfigured',
      error: 'Message must be 480 characters or fewer.',
    });
  }

  try {
    if (provider === 'twilio') {
      const outcome = await sendViaTwilio({ to, message });
      return res.status(200).json(outcome);
    }
    if (provider === 'msg91') {
      const outcome = await sendViaMsg91({ to, message, alarmLabel, time });
      return res.status(200).json(outcome);
    }
    return res.status(503).json({
      ok: false,
      status: 'FAILED',
      provider: provider || 'unconfigured',
      error: 'Unsupported SMS_PROVIDER. Set SMS_PROVIDER=twilio or SMS_PROVIDER=msg91 on the server.',
    });
  } catch (err) {
    const statusCode = Number(err.statusCode) || 502;
    return res.status(statusCode).json({
      ok: false,
      status: 'FAILED',
      provider: provider || 'unconfigured',
      error: err.message || 'SMS provider error.',
    });
  }
});

const port = Number(process.env.PORT) || 8080;
app.listen(port, () => {
  const provider = getProvider() || 'unconfigured';
  console.log(`WakePact SMS server listening on :${port} (provider=${provider}, configured=${isProviderConfigured(provider)})`);
});
