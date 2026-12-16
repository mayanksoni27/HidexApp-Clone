# 🔐 Hidex App

**An encrypted vault for Android** that hides your photos, videos, documents, contacts, notes and links behind a PIN, fingerprint, or even a working calculator. Everything is encrypted on your phone. There are no ads, no accounts and no analytics.

[![Download](https://img.shields.io/badge/Download-latest%20APK-2ea44f?style=for-the-badge&logo=android)](https://github.com/mayanksoni27/HidexApp/releases/latest)

> **Install:** download `app-release.apk` from the [latest release](https://github.com/mayanksoni27/HidexApp/releases/latest), allow *"Install unknown apps"* when Android asks, and open it. Updates later install **over** the old app and keep all your data (see [Updating](#-updating-without-losing-data)).

## 📸 Screenshots

> These images are UI previews that illustrate each screen. Replace the files in [`screenshots/`](screenshots) with real phone screenshots any time (same file names). To take them, turn off **Settings → Block screenshots** first.

| Dashboard | Video player | Calculator disguise | Choose your app icon |
|:--:|:--:|:--:|:--:|
| <img src="screenshots/dashboard.png" width="200"> | <img src="screenshots/video_player.png" width="200"> | <img src="screenshots/calculator.png" width="200"> | <img src="screenshots/icon_picker.png" width="200"> |
| Everything in one place: photos & videos, documents, contacts, notes, links and a Bin that empties itself after 30 days. | Speed 0.25x–3x, rotate, aspect/zoom, loop, mute, brightness & volume swipes, ±10 s, previous/next, control lock. | A real scientific calculator with history and memory. Type your PIN and press **=** to open the vault. | Pick one of 6 disguises (or hide the icon) and preview it on a home screen before applying. |

## ✨ What it can do

**🔒 Locking & disguise**
- 4–6 digit PIN with a security question for recovery, plus fingerprint / face unlock
- **Calculator disguise:** a full scientific calculator (sin/cos/tan, logs, powers, factorial, DEG/RAD, history, memory). Your PIN + `=` opens the vault. Long-press **AC** to reset a forgotten PIN
- **8 app-icon options:** Hidex, Calculator, Notes, Clock, Weather, Compass, Files, or **Hidden** (open by dialing `*#*#7777#*#*`). A live home-screen preview shows how it will look before you apply
- **Decoy vault:** a second PIN opens an empty dummy vault
- **Intruder selfie:** silent front-camera photo after 3 wrong PINs
- **Shake to lock** with 3 sensitivity levels and a live test screen
- Auto-lock when minimized (immediately, 15 s, 30 s, 1 min or 5 min)
- **Block screenshots** switch (on by default, also hides the recent-apps preview)

**🖼 Photos & videos**
- Import from the gallery and optionally delete the originals; **private camera** saves straight into the vault
- Grid (4 / 3 / 2 columns) or list view, filters (photos, videos, favorites), search
- **Sorting:** date (newest/oldest), name (A–Z / Z–A), size (largest/smallest), type
- Multi-select, favorites ⭐, bulk export / delete with **Undo**
- Swipe-through photo viewer with pinch-zoom, rotate, slideshow, info
- **Photo editor:** crop (1:1, 4:3, 3:4, 16:9, 9:16), rotate, flip, brightness / contrast / saturation and 8 filters. Save as a copy or replace the original
- **Video player:** speed, rotate, zoom / aspect modes, loop, mute, ±10 s (buttons and double-tap), brightness & volume swipes, previous / next, control lock

**📄 Documents · 👥 Contacts · 🗒 Notes**
- Hide any file type (PDF, ZIP, APK, DOCX, audio…), filter by type, rename, export back to Downloads
- Private contacts: import from the phonebook, call / SMS / email, favorites, A–Z sections
- Encrypted notes with colors, pinning, checklists (☐ / ☑), search and sorting

**🔗 Links & Notes folder**
A private folder (right below the Bin) for your own entries: developer name, **UPI ID** (tap to pay), website, GitHub, Telegram, phone, email or any text, with quick-add presets.

**🗑 Bin** – deleted items stay for 30 days, then disappear. Restore one or all at any time.

**☁ Backup & restore**
Make one **encrypted backup file** (AES-256, password you choose) containing all files, notes, contacts and links. Save it anywhere the system file picker allows, including **Google Drive**, so it is tied to your Google account while Google only ever sees an unreadable file. Restore on any phone; restoring twice never creates duplicates.

**⬆ App updates**
*Settings → App updates* checks GitHub for a newer release and opens the download.

## 🔄 Updating without losing data
Releases are signed with one fixed key. When you download a newer APK Android shows **Update** (not *Install*) and keeps your vault, settings and files. Always make a backup first for peace of mind.

## 🛡 How your data is protected
| What | How |
|---|---|
| Files, photos, videos | AES-256-GCM (AndroidX `EncryptedFile`) |
| Names, notes, contacts, links | AES-256-GCM with a non-exportable Android Keystore key |
| PIN & answers | salted PBKDF2-HMAC-SHA256 in `EncryptedSharedPreferences` |
| Backups | AES-256-GCM, key from PBKDF2 (150 000 rounds) of your password; every 256 KB chunk is authenticated |
| Network | Only the manual "Check for updates" button talks to the internet (one request to the public GitHub API). No personal data is sent |

Good to know: the vault is on-device. If you lose the phone or reinstall the app without a backup, the data cannot be recovered. A hidden icon relies on the dialer code `*#*#7777#*#*`, which some phones block, so test it first.

## 🛠 Build it yourself
- **GitHub Actions:** push to `main` → the *Build APK* workflow produces `app-release` under *Actions → run → Artifacts*. Publishing a **Release** attaches the APK to it automatically.
- **Android Studio:** open the folder, JDK 17, run. Or `./gradlew assembleDebug`.

### One-time signing setup (so updates install over each other)
1. Create a keystore (or use the one generated for you) and add four repository secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` (*Settings → Secrets and variables → Actions*).
2. Keep the keystore file safe. Without it you can never ship an update that installs over the old one.
3. Raise `versionCode` / `versionName` in `app/build.gradle.kts` for every new release.

## 🧱 Tech
Kotlin · Jetpack Compose (Material 3, Material You) · MVVM + clean layers · Room · AndroidX Security Crypto · Biometric · Media3 / ExoPlayer · CameraX. Min SDK 26 · Target SDK 34.

## 🇮🇳 Hinglish quick guide
1. Release page se `app-release.apk` download karo aur install karo.
2. Pehli baar PIN + security question set karo.
3. Photos / videos / files import karo, original delete karne ka option aayega.
4. **Settings → Backup & restore** se Google Drive par encrypted backup rakho.
5. Naya version aaye to **Settings → App updates** se check karo. Purana app delete karne ki zarurat nahi.
