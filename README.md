# CLOY

A clean, offline-first Android timetable reminder assistant built for **both students and faculty**.

> Day Order–synced semester calendar + instant class lookup + **10-minute-prior reminders** before every upcoming class (even with your screen locked and zero internet).

## Download (Android APK)

- **Latest Release:** [Download `CLOY-v2.4.apk`](https://github.com/rknaga31/CLOY/releases/latest)
- **Requirements:** Android 8.0+ (`minSdk 26`) · **No API keys, no internet permission required**

> *Download the latest APK anytime from [Releases](https://github.com/rknaga31/CLOY/releases).*

## Built for Both Students & Faculty

- **Day Order–Synced Calendar** — Pre-loaded with the semester Day Order schedule (color-coded Day Order 1–5 & holidays). Automatically matches today's date to the right schedule, and lets you tap any date to mark a holiday or update its Day Order.
- **10-Minute-Prior Offline Reminders** — Fires clean lock-screen alerts 10 minutes before your next class (customizable to 5 / 10 / 15 / 20 min), even during ongoing sessions or with your phone locked and offline. Automatically stays silent on holidays and weekends.
- **Student Mode (2–3 Sheets Merged)** — Upload your Portal Registration sheet + colored Section Timetable screenshot; CLOY combines real non-zero venues from **both** images (ignoring all `0`s) and shows only **`Course Code · 12-hour AM/PM · Venue`** — zero course names, program names, theory, or practical noise.
- **Faculty Mode (1 Sheet)** — Upload just your single faculty timetable; CLOY shows **`Course Code · Section/Class · 12-hour AM/PM · Venue`**, including prefixed codes (`211ENT1401`) and full venues (`8501A`, `8501B`, `11310A`, `LAB 305`, `CompBlk Ground Floor`).
- **On-Device Offline Scanning** — Powered by bundled **Google ML Kit OCR** running directly on your phone. Zero API keys, zero accounts, zero servers.
- **Offline Share Codes (`CLOY1:...`)** — One classmate verifies a timetable once, copies the compact text code, and shares it in the class group. Everyone imports it 100% offline.
- **Personal & Calm UI** — Clean 12-hour **AM/PM** clock format, automatic time-based greeting (`Good morning` / `Good afternoon` / `Good evening` / `Hello` with optional name), and Light/Dark themes.
- **Closed-Set Venue Registry (52 Official Venues)** — Bundled offline allowlist (`app/src/main/assets/venues_allowlist.json`) prevents hallucinated rooms for both faculty and students. Includes a searchable venue picker with **time-slot clash warnings** (explicit override allowed) and **Settings → Manage Venues** to add, rename, remove, or **Reset to Default 52 Venues**.

## How to Install

1. Download the `.apk` from the **Releases** page on your Android phone.
2. Tap the downloaded file and allow **Install unknown apps** if prompted.
3. Open **CLOY**, optionally enter your name, pick **Student** or **Faculty**, and upload your timetable (or paste a `CLOY1:...` share code).
4. Allow **Notifications** when prompted.
   - *Tip for Xiaomi/MIUI, Realme, Oppo, Vivo, and OnePlus:* go to **Settings → Battery optimization → Unrestricted** so alerts always fire on time.

## Privacy, Offline AI & Security Verification

- **100% Offline (Zero `INTERNET` Permission)** — CLOY does not even declare `android.permission.INTERNET` in `AndroidManifest.xml`. It is physically impossible for the app to upload your timetable or personal data anywhere.
- **On-Device Google ML Model (ML Kit OCR)** — Timetable scanning runs directly inside your phone using Google's bundled **ML Kit Text Recognition** model (`com.google.mlkit:text-recognition:16.0.0`). Works even in Airplane Mode — zero API keys, zero cloud servers, zero accounts, and zero college portal passwords.
- **Minimal Permissions & Hardened Storage** — Only requests notification/alarm permissions needed for offline class reminders. **No** contacts, SMS, camera, microphone, location, or internet access. Cloud backup is disabled (`android:allowBackup="false"`).
- **Microsoft Windows Defender Verified** — `CLOY-v2.4.apk` scanned cleanly with Microsoft Defender (`0 threats found`).
- **SHA-256 Integrity Checksum (`CLOY-v2.4.apk`):**
  ```
  3A62339144B4FA5B56C391D2AB5B1C23DBAFFF43F5394324CFDCEB92D62CE7D3
  ```
- *Note on Android / Google Play Protect:* Because this APK is distributed directly from GitHub (outside the Play Store), Android may show a standard *"Unknown developer / Install anyway"* prompt. You can verify the SHA-256 checksum above or inspect/build the open source code directly.

## Build From Source

1. Open this folder in **Android Studio** (JDK 17, Android SDK 34).
2. Let Gradle sync, then click **Run** or run:
   ```bash
   ./gradlew assembleDebug
   ```
3. The built APK is output to:
   `app/build/outputs/apk/debug/app-debug.apk`

## Roadmap

- [ ] Optional remote announcement banner (via `cloy-meta.json` on GitHub)
- [ ] In-app update prompt linking straight to GitHub Releases
- [ ] Home screen widget showing next class and room
- [ ] QR code export for offline share codes

---

<p align="center">CLOY v2.4 · Built by R NAGA ABISHEIK</p>
