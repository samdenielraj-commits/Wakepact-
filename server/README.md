# WakePact SMS Backend Server

Deploy this Node/Express server separately (Cloud Run, Render, Railway, Fly.io, etc.) so your Twilio or MSG91 credentials never ship inside the Android APK.

## Setup

```bash
cd server
npm install
cp .env.example .env
# Edit .env with either Twilio or MSG91 credentials
npm start
```

## Endpoints

### `GET /health`
Returns server status and whether the selected `SMS_PROVIDER` is configured (no secrets exposed).

### `POST /api/send-sms`
Request JSON:
```json
{
  "to": "+919876543210",
  "message": "Hey Maya, I missed my 7:00 AM alarm (Morning Run).",
  "alarmLabel": "Morning Run",
  "time": "7:00 AM"
}
```

Response JSON (success):
```json
{
  "ok": true,
  "status": "SENT",
  "provider": "twilio",
  "messageId": "SMxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx",
  "providerStatus": "queued",
  "to": "+919876543210"
}
```

Response JSON (failure):
```json
{
  "ok": false,
  "status": "FAILED",
  "provider": "msg91",
  "error": "Reason message"
}
```

## Connecting the Android App

Open **WakePact → Settings → SMS Backend API**, enter your deployed base URL (e.g. `https://your-service.run.app`), tap **Save URL**, and tap **Check Server Health**.
