# Tik-Bible

**Tik-Bible** is a free, offline-first Android phone application (Kotlin + Jetpack Compose) that pauses selected social media apps each day until the user completes their scheduled Bible reading.

- Zero ads, zero subscriptions, zero accounts, zero analytics or tracking.
- Works 100% offline, including in airplane mode.
- Bundled translations:
  - **አማ54 (1954 ዓ.ም / 1962 NT, `amh1962_nt.db`)** — Copyright © 1962, 2003 United Bible Societies (with kind permission of the Bible Society of Ethiopia; non-commercial use notice included in-app).
  - **Berean Standard Bible (`bsb.db`)** — Full Old & New Testament, Public Domain (CC0).
  - **King James Version (`kjv.db`)** — Full Old & New Testament, Public Domain.
  - **World English Bible (`web.db`)** — Full Old & New Testament, Public Domain.
- Licensed under **MIT** for the application source code only (`LICENSE`). Scripture texts retain their respective licenses.

---

## Project Setup & Importing Translations

1. **Android Studio / Gradle**:
   - Open the project root in Android Studio (AGP 9.1.1, Kotlin 2.4.21, compileSdk 36, minSdk 24).
   - Sync Gradle and build with `./gradlew assembleDebug` (or `./gradlew testDebugUnitTest`).
2. **Importing New USFM Translations (Zero Code Changes)**:
   - Place `.usfm` files or a `.zip` archive (e.g., licensed Amharic 1962 Old Testament, KJV, or BSB) anywhere on disk and run:
     ```bash
     python3 tools/usfm_to_sqlite.py \
       --input path/to/translation_usfm.zip \
       --output app/src/main/assets/bibles/your_translation.db \
       --id "your_id" \
       --name "Display Name" \
       --short-name "CODE" \
       --language "am" \
       --copyright "Full Copyright Statement" \
       --license-notice "Full License Notice" \
       --strict
     ```
   - `BibleDatabaseManager` automatically discovers every `.db` file in `app/src/main/assets/bibles/`.
   - Run the importer validation tests:
     ```bash
     python3 -m unittest discover -s tools -p "test_*.py" -v
     ```

---

## Building & Running

- **Debug APK**: `./gradlew assembleDebug`
- **Release AAB (Play Store)**: Configure signing env vars (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) and run `./gradlew bundleRelease`.
- **Optional Support Link Flag**:
  - `BuildConfig.ENABLE_SUPPORT_LINK` is `false` by default in `app/build.gradle.kts` to avoid Google Play Payments policy review friction on external donation links. Flip to `true` only for compliant or non-Play builds.

---

## Deploying the Firebase NASV Proxy (Production)

`API_BIBLE_KEY` is intentionally **not** bundled into the Android APK. All Amharic NASV (`1e917eb2e5eb39ef-01`) requests are routed through Firebase Cloud Functions v2 (`functions/`) protected by **Firebase App Check** and **Google Cloud Secret Manager**, and cached once in memory + server-only Firestore (`nasv_cache`) plus each device's local JSON cache so API.Bible is called at most once per chapter globally.

1. Enable the **Blaze** plan on your Firebase project (`gen-lang-client-0244018715`) and register **App Check** (reCAPTCHA / Play Integrity for release; debug token for preview).
2. Store your real API.Bible key in Secret Manager:
   ```bash
   firebase functions:secrets:set API_BIBLE_KEY
   ```
3. Install dependencies, compile TypeScript, and deploy the callable proxy:
   ```bash
   npm --prefix functions install
   npm --prefix functions run build
   firebase deploy --only functions
   ```

---

## Google Play Console Declarations

When publishing to Google Play, prepare the following declarations:

1. **`PACKAGE_USAGE_STATS` & `SYSTEM_ALERT_WINDOW`**:
   - Core App Functionality: On-device digital wellbeing / distraction-blocking guard that checks foreground app launches locally in memory to display a reading prompt overlay until the user finishes their self-selected daily Bible reading.
2. **`QUERY_ALL_PACKAGES`**:
   - App Functionality (User-initiated app selection): Used exclusively to list launchable social media apps on the user's device so the user can choose which apps to pause. Phone dialers and System Settings are strictly excluded.
3. **`FOREGROUND_SERVICE_SPECIAL_USE`**:
   - Declared in `AndroidManifest.xml` with `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`: active only while today's reading goal is incomplete and blocking is enabled; stops automatically once unlocked.
4. **Data Safety**:
   - No data collected or shared with third parties; 100% offline on-device storage.

---

## Real-Device Verification Checklist (Cannot Be Verified Headlessly)

Because app blocking, overlay rendering, OEM battery killers, and reboot persistence require Android OS system services on a physical phone, verify the following on real hardware (e.g., Pixel, Samsung, Xiaomi):

1. Complete onboarding and grant **Usage Access**, **Display Over Other Apps**, **Notifications**, and set Battery to **Unrestricted**.
2. Open a selected social app (e.g., YouTube, Instagram, Telegram) -> verify the Tik-Bible block screen appears immediately and **Read today's passage** opens the Reader.
3. Verify Phone Dialer and Android Settings are never blocked.
4. Scroll to the end of today's passage, wait for the text-length reading timer, tap **Done** -> verify selected apps open freely.
5. Do **not** open Tik-Bible; wait past the configured **Reset Time** (or reboot the phone) -> verify blocked apps lock again automatically.
6. Toggle **Airplane Mode** -> verify reading, search, bookmarks, highlights, and completion work offline.
