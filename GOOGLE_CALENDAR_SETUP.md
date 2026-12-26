# Google Calendar API & OAuth Setup Guide

INVI uses the official **Google Identity Services Authorization API** (`Identity.getAuthorizationClient`) and the **Google Calendar API v3 REST endpoints** (`events.insert`, `events.list`, `events.get`, `calendarList.list`).

Because Google requires project-specific OAuth registration tied to your app's **package name** and **signing SHA-1 fingerprint**, Google Calendar access will **not** work until you complete the steps below in Google Cloud Console.

> **Important:** No credentials, client secrets, or tokens are hardcoded or committed to this repository.

---

## 1. Create a Google Cloud Project

1. Open [Google Cloud Console](https://console.cloud.google.com/).
2. Click **Select a project** → **New Project**.
3. Name it (e.g., `INVI Android`) and click **Create**.
4. Select the newly created project.

---

## 2. Enable Google Calendar API

1. Go to **APIs & Services** → **Library**.
2. Search for **Google Calendar API**.
3. Click **Google Calendar API** → **Enable**.

Official overview: https://developers.google.com/calendar/api/guides/overview

---

## 3. Configure the OAuth Consent Screen

1. Go to **APIs & Services** → **OAuth consent screen** (or **Google Auth platform** → **Branding / Audience**).
2. Choose **External** (for personal Google accounts) or **Internal** (Google Workspace only).
3. Fill in:
   - **App name:** `INVI`
   - **User support email:** your email
   - **Developer contact email:** your email
4. Under **Data Access / Scopes**, add these minimal scopes:
   - `https://www.googleapis.com/auth/calendar.events` — create, read, and manage calendar events & reminders.
   - `https://www.googleapis.com/auth/calendar.readonly` — list the user's calendars so they can select primary or another writable calendar.
5. While in **Testing** publishing status, add your Google email(s) under **Test users** so you can sign in immediately without waiting for verification.

---

## 4. Get Your Android Signing SHA-1 Fingerprint

For **debug builds** generated on your machine:

```bash
keytool -list -v \
  -keystore ~/.android/debug.keystore \
  -alias androiddebugkey \
  -storepass android \
  -keypass android | grep -E "SHA1:"
```

Or via Gradle inside this repository:

```bash
./gradlew signingReport
```

Copy the **SHA-1** fingerprint for the `debug` variant (and later also create a separate OAuth client for your **release** keystore SHA-1 if you publish the app).

---

## 5. Create the Android OAuth 2.0 Client ID

1. Go to **APIs & Services** → **Credentials**.
2. Click **+ Create Credentials** → **OAuth client ID**.
3. Application type: **Android**.
4. **Name:** `INVI Android Debug`
5. **Package name:** `com.invi.app` (must match `applicationId` in `app/build.gradle.kts`).
6. **SHA-1 certificate fingerprint:** paste the SHA-1 from Step 4.
7. Click **Create**.

> Notice: Android OAuth clients used with Google Identity Services `AuthorizationClient` are validated automatically by Google Play Services using the app's **package name + SHA-1 fingerprint** — you do **not** put any client secret inside the Android APK!

---

## 6. How Verification Works on a Physical Device

1. Build and install the debug APK built with the **same debug keystore** whose SHA-1 you registered in Step 5.
2. Ensure the device has **Google Play Services** and an internet connection.
3. Open **INVI** → tap **Connect** (Home or Settings) or **Connect & Save to Google Calendar** (Review screen).
4. Pick your Google account and approve the Calendar permissions.
5. Scan an invitation → confirm details → tap **Save to Google Calendar**.
6. Verify inside the **Google Calendar app** or at [calendar.google.com](https://calendar.google.com):
   - Event title, date, time, timezone (`Asia/Kolkata` by default), venue/location, and summary match.
   - Notification/reminder is set to **1 day before** (`useDefault: false`, `popup`, `1440` minutes).

---

## 7. Troubleshooting

| Error | Cause | Fix |
|---|---|---|
| `DEVELOPER_ERROR` (code 10) | Package name or SHA-1 mismatch, Web client used instead of Android client, or Calendar API not enabled | Verify client type is **Android**, `com.invi.app`, exact SHA-1 in Google Cloud Credentials; wait 5–10 min |
| `INTERNAL_ERROR` (code 8) | Play Services / OEM auth glitch, wrong device clock, or Testing-mode account rejection | Tap **Try Alternate Sign-In** in INVI; ensure phone **Date & Time = Automatic**, Play Services is up to date, Calendar API is enabled, and app is **Published** (for non-test accounts) |
| `403 Insufficient Permission` | User denied Calendar scope or Calendar API disabled | Reconnect in Settings and approve both Calendar checkboxes |
| `401 Invalid Credentials` | Short-lived access token expired or revoked | Tap Connect / Save again; INVI refreshes the OAuth token |
| Consent screen blocked ("Access blocked") | App is in **Testing** mode and account isn't listed | Add the email under **Test users**, OR **Publish App** below to allow any Google account |

---

## 8. Allowing ANY Google Account in the World (Not Just Yours)

In Google Cloud Console, new OAuth apps start in **Testing** status (only listed **Test users** can sign in).

To allow **any Google account in the world** to connect:
1. Open **Google Cloud Console → Google Auth platform → Audience** (or **OAuth consent screen**).
2. Click **Publish App** to move from **Testing** → **In production**.
3. Because `calendar.events` and `calendar.readonly` are **sensitive scopes**:
   - Any Google account can immediately connect — users will see Google's standard *"Google hasn't verified this app"* notice and can tap **Advanced → Go to INVI (unsafe)** until Google verifies the app.
   - To remove that warning screen for public users, submit **OAuth App Verification** (free) in Google Cloud Console with a public homepage URL, privacy policy URL (host `PRIVACY.md`), and a short screen-recording showing INVI connecting and saving a calendar event.

---

## 9. Reminder Delivery Note

INVI configures every event with:

```json
"reminders": {
  "useDefault": false,
  "overrides": [
    { "method": "popup", "minutes": 1440 }
  ]
}
```

INVI does **not** use local Android alarms as a replacement. Actual popup/notification delivery is controlled by the **Google Calendar app's notification settings**, Android system notification permissions, and battery-optimization settings on the device.
