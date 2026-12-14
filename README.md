# Prism Companion

One-way Android uploader that works with PhotoPrism.

It uploads selected local folders to a NAS inbox over SMB2/3, keeps a permanent
local ledger of uploaded files, and never re-uploads a file merely because
PhotoPrism moved it out of the inbox.

## Why

PhotoPrism's importer moves files from the import folder into
`originals/YYYY/MM`. A normal sync client sees the target file disappear and
re-uploads it forever. This app keeps its own upload history, so the remote
file can disappear without triggering a re-upload.

## Target layout

```
/mnt/nas/media/
  _incoming/<device>/     upload inbox, emptied by PhotoPrism import
  _state/<device>/        ledger.db backup, never touched by PhotoPrism
  Pictures/YYYY/MM/       PhotoPrism originals
```

## Device ID

Each install generates a stable ID from `ANDROID_ID` and the app package. Inbox
and state paths default to that ID. To take over an older install's ledger, set
the same device ID under Destination before the first sync. When the local
ledger is empty, the app restores `_state/<device>/ledger.db` and skips files
that the old install already uploaded.

## Scope

- One-way copy only. No mirror, move, delete, or archive modes.
- SMB2/3 destination.
- Per-device folder under `_incoming`.
- Local SQLite ledger.
- Optional ledger backup to `_state/<device>/ledger.db`.
- WorkManager scheduling, Wi-Fi and charging constraints.
- PhotoPrism import/index trigger is a later phase.

## Trademark

PhotoPrism® is a registered trademark of PhotoPrism UG. This project is not
affiliated with, endorsed by, or sponsored by PhotoPrism UG. The name is used
only to describe compatibility. No PhotoPrism logos or brand assets are used.

## License

MIT.
