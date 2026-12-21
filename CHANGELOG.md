# Changelog

## [1.0.0] - 2026-12-21

### Added
- Single-activity Jetpack Compose + Material 3 app with high-contrast UI, large touch targets, dark mode, and landscape/small-screen support.
- English (`en`) and Hindi (`hi`) UI localization with an in-app language toggle and bilingual `README_RESTORE.txt`.
- One-tap emergency backup flow: Home → Permissions (including Android 14+ partial photo access handling) → Foreground Service Progress → Done → Restore instructions.
- Streaming ZIP engine powered by `zip4j` with Zip64 (>4 GB) support, optional AES-256 password encryption, zero-staging memory-efficient streaming, `STORED` media entries, and `DEFLATE` text entries.
- Full Contacts export (`contacts.vcf` via system vCard provider, UTF-8 BOM `contacts.csv`, and `contacts_readable.txt`).
- Date-organized `Photos/` and optional `Videos/` layout (`YYYY/MM-MonthName/`, `Screenshots/`, `Undated/`) with filename sanitization, duplicate renaming, and preserved modified timestamps.
- Export options: Storage Access Framework (`ACTION_CREATE_DOCUMENT`) for USB OTG/SD/Downloads, one-tap `MediaStore.Downloads` (Android 10+), and `FileProvider` share sheet.
- JUnit unit tests for ZIP pathing, filename sanitization, duplicate handling, CSV escaping, and `backup_info.txt` generation.
- GitHub Actions workflow (`build-apk.yml`) that runs unit tests, builds debug & release APKs with automatic fallback signing, checks for zero `INTERNET` permission, uploads artifacts, and publishes GitHub Releases on `main`.
