# CallCalm: Guard & Block Calls 🛡️

> **Launcher Name:** `CallCalm` · **Play Store Title:** `CallCalm: Guard & Block Calls` · **Developed by:** Dreams With Emotions (Sunny Kumar Gautam)
> **Zero Ads. 100% Offline & Privacy-First. Smart Dialer, Dual-SIM Indicator, Call Screening, Recording & On-Device Summarization.**

CallCalm is a modern, offline-first Android phone and call-protection application created with **Google AI Studio**, built using Kotlin and Jetpack Compose. Operating completely on-device with **no internet permission**, no cloud accounts, and no third-party tracking, CallCalm combines a native Material You dialer with live stored-contact dialing suggestions, SIM 1 / SIM 2 indicators, layered spam & carrier-spam call screening, local `.m4a` call recording with on-device conversation summaries, and portable JSON backup & restore.

---

## 📱 Screenshots

<table>
  <tr>
    <td align="center">
      <img src="public/assets/aistudio/screenshot_1_4e9399f2.png" alt="Home Tab - Recent Call History and Universal Search" width="260" /><br />
      <sub><b>Home</b> — Universal Contact &amp; Call Log Search</sub>
    </td>
    <td align="center">
      <img src="public/assets/aistudio/screenshot_2_05d05a3a.png" alt="Keypad Tab - Quick Dialer and Suggested Callers" width="260" /><br />
      <sub><b>Keypad</b> — Quick Dialer &amp; Smart Suggestions</sub>
    </td>
    <td align="center">
      <img src="public/assets/aistudio/screenshot_3_48b73b1a.png" alt="Shield Tab - 7-Day Blocked Summary and Role Setup" width="260" /><br />
      <sub><b>Shield</b> — 7-Day Blocked Chart &amp; Role Setup</sub>
    </td>
  </tr>
  <tr>
    <td align="center">
      <img src="public/assets/aistudio/screenshot_1_4ddda7a0.png" alt="Shield Tab - Do Not Disturb and Spam Call Blocker with Carrier-Reported Spam Controls" width="260" /><br />
      <sub><b>Spam Blocker</b> — Carrier Spam (Block/Silence), DND &amp; STIR/SHAKEN</sub>
    </td>
    <td align="center">
      <img src="public/assets/aistudio/screenshot_2_b32146fe.png" alt="Shield Tab - Call Recording, Ringtone, Vibration, and Hardware Call Button Controls" width="260" /><br />
      <sub><b>Audio &amp; Controls</b> — Recording, Alerts &amp; Volume/Power Shortcuts</sub>
    </td>
    <td align="center">
      <img src="public/assets/aistudio/screenshot_3_622c4964.png" alt="Shield Tab - JSON Backup and Restore, Blocked List, and Blocked Call History" width="260" /><br />
      <sub><b>Backup &amp; Rules</b> — JSON Export/Restore, Blocked List &amp; History</sub>
    </td>
  </tr>
  <tr>
    <td align="center" colspan="3">
      <img src="public/assets/aistudio/screenshot_4_b14862ab.png" alt="Blocked List Screen - Exact Phone Numbers and Prefix Series Manager" width="260" /><br />
      <sub><b>Blocked List</b> — Manage Exact Numbers &amp; Spam Prefix Series</sub>
    </td>
  </tr>
</table>

---

## ✨ Features

### 📞 Smart Dialer & In-Call Experience
- **Home & Call History Feed:** Filter recent calls by **All**, **Incoming**, **Outgoing**, or **Missed**, search contacts and call logs simultaneously with anywhere-inside-string substring matching, and manage entries quickly with **swipe-to-delete** and **swipe-to-block** gestures.
- **Contact Details & Recent History:** Tapping any recent call or contact opens a Google Phone–style Contact Details screen with quick actions (**Call**, **Text**, **Copy**, **Block/Unblock**, **Edit/Add Contact**, and **Share**), full contact info (all saved numbers, emails, and organization), spam/category badges, and an expandable **Recent** call history log with incoming/outgoing/missed stats at the bottom.
- **Unknown Caller Auto-Categorization:** Automatically tags unknown numbers based on interaction frequency (e.g., *Frequent Caller*, *Potential Business*, *One-time Contact*) alongside on-device spam risk analysis.
- **Quick Keypad & Suggestions:** Numeric dialpad placed prominently above live smart caller suggestions drawn from contacts and recent history.
- **Custom Lockscreen In-Call UI & Hardware Controls:** Full-screen `InCallActivity` featuring animated **swipe-up Answer and Reject sliders**, mute, speakerphone, hold, DTMF keypad, in-call recording controls, live **Carrier Spam Alert** and **Ringer Silenced** status pills, and hardware shortcuts to **silence the ringer with the Volume buttons** and **reject incoming calls with the Power button** (configurable in Shield settings).

