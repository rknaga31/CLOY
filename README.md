# CLOY

A clean, lightweight, offline-first Android timetable reminder assistant built for college students and faculty.

> Built to replace scattered screenshots and clunky campus portals with one calm, fast, offline schedule that notifies you before every class — even with your screen locked and zero internet.

## Download (Android APK)

- **Latest Release:** [Download `CLOY-v1.1.apk`](https://github.com/rknaga31/CLOY/releases/latest)
- **Requirements:** Android 8.0+ (`minSdk 26`) · **No API keys, no internet permission required**

> *Download the latest APK anytime from [Releases](https://github.com/rknaga31/CLOY/releases).*

## Features

- **Clean Personal Greeting** — Automatic time-based greeting (`Good morning` / `Good afternoon` / `Good evening` / `Hello`) using your phone's local clock, with an optional name and greeting style (`Time-based`, `Hey`, `Hi`, or `Plain`).
- **Student & Faculty Modes** — Students can upload **2–3 screenshots** to merge courses, timings, faculty, labs, and room numbers. Faculty only need **1 sheet**.
- **Smart Review & Missing Room Fix** — Verify every detected class before saving offline. Automatically groups back-to-back lab sessions and fixes missing rooms (`Room 0`) across all weekly slots in one tap.
- **Locked-Screen Offline Reminders** — Uses Android `AlarmManager` (`setExactAndAllowWhileIdle`) + `BootReceiver` so reminders fire offline with your screen locked and stay silent on holidays/weekends.
- **Offline Share Codes (`CLOY1:...`)** — One classmate sets up the section timetable once, copies a tiny compressed text code, and shares it in the class group. Everyone else imports it 100% offline — no server needed.
- **Editable Day Order Calendar** — Color-coded monthly view. Tap any date to mark a holiday or update its Day Order, and alarms automatically reschedule.
- **Calm Light & Dark Themes** — Clean Material 3 interface with zero bloat, zero trackers, and zero college passwords stored.

## How to Install

1. Download the `.apk` from the **Releases** page on your Android phone.
2. Tap the downloaded file and allow **Install unknown apps** if prompted.
3. Open **CLOY**, optionally enter your name, pick **Student** or **Faculty**, and upload your timetable (or paste a `CLOY1:...` share code).
4. Allow **Notifications** when prompted.
   - *Tip for Xiaomi/MIUI, Realme, Oppo, Vivo, and OnePlus:* go to **Settings → Battery optimization → Unrestricted** so alerts always fire on time.

## Privacy

- **All data stays 100% on your device** (`SQLite` + `SharedPreferences`, `allowBackup="false"`).
- **Zero `INTERNET` permission** — CLOY works completely offline, including on-device timetable OCR via Google ML Kit.
- **CLOY never asks for API keys, accounts, or college portal passwords.**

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

<p align="center">CLOY v1.1 · Built by R NAGA ABISHEIK</p>
