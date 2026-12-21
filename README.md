# Rescue Backup

**Rescue Backup** is a simple, one-purpose emergency Android backup app built for non-technical, stressed, or elderly users. Open the app, tap **Start Rescue**, allow permissions, and save all your **Contacts** and **Photos** (and optionally **Videos**) into **one organized ZIP file** that you can keep on a laptop, computer, or USB pendrive.

> **100% Offline Privacy Guarantee:** Rescue Backup does **not** declare the `INTERNET` permission. It has no Firebase, no analytics, no ads, and no crash-reporting SDKs. Your data **never leaves your phone**.

---

## Screenshots

_Placeholder — add screenshots from a real device here:_

| Home | Permissions | Progress | Done |
| --- | --- | --- | --- |
| _TBD_ | _TBD_ | _TBD_ | _TBD_ |

---

## Download the APK

You can download ready-to-install APKs directly from GitHub:

1. **GitHub Releases (recommended on your phone):** Open the [Releases](../../releases/tag/latest) page and download `RescueBackup-release.apk`.
2. **GitHub Actions artifacts:** Open the [Actions](../../actions) tab, click the latest green **Build Rescue Backup APK** run, and download `RescueBackup-APKs` (retained for 30 days).

## How to Install the APK

1. Download `RescueBackup-release.apk` on your Android phone.
2. Tap the downloaded file to install.
3. If prompted, tap **Settings** and turn on **Allow from this source** ("Install unknown apps") for your browser or Files app.
4. **Google Play Protect notice:** Because this app is not distributed through the Google Play Store, Play Protect may show a warning ("Unrecognized app" or "Unsafe app blocked"). If you downloaded it from this trusted repository, choose **More details → Install anyway**.

---

## How to Use

1. Open **Rescue Backup** (toggle **EN / हिंदी** in the top-right corner if needed).
2. Keep **Contacts** and **Photos** checked. Leave **Videos** off unless you have plenty of free storage.
3. *(Optional)* Turn on **Protect ZIP with password** to encrypt the ZIP with **AES-256**. **Warning:** If you forget the password, the ZIP cannot be recovered.
4. Tap the big **Start Rescue** button.
5. Grant the requested permissions:
   - On Android 14+, if you choose **Select photos** (partial access), the app will warn you and offer **Open Settings** so you can switch to **Allow all**.
6. Wait while the foreground service builds the ZIP (you can switch apps or lock the screen; progress continues in the notification).
7. On the **Backup Ready!** screen:
   - **Download backup (ZIP):** Opens the system picker (Storage Access Framework) so you can save to a **USB OTG pendrive**, SD card, or any folder.
   - **Save to Downloads:** One-tap copy to your Downloads folder (Android 10+).
   - **Share:** Opens the Android share sheet (Drive, WhatsApp, email, Bluetooth, Nearby Share, etc.).
   - **Delete temporary backup:** Frees up space after you have saved a copy elsewhere. Old temp files are also cleaned up automatically on next launch.

## Backup ZIP Structure

File name: `RescueBackup_YYYY-MM-DD_HHmm.zip`

```text
RescueBackup_YYYY-MM-DD_HHmm.zip
├── README_RESTORE.txt          (English & Hindi restore guide)
├── backup_info.txt             (Date, device, Android version, counts, skipped files)
├── Contacts/
│   ├── contacts.vcf            (All contacts in standard vCard format)
│   ├── contacts.csv            (UTF-8 with BOM for Excel + Hindi names)
│   └── contacts_readable.txt   (Human-readable name & phone list)
└── Photos/                     (Videos/ uses the same layout if enabled)
    ├── 2024/
    │   ├── 01-January/
    │   └── 02-February/
    ├── 2025/...
    ├── Screenshots/
    └── Undated/
```

## How to Restore

1. Copy the ZIP file to a laptop, computer, USB pendrive, or your new phone.
2. Extract (unzip) it:
   - **Windows:** Right-click → **Extract All**.
   - **Mac:** Double-click the ZIP.
   - **Android:** Open in Files app → **Extract**.
   - If password-protected (AES-256), use **7-Zip** or **WinRAR** on a computer.
3. **Contacts:** Open `Contacts/contacts.vcf` on the new phone and choose **Import**.
4. **Photos & Videos:** Copy the `Photos/` folder (and `Videos/` if included) into `Pictures/` or `DCIM/` on your new phone. Your gallery app will show them automatically.

---

## Technical Decisions & Notes

- **Stack:** Kotlin, Jetpack Compose + Material 3, single-activity (`AppCompatActivity` for seamless API 24–35 per-app EN/Hindi language switching), MVVM (`MainViewModel` + `StateFlow`), foreground service (`dataSync`).
- **Min / Target / Compile SDK:** `24` / `35` / `35`, JDK 17, AGP `8.7.3`, Kotlin `2.0.21`, Gradle `8.11.1`, Compose BOM `2024.12.01`.
- **Zip64 & Streaming:** Uses `zip4j:2.11.5` to stream directly from content URIs into a single ZIP without duplicating files in a staging folder. Supports archives larger than 4 GB and optional AES-256 encryption.
- **No-recompression for media:** Images and videos are stored using `STORED` (level 0) when their exact file size is known from the `AssetFileDescriptor`; for unknown-length streams, `DEFLATE` with `NO_COMPRESSION` (level 0) is used so zip4j streams safely without buffering. Text files use normal `DEFLATE` compression.
- **CI Verification:** The GitHub Actions workflow runs `testDebugUnitTest`, builds both debug and release APKs, and verifies with `aapt2` that `android.permission.INTERNET` is absent from the release APK.

## Known Limitations

- Requires enough free internal/app-specific storage to temporarily hold the generated ZIP before copying it to an external USB drive or Downloads.
- Some Android OEMs restrict access to certain system-protected folders or SIM contacts depending on the vendor Contacts provider.
- Password-protected AES-256 ZIPs cannot be opened by the built-in Windows Explorer ZIP viewer; use 7-Zip or WinRAR instead.
- If a photo/video cannot be read (e.g., cloud-only placeholder or corrupted file), it is skipped and listed in `backup_info.txt`.

## Planned (Out of Scope for v1)

- SMS & MMS backup
- Call log backup
- WhatsApp media/database helpers
- App data backup
- Cloud upload integrations
- Automatic scheduled backups
- In-app restore wizard

---

## Building Locally

```bash
./gradlew testDebugUnitTest assembleDebug
```

No special setup is needed; the Gradle wrapper (`gradlew`, `gradlew.bat`, and `gradle/wrapper/gradle-wrapper.jar`) is committed in the repository.

## Optional Release Signing Secrets

By default, GitHub Actions generates a one-time keystore inside the runner so builds **always** produce an installable `RescueBackup-release.apk`. However, future builds will not be update-compatible unless you add persistent signing secrets under **Settings → Secrets and variables → Actions**:

| Secret | Description |
| --- | --- |
| `KEYSTORE_BASE64` | Base64-encoded `.jks` keystore file (`base64 -w 0 release.jks`) |
| `KEYSTORE_PASSWORD` | Password for the keystore |
| `KEY_ALIAS` | Alias of the signing key inside the keystore |
| `KEY_PASSWORD` | Password for the signing key |
