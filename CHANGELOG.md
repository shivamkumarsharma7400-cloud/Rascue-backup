# Changelog

## [1.3.0] - 2026-12-21

### Added
- **Audio & Recordings backup** (`Audio/YYYY/MM-MonthName/` with `READ_MEDIA_AUDIO` on Android 13+).
- **Documents backup** (`Documents/` via multi-select SAF picker for PDF, Office, TXT, CSV, and other files without needing `MANAGE_EXTERNAL_STORAGE`).
- **Selective Album Picker (`Select / Skip Albums`):** Choose exactly which Photo/Video folders to include or skip (e.g., keep `Camera`, skip `Stickers`/`GIFs`) with per-album counts, sizes, and `Select All` / `Skip All` shortcuts.
- **Low Battery Safety Warning:** Alerts the user if battery level is under 15% before starting a large backup.

## [1.2.0] - 2026-12-21

### Added
- **Dual backup modes:** `ZIP Archive` (Zip64, AES-256 optional, `fsync()` + EOCD integrity verification) and `Direct Folder` (streams directly to USB OTG / SD card / folder with zero extra phone storage).
- **1 MB I/O buffer** across backup engine and SAF exporter for faster flash/USB writes.
- **WhatsApp Chats (text `.txt` only):** Parses exported Android/iOS chat files into `WhatsApp_Chats/raw/`, Excel-ready UTF-8 BOM `parsed/*.csv`, and `chats_index.txt`.
- **Activity Reports (`Activity_Reports/`):** Device specs, CPU, RAM, Storage, Battery, Display, Local IP, Installed Apps, plus Screen Time & Data Usage when Usage Access is enabled.
- **Minimal Offline Laptop Dashboard (`OPEN_DASHBOARD.html` + `dashboard_data.js`):** Clean pure Black & White theme, 7-digit OTP lock, instant global search, folder filter, real image/video thumbnail previews with click-to-open viewer.
- **7-digit OTP access gate** before launching backups and redesigned SIM/vault adaptive vector app icon.

## [1.0.0] - 2026-12-21

### Added
- Single-activity Jetpack Compose + Material 3 offline Android app (no `INTERNET` permission).
- English (`en`) and Hindi (`hi`) UI localization with in-app toggle and bilingual `README_RESTORE.txt`.
- Contacts export (`contacts.vcf`, UTF-8 BOM `contacts.csv`, `contacts_readable.txt`) and date-organized `Photos/` & `Videos/`.
- JUnit unit tests and GitHub Actions APK build/release pipeline.
