**English version** | [Українська версія](REPORTING_ISSUES_UK.md)

# Reporting Bugs, Feature Requests, and Attaching Logs (Focus 3 TPMS)

Thank you for testing **Focus 3 TPMS** and helping improve the app!  
To make sure bug reports and feature ideas do not get lost in chat threads and include everything needed to investigate, please submit them via **GitHub Issues**.

---

## 1. How to Open a GitHub Issue

1. Go to the new issue chooser:  
   **[https://github.com/dergachovda/focus3-tpms-info-app/issues/new/choose](https://github.com/dergachovda/focus3-tpms-info-app/issues/new/choose)**
2. Sign in to a free GitHub account (or create one in a minute).  
   > **Don't have a GitHub account?**  
   > You can email the exported logs and a short description directly to **`dergachovda@gmail.com`** using the **Send Logs to Dev Team** button in the app (see Section 2 below).
3. Pick a template:
   - **Bug Report / Повідомити про помилку** — for crashes, UI bugs, Bluetooth adapter connection issues, or TPMS reading problems.
   - **Feature Request / Запропонувати функцію** — for new ideas, UI improvements, or additional OBD-II capabilities.
4. Fill in the guided fields. For bug reports, the following details help the most:
   - **App version** (for example, `v1.0.0`).
   - **Phone or Android head-unit model & Android version** (for example, `Pixel 7 (Android 15)` or `Teyes CC3 (Android 10)`).
   - **OBD-II / ELM327 adapter model** (for example, `Vgate vLinker FD+`, `ELM327 v1.5 BT`).
   - **Vehicle details** (Ford Focus 3 model year / trim, whether factory or registered TPMS sensors are installed).
   - **Steps to reproduce** and screenshots, if applicable.

---

## 2. How to Capture and Attach App Diagnostic Logs

The app automatically records `INFO` and `ERROR` events locally on your device (kept for **7 days** by default; presets in settings are `1d`, `7d`, `30d`, `90d`).

If your issue involves **Bluetooth connectivity, ELM327 initialization, or reading wheel pressures**, enable full protocol logging **before reproducing the problem**:

1. Open the navigation drawer (top-left menu icon) and go to **Settings**.
2. Scroll down to the **Developer & Diagnostics** card.
3. Turn on **Debug Mode** (records raw `TX`/`RX` OBD frames alongside `INFO` and `ERROR` events).
4. Reproduce the issue (connect to your adapter on the **Adapter** screen and wait for a few polling cycles).
5. Return to **Settings -> Developer & Diagnostics** and make sure **Mask MAC Addresses on Export** is enabled (enabled by default to redact Bluetooth MAC addresses for privacy).
6. Tap **Send Logs to Dev Team**. The app packages your logs into `focus3-tpms-logs-YYYYMMDD-HHMMSS.zip` and opens the Android Share sheet.
7. Attach the `.zip` archive to your GitHub Issue:
   - In the Android Share sheet, save the `.zip` to **Files / Downloads**, Google Drive, or your Telegram **Saved Messages**.
   - On the GitHub Issue form, drag and drop the `.zip` file into the description box (or use the file attachment button at the bottom of the editor) and wait for the upload to finish.
   - *No-GitHub fallback:* pick your email app in the Share sheet (`dergachovda@gmail.com` is pre-filled), add a brief description of the issue, and send.
8. Optionally turn **Debug Mode** back off after exporting so raw traffic isn't stored unnecessarily.

---

## 3. Quick Clipboard Copy from `OBD Log`

If you only need a short text snippet without exporting a ZIP archive:

1. Open the navigation drawer and go to **OBD Log** (holds up to 200 recent in-memory entries).
2. Tap **Pause** if you want to freeze auto-scrolling (tap **Follow** to resume).
3. Filter by entry type if needed (`ALL`, `TX`, `RX`, `INFO`, `ERR`).
4. Tap **Copy** to copy the filtered entries to your clipboard and paste them into the GitHub Issue.

---

## 4. Privacy

- **Focus 3 TPMS** is 100% Free & Open Source (FOSS) with zero ads, analytics, trackers, or Google Play Services.
- Diagnostic logs are stored **locally only** on your device and are automatically pruned according to **Log Retention** (or cleared immediately via **Clear Stored Logs**).
- **Mask MAC Addresses on Export** (on by default) redacts your adapter's Bluetooth MAC address before generating the `.zip` archive.
