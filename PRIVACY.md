# Privacy Policy — INVI

**Last updated:** December 25, 2026

## 1. Local On-Device Processing

All invitation image loading, EXIF rotation handling, OCR text extraction (**Google ML Kit Text Recognition**), contextual event parsing, and summary generation execute **locally on your Android device**. INVI does not upload your invitation images to any INVI server or third-party AI API.

## 2. Local Data Storage

INVI stores the following inside your device's private app storage:
- A local copy of scanned invitation images (`files/scans/`) so thumbnails and history continue working after temporary share-URI permissions expire.
- Extracted event metadata, scan history, sync status, duplicate-prevention fingerprints, and Google Calendar event IDs inside the local Room database.
- Non-secret preferences (selected calendar ID/name, default reminder interval, default duration, default timezone, theme mode) in DataStore Preferences.

You can clear local scan history at any time from the **History** screen.

## 3. Google Account & Calendar Access

- INVI uses **Google Identity Services** OAuth 2.0 to request only the minimal Calendar scopes needed:
  - `https://www.googleapis.com/auth/calendar.events`
  - `https://www.googleapis.com/auth/calendar.readonly`
- INVI **never** asks for, collects, or stores your Google password.
- Short-lived OAuth access tokens are held **in memory only** and cleared immediately when you disconnect your account or when the process stops.
- Data sent to Google Calendar API v3 (`events.insert`, `events.list`, `events.get`, `calendarList.list`) goes directly from your device to `https://www.googleapis.com`.
- You can revoke INVI's access anytime from your [Google Account Permissions](https://myaccount.google.com/permissions) page.

## 4. Reminders & Notifications

INVI configures event reminders directly inside Google Calendar (`useDefault: false`, `popup` override, default `1440` minutes / 1 day before). Actual delivery of notifications is governed by your Google Calendar notification settings and Android device settings.

## 5. Backups

Shared preferences and temporary scan image caches are excluded from Android cloud backup via `backup_rules.xml` and `data_extraction_rules.xml`.
