# CLOY — Credit & Release Signing Guide (For Owner)

Keep this note so you never forget where your attribution protection lives or how to edit it later.

## Where Everything Lives

- **Runtime guard & encoded text:** `app/src/main/java/app/cloy/devnote/CreditGuard.java`
  - Decodes `DESIGNED BY`, `R. Naga Abisheik`, and the Welcome footer at runtime from XOR-encoded bytes (no plain-text name in XML layouts or `strings.xml`).
  - Verifies the SHA-256 hash of the credit name on every app launch (`SplashActivity`).
  - On **release** builds (`!BuildConfig.DEBUG`), verifies the live APK signing certificate SHA-256 fingerprint. If anyone edits the APK and re-signs it with a different key, CLOY refuses to open.
- **Used in:**
  - `app/src/main/java/app/cloy/ui/SplashActivity.java` (integrity check on launch)
  - `app/src/main/java/app/cloy/devnote/GravitySignatureView.java` (Splash cursive signature)
  - `app/src/main/java/app/cloy/ui/SettingsFragment.java` (Settings hairline signature)
  - `app/src/main/java/app/cloy/ui/WelcomeActivity.java` (Welcome screen footer)
- **Helper script to edit your credit anytime:** `tools/update_credit.py`
- **Optional private keystore config (ignored by Git):** `keystore.properties`

## How to Change Your Credit Text Later

1. Run:
   ```powershell
   python tools/update_credit.py "New Name" "CLOY v3.3 · Designed by NEW NAME"
   ```
2. Paste the printed byte arrays into `CreditGuard.java`.
3. Rebuild and sign with your same keystore.

## Using a Private Release Keystore (Recommended Later)

Right now release APKs are signed with your local PC's Android keystore so existing v2.5–v3.1 users get seamless in-place updates. Never commit any `.jks` file, `.keystore` file, or `keystore.properties` to GitHub (`.gitignore` already blocks them).

If you later switch to a dedicated `.jks` keystore:
1. Back up the `.jks` file and password in 2 private places.
2. Create `keystore.properties` at the project root:
   ```properties
   storeFile=C:/path/to/cloy-release.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=YOUR_ALIAS
   keyPassword=YOUR_KEY_PASSWORD
   ```
3. Run `python tools/update_credit.py "R. Naga Abisheik" "CLOY vX.Y · Designed by R NAGA ABISHEIK" "<new-sha256>"` and update `CERT_ENC` in `CreditGuard.java`.
