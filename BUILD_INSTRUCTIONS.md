# Build & Test Instructions

## Prerequisites

- **JDK 17 or JDK 21** (project compiles targeting Java 17 bytecode)
- **Android SDK** with `compileSdk = 35` (`platforms/android-35`) and `build-tools/35.0.0`
- **Gradle 8.8** (or Android Studio Koala / Ladybug / Meerkat+)
- **Environment variable:** `ANDROID_HOME` pointing to your Android SDK path

---

## Building the Debug APK

From the repository root:

```bash
gradle assembleDebug
```

(Or `./gradlew assembleDebug` if you generate/use the Gradle wrapper in Android Studio.)

**Output APK path:**

```
app/build/outputs/apk/debug/app-debug.apk
```

---

## Installing on a Physical Android Device

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## Running Automated Tests

### 1. JVM Unit Tests (no device required)

Runs parser tests (scenarios 1–9), dynamic summary tests, `MockWebServer` Google Calendar API v3 & reminder verification tests, duplicate fingerprinting tests, and PNG/JPG/WebP fixture format tests:

```bash
gradle testDebugUnitTest
```

HTML report: `app/build/reports/tests/testDebugUnitTest/index.html`

### 2. Android Instrumented Tests (requires connected device or emulator)

Runs **real on-device ML Kit OCR** on the bundled invitation fixture, Room in-memory DB tests, and `ACTION_SEND` / `ACTION_SEND_MULTIPLE` share-intent resolution tests:

```bash
gradle connectedDebugAndroidTest
```

### 3. Manual Physical-Device Checklist

After configuring Google Cloud OAuth per [GOOGLE_CALENDAR_SETUP.md](GOOGLE_CALENDAR_SETUP.md):

1. Open WhatsApp → select an invitation image → Share → **INVI**.
2. Confirm INVI opens directly on the **Scanning** screen and completes all 4 real stages.
3. Verify event name, event date (NOT RSVP deadline), time, venue, and dynamic summary.
4. Edit a field and verify the summary updates immediately.
5. Test an invitation without a year and confirm INVI asks you to pick the year before saving.
6. Connect your Google account and tap **Save to Google Calendar**.
7. Open the saved event in **Google Calendar** and confirm the reminder is set to **1 day before (popup, 1440 min)**.
8. Share the same image again and confirm INVI warns about the duplicate before creating a second event.