### 🛡️ Layered Call Protection & Screening
- **Custom Blocked List & Prefixes:** Manually add exact phone numbers or number prefixes (with one-tap common telemarketer series chips) stored in Room and evaluated in real time by `PrefixCallScreeningService` before your phone rings.
- **Multi-Layer Spam Blocker:**
  - **Carrier-Reported Spam Calls (Block or Silence):** Detects incoming calls flagged by your carrier via Telecom CNAP labels (such as *Spam Likely*, *Scam Likely*, *Potential Spam*, *Fraud Risk*, *Telemarketer*, *Robocall*, or *Nuisance Likely*) or carrier/IMS call extras across both `PrefixCallScreeningService` and `CallGuardInCallService` (including late CNAP updates while ringing). Choose whether to **Block Call** (auto-reject and log) or **Silence Call** (mute ringtone & vibration and display a **Carrier Spam Alert** badge on screen), while automatically protecting saved contacts.
  - Auto-block common telemarketer and toll-free series (`+91140`, `+1800`, `+1888`, `+1877`).
  - Reject spoofed calls failing **STIR/SHAKEN** carrier verification (Android 11+).
  - Block private, restricted, or hidden caller IDs.
  - Optional global **Silence Instead of Reject** mode and contacts-only **Do Not Disturb** mode.
- **7-Day Blocked Summary:** Interactive bar chart tracking blocked calls over the last 7 days, daily peak, and active rule count, plus a full exportable Blocked Call History log.
- **Background Stability:** Guided battery optimization exclusion flow (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) to keep call screening and call recording reliable when the screen is locked.

### 🎙️ Call Recording & On-Device Summarization
- **Local `.m4a` Call Recording:** Record incoming and outgoing calls locally (manual toggle or auto-record) with built-in async audio playback.
- **100% On-Device Conversation Summaries:** Decodes recorded audio locally via `MediaExtractor`/`MediaCodec` for voice-activity metrics, runs offline Android 13+ `SpeechRecognizer` when available, and applies local extractive NLP to generate summaries, action items, and topic tags—never uploading audio to any server.

> **Disclaimer:** Call recording laws vary by jurisdiction—please comply with all applicable local laws and obtain consent from all parties before recording any call.

### 💾 Backup, Privacy & Personalization
- **Local JSON Backup & Restore:** Export and restore your Blocked Numbers & Prefixes, Call & Shield Settings (including carrier-spam rules and hardware call button shortcuts), Blocked Call History, and optional Contact List via a local `.json` file.
- **Material You Dynamic Color:** Adapts automatically to your Android 12+ wallpaper color palette with full dark/light theme and edge-to-edge support.
- **Zero-Network Privacy:** Declares **no `INTERNET` permission** in `AndroidManifest.xml`—every rule, recording, summary, and log stays strictly on your device.

---

## 🏗️ Architecture & Tech Stack

- **Language:** Kotlin (`2.4.21`) + Coroutines & Flow
- **UI:** Jetpack Compose (Material Design 3, Material You Dynamic Color, Compose Compiler stability configuration)
- **Architecture:** MVVM with unidirectional `StateFlow` UI state and off-main-thread analytics pipelines (`Dispatchers.Default` / `Dispatchers.IO`)
- **Telecom Integration:**
  - `CallGuardInCallService` (`InCallService`) & `CallSessionManager` for full dialer ownership, screening-to-dialer silence handoff, and late CNAP carrier-spam enforcement
  - `PrefixCallScreeningService` (`CallScreeningService`) & `CarrierSpamDetector` for real-time spam, carrier-spam, and prefix screening
- **Persistence:**
  - **Room** (`2.7.0` with KSP) for blocked prefixes/numbers, blocked call logs, and call recordings
  - **Jetpack DataStore Preferences** (`1.1.7`) for shield, carrier-spam action, audio, alert, and hardware call button settings
