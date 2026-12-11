# PhotoPrism Companion — Design

## Intent

Replace general-purpose sync clients with a small, specialized Android app that
uploads photos and videos from one or more local folders to a PhotoPrism import
inbox over SMB2/3.

The core failure this app fixes: after PhotoPrism imports a file, the remote
copy disappears from the inbox. A normal sync client treats that as a missing
target and uploads the file again. This app remembers what it uploaded and
skips unchanged source files even when the remote copy is gone.

## Goals

- One-way upload only: source folder to `_incoming/<device>`.
- Per-file ledger that survives app restarts and remote file deletion.
- Upload only when a source file is new or changed.
- Keep original filenames.
- Schedule background sync with WorkManager.
- Backup the ledger to `_state/<device>/ledger.db`, outside PhotoPrism's
  originals and import roots.
- Restore the ledger from that backup after reinstall.
- Work with multiple devices, each with its own device name.
- Optional future trigger for PhotoPrism import and index.

## Non-goals

- Mirror, move, archive, delete, or two-way sync.
- Running an SMB server on the phone.
- DSLR/card ingest; that stays a laptop workflow for now.
- Modifying PhotoPrism or SMBSync2.
- Uploading PhotoPrism thumbnails or sidecars.

## Constraints

- Android minSdk 26, target current stable SDK.
- Kotlin + Jetpack Compose.
- SMB2/3 via SMBJ.
- Local state via Room/SQLite.
- Source folders selected with Storage Access Framework; no broad
  `MANAGE_EXTERNAL_STORAGE`.
- SMB password and optional PhotoPrism credentials in encrypted storage, never
  in the ledger.
- Ledger backup is a consistent SQLite snapshot, not a live WAL file copy.

## Architecture

```
app/
  ui/            Compose screens: Home, Sources, Destination, Schedule, Logs
  data/
    ledger/      Room entities, DAO, snapshot/restore
    smb/         SMBJ connection and upload/download wrapper
    prefs/       Encrypted preferences for credentials
  sync/
    scanner/     SAF file enumeration and metadata
    engine/      compare ledger, upload, update ledger
    worker/      WorkManager job, constraints, notifications
```

## Ledger

Table `upload_history`:

- `localPath` TEXT primary key
- `size` INTEGER
- `mtime` INTEGER
- `sha1` TEXT nullable
- `remotePath` TEXT
- `deviceName` TEXT
- `uploadedAt` INTEGER
- `status` TEXT (`uploaded`, `failed`)
- `lastError` TEXT nullable

A file is skipped when a row exists for the same `localPath`, `size`, and
`mtime`, with status `uploaded`. A changed size or mtime forces a new upload.
SHA1 is optional for diagnostics and future cross-device dedupe.

## Sync algorithm

1. Enumerate selected source folders.
2. Filter to supported photo/video extensions.
3. For each file, read size and mtime.
4. If the ledger has a matching unchanged entry: skip.
5. Upload to `_incoming/<device>/<relative-path>` via SMB temporary file then
   rename.
6. On success, upsert ledger as `uploaded`.
7. On failure, upsert as `failed` with the error; retry next run.
8. After a successful run, write a SQLite snapshot and upload it to
   `_state/<device>/ledger.db.tmp`, then rename to `ledger.db`.
9. On first run with an empty local ledger, download the remote ledger and
   import it before scanning.

Remote disappearance is irrelevant: the ledger row is the source of truth.

## State backup

The ledger backup lives in `media/_state/<device>/ledger.db`, outside both
`Pictures` and `_incoming`. PhotoPrism never scans or imports it, so it cannot
delete it, rename it, or log errors about it.

The app creates the snapshot with SQLite `VACUUM INTO` or the backup API, then
uploads the snapshot. It never uploads the live database or WAL files.

## UI

- **Home:** pending count, last sync, last error, one-tap Sync.
- **Sources:** SAF folder picker, include/exclude extensions.
- **Destination:** SMB host, port, share, path, domain, username, password,
  device name, test connection.
- **Schedule:** manual, daily, or periodic; Wi-Fi and charging options.
- **Logs:** per-file results, failures, ledger backup status.
- **Advanced:** clear upload history, restore ledger from NAS.

## PhotoPrism trigger (phase 2)

Preferred: a small authenticated NAS webhook that runs `photoprism import` and
`photoprism index`. The app calls it after a successful upload batch.

Fallback: leave the existing importer (15 min) and index (1 h) schedules in
place. The app works without any PhotoPrism API credentials.

Do not store the PhotoPrism admin password on the phone unless the user
explicitly enables the trigger and accepts that tradeoff.

## Testing

- Unit tests for ledger skip/update/restore.
- Unit tests for changed size/mtime causing re-upload.
- SMB wrapper integration test against a local SMB server or mocked interface.
- Manual end-to-end: upload, let PhotoPrism import, delete remote inbox copy,
  sync again, verify no re-upload.
- Reinstall test: restore ledger from `_state`, verify no re-upload.
- Multi-device test: two device names do not share paths or conflict.

## Security

- SMB credentials in EncryptedSharedPreferences.
- No credentials in the ledger or logs.
- Optional trigger uses a shared token, not the PhotoPrism admin password.
- App is LAN-only by default; no cloud dependency.
