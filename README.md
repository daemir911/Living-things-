# INVI — Your invitations, remembered.

A native Android invitation-scanning and event-management application built from scratch in **Kotlin + Jetpack Compose + Material 3**.

Share an invitation image from WhatsApp, Instagram, Messages, or your Gallery directly to **INVI**. INVI runs on-device OCR with **Google ML Kit Text Recognition**, understands the context of the entire invitation (separating the actual event date from RSVP/registration deadlines), generates a dynamic summary, lets you review/edit every field, and saves the event **directly to your Google Calendar** via the official **Google Calendar API v3** with a verified **1-day-before (`1440` minutes) popup reminder**.

---

## Core Flow

`Share invitation -> Scan (ML Kit OCR) -> Understand (local contextual engine) -> Review & Edit -> Save to Google Calendar (1-day popup reminder)`

---

## Technology Stack

- **Language & UI:** Kotlin 2.0.21, Jetpack Compose (BOM `2024.12.01`), Material 3
- **On-device OCR:** Google ML Kit Text Recognition (`com.google.mlkit:text-recognition:16.0.1`)
- **Authentication:** Google Identity Services `AuthorizationClient` (`com.google.android.gms:play-services-auth:21.3.0`)
- **Calendar Integration:** Official Google Calendar API v3 REST endpoints via OkHttp `4.12.0` + `kotlinx.serialization`
- **Local Persistence:** Room `2.6.1` (scan history, duplicate fingerprints, sync metadata) & DataStore Preferences `1.1.7` (non-secret settings)
- **Image Handling:** Android Photo Picker, `ACTION_SEND` / `ACTION_SEND_MULTIPLE`, `ImageDecoder`, `ExifInterface`, Coil `2.7.0`
- **Concurrency:** Kotlin Coroutines `1.9.0`
- **Build System:** Gradle `8.8` Kotlin DSL, AGP `8.5.2`, KSP `2.0.21-1.0.28`
- **SDK Levels:** `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`

No paid APIs, no WebView, no mock OCR responses, and no hardcoded credentials.

---

## Features

- **Real Image Scanning:** Supports JPG, JPEG, PNG, and WebP from Photo Picker, Gallery/Files, and direct sharing (`ACTION_SEND` & `ACTION_SEND_MULTIPLE`) from WhatsApp and other Android apps. Applies EXIF orientation, downsamples safely, and saves a private local copy so temporary share-URI permissions never break thumbnails.
- **On-Device ML Kit OCR:** Preserves text blocks, lines, and bounding geometry.
- **Contextual Invitation Understanding:**
  - Separates actual event dates from `RSVP by`, `Register before`, `Last date to apply`, and unrelated dates (`Established`, `Founded`, `Copyright`, `Notice dated`, etc.).
  - Handles Indian and international date formats (`16 January 2027`, `16/01/2027`, `Jan 16, 2027`, `2027-01-16`, `16th Jan 2027`, ranges).
  - Flags missing years and prompts the user to confirm instead of guessing.
  - Detects multi-day events and `Day 1 / Day 2 / Day 3` schedules.
  - Extracts title (using spatial line-height + boilerplate filtering), category, time range, venue/address, organizer, contact info, dress code, and additional instructions.
  - Dynamically generates an invitation summary strictly from extracted fields.
- **Official Google Calendar API v3:**
  - Connects via Google Identity Services OAuth (minimal scopes: `calendar.events` & `calendar.readonly`).
  - Inserts events directly via `events.insert`.
  - Sets `reminders.useDefault = false` and adds `{ "method": "popup", "minutes": 1440 }` (1 day before) and verifies the saved event response.
  - Prevents duplicates both locally (Room fingerprint) and remotely (Google Calendar lookup).
  - Displays real upcoming events from the selected calendar.
  - Opens saved events directly in Google Calendar.
- **7 Complete Screens:** Splash, Home, Scanning (real stages + error recovery), Review (all fields editable + raw OCR viewer + native date/time pickers), Event Details, History (search & filters), Settings (account, target calendar, default reminder/duration/timezone, theme, privacy).

---

## Project Structure

```
Living-things-/
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradle/libs.versions.toml
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── res/
│       │   └── java/com/invi/app/
│       │       ├── InviApplication.kt
│       │       ├── MainActivity.kt
│       │       ├── core/          # AppContainer, logger, date formatters, hashing
│       │       ├── data/
│       │       │   ├── calendar/  # GIS AuthManager, Calendar API v3 client & DTOs
│       │       │   ├── local/     # Room DB, DAO, Entity, DataStore preferences
│       │       │   ├── ocr/       # ImageLoader (EXIF/WebP/PNG/JPG) & ML Kit engine
│       │       │   ├── parser/    # Contextual parser, category classifier, summary
│       │       │   └── repository/# ScanPipeline & InvitationRepository
│       │       └── ui/
│       │           ├── InviApp.kt & InviViewModel.kt
│       │           ├── components/
│       │           ├── navigation/
│       │           ├── screens/   # Splash, Home, Scanning, Review, Details, History, Settings
│       │           └── theme/
│       ├── test/                  # JVM unit tests + real PNG/JPG/WebP fixtures
│       └── androidTest/           # Instrumented OCR, share-intent & Room tests
├── GOOGLE_CALENDAR_SETUP.md
├── BUILD_INSTRUCTIONS.md
└── PRIVACY.md
```

---

## Documentation

- [Google Calendar API & OAuth Setup Guide](GOOGLE_CALENDAR_SETUP.md)
- [Build & Test Instructions](BUILD_INSTRUCTIONS.md)
- [Privacy Policy & Reminder Delivery Notes](PRIVACY.md)

---

## Security

No client secrets, OAuth tokens, refresh tokens, keystores, or service-account credentials are committed to this repository. OAuth access tokens are held **in memory only** during the active session and never written to disk.