- **Release Optimization:** R8 code minification (`isMinifyEnabled = true`), resource shrinking (`isShrinkResources = true`), WebP drawables, and Android App Bundle language/density/ABI splits.

---

## 📋 Requirements

- **JDK:** JDK 21 (Temurin 21 recommended)
- **Android SDK:** Compile SDK `36`, Target SDK `36`, Min SDK `24` (Android 7.0+)
- **Android Gradle Plugin:** `9.1.1`

---

## 🚀 Getting Started & Building from Source

### 1. Clone the Repository

```bash
git clone https://github.com/sunnyygautam/callguard.git
cd callguard
```

### 2. Generate the Local `debug.keystore`

The debug build configuration expects a `debug.keystore` file in the project root directory. Generate it once using `keytool` (update the `-keystore` path to match your local project directory if needed):

```bash
keytool -genkeypair -v -keystore "D:\Android Studio\Projects\CallGuard\debug.keystore" -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -storepass android -keypass android -dname "CN=Android Debug,O=Android,C=US"
```

### 3. Build & Run Using Android Studio

1. **Open the project:** Launch **Android Studio**, choose **File → Open…**, and select the cloned `callguard` root folder.
2. **Verify Gradle JDK & Android SDK:**
   - Open **Settings / Preferences → Build, Execution, Deployment → Build Tools → Gradle** and ensure **Gradle JDK** is set to **JDK 21** (e.g., Temurin 21 or JetBrains Runtime 21).
   - Open **Tools → SDK Manager** and verify **Android SDK Platform 36** is installed.
3. **Sync Gradle:** Wait for Android Studio to finish syncing dependencies (or click **File → Sync Project with Gradle Files**).
4. **Run on a Device or Emulator:**
   - Connect a physical Android device (with USB Debugging enabled) or start an Android Virtual Device (API 24+).
   - Select the `app` run configuration in the top toolbar and click **Run (▶)**.
5. **Build a Debug APK (Optional):**
   - Choose **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
   - The generated APK will be located at `app/build/outputs/apk/debug/app-debug.apk`.

### 4. Build & Test from the Command Line

1. **Ensure your Android SDK is configured:**
   Make sure `ANDROID_HOME` or `ANDROID_SDK_ROOT` points to your local Android SDK installation.
2. **Build the Debug APK:**
   ```bash
   gradle :app:assembleDebug
   ```
   The generated APK will be located at:
   `app/build/outputs/apk/debug/app-debug.apk`
3. **Run Unit Tests:**
   ```bash
   gradle :app:testDebugUnitTest
   ```
4. **Install and Launch (via ADB):**
   ```bash
   gradle :app:installDebug
   adb shell am start -n com.callguard.app/.MainActivity
   ```

---

## ⚙️ Permissions & System Roles

CallGuard requests only the permissions required for its on-device dialer, screening, and recording features:

- **Default Phone / Dialer Role (`ROLE_DIALER`):** Required to handle incoming/outgoing calls and display the custom swipe-up In-Call UI.
- **Caller ID & Spam Role (`ROLE_CALL_SCREENING`):** Required so `PrefixCallScreeningService` can evaluate and block matching numbers/prefixes in real time.
- **Call Log & Contacts (`READ_CALL_LOG`, `WRITE_CALL_LOG`, `READ_CONTACTS`):** Enables recent call history, swipe-to-delete, universal contact search, and contacts-only Do Not Disturb.
- **Phone & Audio (`CALL_PHONE`, `READ_PHONE_STATE`, `ANSWER_PHONE_CALLS`, `MODIFY_AUDIO_SETTINGS`, `RECORD_AUDIO`):** Powers dialing, audio routing, and optional local call recording.
- **Notifications & Battery (`POST_NOTIFICATIONS`, `USE_FULL_SCREEN_INTENT`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`):** Enables lockscreen incoming call alerts, missed/blocked call notifications, and uninterrupted background call screening.

---

## 🤝 Contributing

Contributions are welcome! Whether reporting a bug, proposing a feature, or opening a pull request:

1. Fork the project (`https://github.com/sunnyygautam/callguard/fork`)
2. Create your feature branch (`git checkout -b feature/AmazingFeature`)
3. Commit your changes (`git commit -m 'Add some AmazingFeature'`)
4. Push to the branch (`git push origin feature/AmazingFeature`)
5. Open a Pull Request

---

## 📄 License

Distributed under the **Apache 2.0 License**. See `LICENSE` for more information.
