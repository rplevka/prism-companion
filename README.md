# PhotoPrism Companion

One-way Android uploader for PhotoPrism.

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

## Scope

- One-way copy only. No mirror, move, delete, or archive modes.
- SMB2/3 destination.
- Per-device folder under `_incoming`.
- Local SQLite ledger.
- Optional ledger backup to `_state/<device>/ledger.db`.
- WorkManager scheduling, Wi-Fi and charging constraints.
- PhotoPrism import/index trigger is a later phase.

## License

MIT.
