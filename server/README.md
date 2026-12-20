# SR WakePact SMS Backend Server

Standalone Node/Express SMS relay for **SR WakePact** supporting **Twilio** and **MSG91**. Keep all SMS credentials strictly in server-side environment secrets (never in client/frontend or APK code).

## Quick Setup (Replit / Cloud Run / Render / Railway)

```bash
cd server
npm install
npm start
```

## Required Environment Variables (Replit Secrets)

Set these in **Replit Secrets** (or your host's environment panel):

### Common
- `SMS_PROVIDER` — `"twilio"` or `"msg91"`
- `DEFAULT_COUNTRY_CODE` — optional, defaults to `"+91"`
- `CORS_ORIGIN` — comma-separated web origins allowed to call the API (e.g., `https://your-app.replit.app`). Native Android APK (`OkHttp`) requests without an `Origin` header are automatically allowed.
- `WAKEPACT_API_KEY` — optional shared Bearer token; if set, clients must send `Authorization: Bearer <WAKEPACT_API_KEY>`.
- `PORT` — optional, defaults to `8080`

### Option A: Twilio (`SMS_PROVIDER=twilio`)
- `TWILIO_ACCOUNT_SID`
- `TWILIO_AUTH_TOKEN`
- `TWILIO_PHONE_NUMBER` (strict E.164 format, e.g., `+15551234567`)

### Option B: MSG91 (`SMS_PROVIDER=msg91`)
- `MSG91_AUTHKEY`
- `MSG91_TEMPLATE_ID`
- `MSG91_SENDER_ID` (optional)

## Endpoints

### `GET /api/sms-health`
Returns:
```json
{ "ok": true, "configured": true }
```
(`GET /health` is also preserved for compatibility with existing health checks.)

### `POST /api/send-sms`
Request JSON:
```json
{
  "to": "+919876543210",
  "message": "Hey Maya, I missed my 7:00 AM alarm (Morning Run).",
  "alarmLabel": "Morning Run",
  "triggeredAt": "2026-12-19T07:03:00Z"
}
```
(`time` is also accepted as an alias for `triggeredAt`.)

Phone validation supports strict E.164 (`+...`) and Indian 10-digit / `91`-prefixed mobile numbers (normalized to `+91XXXXXXXXXX`, requiring starting digit 6–9).

Responses:
- `200` — `{ ok: true, status: "SENT", provider, messageId, providerStatus, to, requestId, triggeredAt }`
- `400` — Invalid/missing `to`, `message`, phone format, or malformed JSON (`requestId` included)
- `401` — Missing/invalid `WAKEPACT_API_KEY` (when configured)
- `403` — Disallowed browser CORS origin
- `429` — Rate limit exceeded (20 requests / 15 min / IP)
- `500` — Missing or unsupported `SMS_PROVIDER` server configuration
- `502` — Upstream SMS provider error (logged with `requestId`, HTTP status, and provider error details)

## Connecting SR WakePact

Open **SR WakePact → Settings → SMS Backend API**, enter your deployed server base URL, tap **Save URL**, and tap **Check Server Health**.
