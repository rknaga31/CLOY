<div align="center">

<img src="docs/images/cloy-icon.png" alt="CLOY App Icon" width="84" />

# CLOY

### Your timetable, quietly ahead of you.

A calm, minimalist Android app built for university students and faculty — even-semester 26–27, all 76 Day Orders, synced straight to your pocket.

<br />

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/images/cloy-poster-students.jpg" alt="CLOY for Students — No more daily SIS checks. Notified 10 min early." width="100%" />
    </td>
    <td align="center" width="50%">
      <img src="docs/images/cloy-poster-faculty.jpg" alt="CLOY for Faculty — Always ready for class. Even without internet." width="100%" />
    </td>
  </tr>
</table>

<br />

<a href="https://github.com/rknaga31/CLOY/releases/latest">
  <img src="https://img.shields.io/badge/Download_CLOY_v4.2-1E3A5F?style=for-the-badge&logo=android&logoColor=white" alt="Download CLOY v4.2" height="44" />
</a>

<br />

<sub>Android 8.0+ &nbsp;·&nbsp; 46.4 MB &nbsp;·&nbsp; Student &amp; Faculty</sub>

</div>

---

<div align="center">
  <img src="docs/images/cloy-hero.png" alt="CLOY — Today, Timetable and Calendar" width="100%" />
</div>

---

## For Students

*No more opening portals between lectures.*

<img src="docs/images/cloy-student-flow.png" alt="CLOY for Students" width="100%" />

- **Import once** — upload your SIS &amp; Excel screenshots; periods and rooms map automatically.
- **76-day synced timetable** — every Day Order (`DO 1–5`), holiday, and exam date built right in.
- **Venue alerts, 10 min early** — adjustable to 5, 10, 15, or 20 minutes before class.
- **Edit, skip, or share** — tap to edit, long-press to skip today, or pass your schedule by QR.

---

## For Faculty

*Ready the moment you walk into the room.*

<img src="docs/images/cloy-faculty-flow.png" alt="CLOY for Faculty" width="100%" />

- **Single-sheet import** — course code, section, and venue read directly from your timetable.
- **76-day synced timetable &amp; 1-tap mute** — pause today's alerts when a class is cancelled.
- **Role-aware QR backup** — move your teaching schedule to a new phone in seconds.

### Offline Attendance

*Optional — there for the days when classroom internet isn't.*

<img src="docs/images/cloy-faculty-attendance.jpg" alt="CLOY Faculty Offline Attendance" width="100%" />

- **Upload each PDF once per semester** — extracts roll no., register no., and name, editable before saving.
- **Merged base course codes** — theory and lab slots (like `CSE204` &amp; `CSE204 - LAB`) share one roster and one PDF.
- **Clean A4 Summary PDF** — stamped with the **Cloy** mark and kept locally for 30 days.

---

## Considered Details

<img src="docs/images/cloy-short-names.jpg" alt="CLOY Short Subject Names" width="100%" />

<br />

<img src="docs/images/cloy-widget-notif.png" alt="CLOY Home Screen Widget and Room Notification" width="100%" />

- **Short subject names** — name `CSE204` once (up to 25 chars like `DBMS`, `DSA`, `PQT`); lab slots automatically display `· Lab`.
- **Glanceable alerts &amp; 4×2 widget** — see your room and next subject without unlocking.
- **Themes that rest your eyes** — Aurora and Sunset, in Light and Dark.
- **Smart QR sharing (`CLOY2`)** — carries classes, short names, and Student/Faculty role together.

---

## A Quiet Little Easter Egg

*Tap **`Cloy`** once for drifting stars. Tap three times to step into Hidden Space.*

<img src="docs/images/cloy-hidden-space.jpg" alt="CLOY Hidden Space" width="100%" />

Six unhurried offline break games — including **`A–Z / 0–9`** Bubble Burst, drag-anywhere Lazy Snake, and a stacked **`Did you know?`** deck.

---

## Privacy. Built In.

<img src="docs/images/cloy-safety-proof.jpg" alt="CLOY Privacy and Verification" width="100%" />

Everything you import stays on your phone. CLOY requests no internet access, shows no ads, creates no accounts, and disables cloud backup (`allowBackup="false"`). Every release is scanned with Microsoft Windows Defender (`0 threats found`).

<details>
<summary><b>Inspect APK permissions &amp; SHA-256</b></summary>

```text
package: app.cloy
uses-permission: name='android.permission.POST_NOTIFICATIONS'       # Class alerts
uses-permission: name='android.permission.SCHEDULE_EXACT_ALARM'     # On-time delivery
uses-permission: name='android.permission.RECEIVE_BOOT_COMPLETED'   # Survives restarts
uses-permission: name='android.permission.VIBRATE'                  # Subtle haptic alert
uses-permission: name='android.permission.WAKE_LOCK'                # Fires with screen off
uses-permission: name='android.permission.CAMERA'                   # Optional QR scan
uses-permission: name='app.cloy.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'
```

Source: [`app/src/main/AndroidManifest.xml`](app/src/main/AndroidManifest.xml) &nbsp;·&nbsp; You can also verify the file on [VirusTotal](https://www.virustotal.com/).

```text
SHA-256 (CLOY-v4.2.apk):
DDFAD4732D1F8BD1E0D0174A98564B3222DB5DB8C7421DEF15EC108A9FB5470A
```

</details>

---

## Start in Three Steps

1. Install **[`CLOY-v4.2.apk`](https://github.com/rknaga31/CLOY/releases/latest)** *(updates v2.5–v4.1 in place without losing data)*.
2. Choose **Student** or **Faculty**, then import your screenshot or scan a QR.
3. Allow **Notifications** *(on Xiaomi / Realme / Oppo / Vivo / OnePlus, set Battery → **Unrestricted** so alerts stay punctual)*.

---

<div align="center">

<br />

*Made for no reason, but to follow my heart.*

<br />

**CLOY v4.2** &nbsp;·&nbsp; Designed by **R. Naga Abisheik**  
<sub><a href="mailto:nagaabisheik.r@gmail.com">nagaabisheik.r@gmail.com</a></sub>

<br />

</div>
