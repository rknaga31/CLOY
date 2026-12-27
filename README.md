<div align="center">

# CLOY

**Cloy is a application designed specifically for students and faculty of a particular university. It provides a clean, minimalist interface to access notification alert with venue, timetables, home widgets, and day order synced calender(all 76) for the even sem 26-27. made for both students as well as faculty.**

<br />

<a href="https://github.com/rknaga31/CLOY/releases/latest">
  <img src="https://img.shields.io/badge/DOWNLOAD_CLOY_v4.0_(APK)-1E3A5F?style=for-the-badge&logo=android&logoColor=white" alt="Download CLOY v4.0 APK" height="44" />
</a>

<br />

**[Direct Download: `CLOY-v4.0.apk`](https://github.com/rknaga31/CLOY/releases/latest)** · Android 8.0+ · ~46.4 MB · **Free · Offline · No Login**

<br />

<img src="docs/images/cloy-hero.png" alt="CLOY App Preview — Today, Timetable & Calendar" width="100%" />

</div>

---

## Is It Safe? 

<img src="docs/images/cloy-safety-proof.jpg" alt="CLOY Safety Proof — Zero Internet Permission, Verified & Offline" width="100%" />

- **Literally zero `INTERNET` permission** — CLOY cannot upload your timetable, student list, or attendance anywhere.
- **No login, no passwords, no ads, no tracking.**
- **Isolated local data** — cloud backup is off (`allowBackup="false"`).
- **Virus checked** — Microsoft Windows Defender: **`0 threats found`**. *(You can also upload `CLOY-v4.0.apk` to [virustotal.com](https://www.virustotal.com/) anytime.)*

<details>
<summary><b>Verify exact APK permissions yourself (tap to expand)</b></summary>

Output of `aapt dump permissions CLOY-v4.0.apk` *(notice: zero `INTERNET` and zero `ACCESS_NETWORK_STATE`)*:

```text
package: app.cloy
uses-permission: name='android.permission.POST_NOTIFICATIONS'       # Class reminders
uses-permission: name='android.permission.SCHEDULE_EXACT_ALARM'     # On-time alerts
uses-permission: name='android.permission.RECEIVE_BOOT_COMPLETED'   # Keep alerts after restart
uses-permission: name='android.permission.VIBRATE'                  # Gentle alert vibration
uses-permission: name='android.permission.WAKE_LOCK'                # Fire alert when screen is off
uses-permission: name='android.permission.CAMERA'                   # Optional (QR photo scan only)
uses-permission: name='app.cloy.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'
```

See the source: [`app/src/main/AndroidManifest.xml`](app/src/main/AndroidManifest.xml)

```text
SHA-256 (CLOY-v4.0.apk):
0CBAF745352CBA3C1D40E86B852154A911A551085B8BF72D2C08F87284ECE75A
```

</details>

---

## For Faculty

<img src="docs/images/cloy-faculty-flow.png" alt="CLOY For Faculty — Single-sheet import, mute & offline privacy" width="100%" />

- **1-sheet timetable import** — course code, section & room detected automatically.
- **1-tap "No class?" mute** — pause today's alerts without deleting your weekly timetable.
- **Offline QR backup** — move your timetable to a new phone with zero internet.

### Optional Offline Attendance

<img src="docs/images/cloy-faculty-attendance.jpg" alt="CLOY Faculty Offline Attendance — 3 easy steps" width="100%" />

- **Upload PDF once per semester** — reads only roll no., register no. & name (edit any row before saving).
- **Fast roll call** — search by number or name in one bar, strike absent cleanly, undo anytime.
- **Clean A4 Summary PDF** — white ticket with the **Cloy** logo, saved offline for **30 days**.
- **Completely optional** — built only for days when classroom internet is down.

---

## For Students

<img src="docs/images/cloy-student-flow.png" alt="CLOY For Students — SIS + Excel mapping & Offline QR Share" width="100%" />

- **Upload SIS + Excel once** — exact periods & room numbers mapped automatically.
- **76-day Day Order built in** — `DO 1–5`, holidays, exams & reminders offline.
- **Share via offline QR** — scan once to copy a full timetable with zero data.
- **Edit or skip anytime** — tap to edit, long-press to skip just today.

---

## Short Subject Names, Widget & Clean Alerts

<img src="docs/images/cloy-short-names.jpg" alt="CLOY Short Subject Names — DBMS, DSA, PQT & Swiss Split Alerts" width="100%" />

<br />

<img src="docs/images/cloy-widget-notif.png" alt="CLOY Home Screen Widget and Room Alert Notification" width="100%" />

- **Optional short names (max 25 chars)** — add `DBMS`, `DSA`, `PQT` once per course code (or skip anytime).
- **Clean Swiss Split alerts** — shows `ROOM │ DSA` + `CSE218 · Time`, zero clutter.
- **Live 4×2 Home Widget** — keep your current or next room always visible.
- **Calm themes** — **Aurora** & **Sunset**, Light & Dark. **Reminders** sit right above **Account**.

---

## Hidden Space *(Tap `Cloy` 3 Times)*

<img src="docs/images/cloy-hidden-space.jpg" alt="CLOY Hidden Space — 6 offline break games" width="100%" />

- **1 tap** on **`Cloy`** → drifting stars. **3 quick taps** → 6 offline break games with a clear **`×` Close button** inside every game.
- **New:** random **`A–Z / 0–9`** Bubble Burst, **full-board drag** Lazy Snake & **stacked `Did you know?`** cards *(100 Student + 100 Faculty truths)*.

---

## Install in 3 Steps

1. Download and open **`CLOY-v4.0.apk`** *(existing v2.5–v3.4 users update smoothly without losing data)*.
2. Pick **Student** or **Faculty** and upload your screenshot *(or scan a QR code)*.
3. Tap **Allow Notifications**.
   - *Xiaomi / Realme / Oppo / Vivo / OnePlus:* set **Battery → Unrestricted** so alerts always ring on time.

> *Android may show a normal "Unknown developer → More details → Install anyway" prompt because CLOY is shared directly on GitHub instead of the Play Store.*

---

<p align="center">
  <b>CLOY v4.0</b> · Designed by <b>R NAGA ABISHEIK</b><br />
  Feedback: <a href="mailto:nagaabisheik.r@gmail.com">nagaabisheik.r@gmail.com</a>
</p>
