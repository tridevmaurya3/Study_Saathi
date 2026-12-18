# Smart Backup & Restore

## Backup destinations
- Firebase Cloud: study database, app-owned preferences, structured OCR, derived diagram crops and small profile images. Original scanned PDFs and page images, as well as raw note document attachments, are not transmitted through this backup. No device-specific original scan paths are uploaded. The existing cloud payload/chunk limits apply: if exceeded, backup fails explicitly rather than dropping content.
- Local / Google Drive full ZIP: one manifest and checksummed files. Original images and available stored book files, linked note attachments and profile photos are included. Generated share PDFs can be rebuilt from recovered original pages. Existing old JSON backups are still readable.
- Daily Google Drive: requires verified Study Saathi account with matching Google account on the Android device. In the Firebase project's Google Cloud console enable Google Drive API and verify the Android OAuth client (application ID and signing SHA-1). Consent is requested once with only drive.file scope. No API key or Google OAuth token is stored in the archive. WorkManager enqueues daily after the initial run, subject to network, battery and Android scheduling. Backup Now queues an immediate job. Disconnecting the switch stops new work; previously uploaded files are retained. Google Drive API configuration and a signed Android device are required for live testing. Files are private in the user's Drive by default, not password-encrypted.

## Restore modes
- Smart Merge default: existing records are retained, newer confidently matched records are updated; legacy preference keys without reliable timestamps are kept if already present. Ambiguous identity/ID conflicts stop the database transaction; they are not silently remapped.
- Restore Missing Scans: recover only missing matching file assets; no OCR or other study record overwrite. A repeated restore skips already existing files. Chapter storage cards link directly to this mode.
- Full Replace requires additional confirmation and a safety snapshot; unavailable while Family Workspace synchronization is active.

A full archive is bound to the verified account when created while signed in. Legacy backups lack this binding and still require user confirmation. Checksum checks prevent corrupted assets from being installed; arbitrary ZIP paths are rejected. No previous Drive files are automatically deleted.

## Tests
BackupArchiveTest exercises ZIP content round-trip, compact cloud content, path traversal rejection, scan-only restoration preserving current OCR, repeated recovery, and rejection of modified file bytes. Run `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:connectedDebugAndroidTest` on an Android SDK environment. A live 24h Drive schedule and restore through the Google Drive document provider should be verified with a dedicated test account and disposable fixture records before relying on the feature as the only backup.
