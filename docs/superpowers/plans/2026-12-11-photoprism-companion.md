# PhotoPrism Companion Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a minimal Android app that uploads selected local media to a PhotoPrism SMB inbox, keeps a permanent upload ledger, and backs that ledger up outside PhotoPrism roots.

**Architecture:** Kotlin + Compose app. Room stores upload history. SMBJ handles SMB2/3. WorkManager schedules uploads. The sync engine only uploads new or changed source files, regardless of whether the remote copy still exists. A SQLite snapshot is uploaded to `_state/<device>/ledger.db`.

**Tech Stack:** Kotlin, Jetpack Compose, Room, WorkManager, SMBJ, EncryptedSharedPreferences, Gradle Kotlin DSL, JUnit.

**Spec:** `docs/superpowers/specs/2026-12-11-photoprism-companion-design.md`

## Global Constraints

- minSdk 26, target current stable SDK.
- Package: `cz.plevka.photoprismcompanion`.
- One-way copy only; no mirror/move/delete.
- Source access via Storage Access Framework only.
- No credentials in the ledger, logs, or crash reports.
- Ledger backup path: `_state/<device>/ledger.db`.
- Upload path: `_incoming/<device>`.
- PhotoPrism originals and import folders are never modified by the app.
- Build must be reproducible with GitHub Actions and a checked-in Gradle wrapper.

## Review Focus

- A source file is unchanged but the remote inbox copy was moved by PhotoPrism: must skip, not re-upload.
- A source file changes size or mtime after upload: must upload again.
- App is reinstalled and ledger is restored from NAS: must not re-upload unchanged files.
- Two devices with different names must not share inbox or state paths.
- SMB upload is interrupted mid-file: no partial file may remain visible as a completed upload.

---

### Task 1: Project scaffold and build

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`
- Create: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/MainActivity.kt`
- Create: `.github/workflows/android.yml`
- Test: `app/src/test/java/cz/plevka/photoprismcompanion/SmokeTest.kt`

**Interfaces:**
- Produces: Gradle project `:app`, application id `cz.plevka.photoprismcompanion`, Compose activity `MainActivity`.

- [ ] **Step 1: Write the smoke test**

```kotlin
class SmokeTest {
    @Test fun packageLoads() = assertTrue(true)
}
```

- [ ] **Step 2: Run the test to verify the scaffold fails**

Run: `./gradlew :app:testDebugUnitTest`
Expected: fails because the Gradle project does not exist.

- [ ] **Step 3: Create the Gradle/Android scaffold**

Create the files above with Compose, Room, WorkManager, and SMBJ dependencies. Add the Gradle wrapper. `MainActivity` renders `Text("PhotoPrism Companion")`.

- [ ] **Step 4: Run the test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 5: Commit**

```bash
git add settings.gradle.kts build.gradle.kts gradle.properties gradle app .github
git commit -m "chore: scaffold Android project"
```

---

### Task 2: Ledger database

**Files:**
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/data/ledger/UploadHistory.kt`
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/data/ledger/UploadHistoryDao.kt`
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/data/ledger/LedgerDatabase.kt`
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/data/ledger/LedgerRepository.kt`
- Test: `app/src/test/java/cz/plevka/photoprismcompanion/data/ledger/LedgerRepositoryTest.kt`

**Interfaces:**
- Produces:
  - `data class UploadHistory(localPath: String, size: Long, mtime: Long, sha1: String?, remotePath: String, deviceName: String, uploadedAt: Long, status: String, lastError: String?)`
  - `fun LedgerRepository.isUploaded(localPath: String, size: Long, mtime: Long): Boolean`
  - `fun LedgerRepository.recordSuccess(localPath: String, size: Long, mtime: Long, remotePath: String, deviceName: String)`
  - `fun LedgerRepository.recordFailure(localPath: String, size: Long, mtime: Long, error: String)`
  - `fun LedgerRepository.clearAll()`

- [ ] **Step 1: Write failing tests**

```kotlin
@Test fun skipsExactMatch() {
    repo.recordSuccess("/a.jpg", 10, 1000, "_incoming/x/a.jpg", "x")
    assertTrue(repo.isUploaded("/a.jpg", 10, 1000))
}

@Test fun changedSizeIsNotUploaded() {
    repo.recordSuccess("/a.jpg", 10, 1000, "_incoming/x/a.jpg", "x")
    assertFalse(repo.isUploaded("/a.jpg", 11, 1000))
}

@Test fun changedMtimeIsNotUploaded() {
    repo.recordSuccess("/a.jpg", 10, 1000, "_incoming/x/a.jpg", "x")
    assertFalse(repo.isUploaded("/a.jpg", 10, 2000))
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests '*LedgerRepositoryTest*'`
Expected: compilation failure, `LedgerRepository` missing.

- [ ] **Step 3: Implement the Room entity, DAO, database, and repository**

Use one table keyed by `localPath`. `recordSuccess` upserts with status `uploaded`. `recordFailure` upserts with status `failed`. `isUploaded` returns true only when path, size, and mtime match and status is `uploaded`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests '*LedgerRepositoryTest*'`
Expected: all pass.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/cz/plevka/photoprismcompanion/data/ledger app/src/test/java/cz/plevka/photoprismcompanion/data/ledger
git commit -m "feat: add upload ledger"
```

---

### Task 3: SMB client wrapper

**Files:**
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/data/smb/SmbConfig.kt`
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/data/smb/SmbClient.kt`
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/data/smb/SmbClientImpl.kt`
- Test: `app/src/test/java/cz/plevka/photoprismcompanion/data/smb/FakeSmbClientTest.kt`

**Interfaces:**
- Produces:
  - `data class SmbConfig(host: String, port: Int, share: String, basePath: String, domain: String, user: String, password: String)`
  - `interface SmbClient { suspend fun test(): Result<Unit>; suspend fun put(local: File, remotePath: String): Result<Unit>; suspend fun get(remotePath: String, local: File): Result<Unit>; suspend fun move(from: String, to: String): Result<Unit>; suspend fun mkdirs(path: String): Result<Unit> }`
  - `class SmbClientImpl(config: SmbConfig) : SmbClient`

- [ ] **Step 1: Write failing fake-client tests**

```kotlin
@Test fun putThenMoveCallsBothOperations() = runTest {
    val fake = FakeSmbClient()
    fake.put(file, "_incoming/x/a.jpg.tmp").getOrThrow()
    fake.move("_incoming/x/a.jpg.tmp", "_incoming/x/a.jpg").getOrThrow()
    assertEquals(listOf("put", "move"), fake.calls)
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests '*FakeSmbClientTest*'`
Expected: compilation failure.

- [ ] **Step 3: Implement `SmbClientImpl` with SMBJ**

Connect with SMB2/3, authenticate, `mkdirs` parents, upload to a `.tmp` remote name, then rename. Never write directly to the final remote name.

- [ ] **Step 4: Run tests and compile**

Run: `./gradlew :app:testDebugUnitTest --tests '*FakeSmbClientTest*'`
Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/cz/plevka/photoprismcompanion/data/smb app/src/test/java/cz/plevka/photoprismcompanion/data/smb
git commit -m "feat: add SMB client wrapper"
```

---

### Task 4: Sync engine

**Files:**
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/sync/SourceFile.kt`
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/sync/MediaScanner.kt`
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/sync/SyncEngine.kt`
- Test: `app/src/test/java/cz/plevka/photoprismcompanion/sync/SyncEngineTest.kt`

**Interfaces:**
- Produces:
  - `data class SourceFile(path: String, relativePath: String, size: Long, mtime: Long, mime: String)`
  - `interface MediaScanner { fun scan(): List<SourceFile> }`
  - `class SyncEngine(ledger: LedgerRepository, smb: SmbClient, deviceName: String)`
  - `suspend fun SyncEngine.sync(files: List<SourceFile>): SyncResult`
  - `data class SyncResult(uploaded: Int, skipped: Int, failed: Int)`

- [ ] **Step 1: Write failing sync tests**

```kotlin
@Test fun skipsRemoteMissingButLedgerUploaded() = runTest {
    ledger.recordSuccess("/a.jpg", 10, 1000, "_incoming/x/a.jpg", "x")
    val result = engine.sync(listOf(SourceFile("/a.jpg", "a.jpg", 10, 1000, "image/jpeg")))
    assertEquals(1, result.skipped)
    assertEquals(0, result.uploaded)
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests '*SyncEngineTest*'`
Expected: compilation failure.

- [ ] **Step 3: Implement scan and sync**

Skip when `ledger.isUploaded`. Upload to `_incoming/<device>/<relativePath>.tmp`, then move to final. Record success after the move. Record failure with the error message.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests '*SyncEngineTest*'`
Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/cz/plevka/photoprismcompanion/sync app/src/test/java/cz/plevka/photoprismcompanion/sync
git commit -m "feat: add ledger-aware sync engine"
```

---

### Task 5: Background worker and scheduler

**Files:**
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/sync/SyncWorker.kt`
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/sync/SyncScheduler.kt`
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/notify/SyncNotifications.kt`
- Test: `app/src/test/java/cz/plevka/photoprismcompanion/sync/SyncSchedulerTest.kt`

**Interfaces:**
- Produces:
  - `class SyncWorker : CoroutineWorker`
  - `object SyncScheduler { fun schedule(context: Context, intervalMinutes: Long, chargingOnly: Boolean): UUID; fun cancel(context: Context) }`

- [ ] **Step 1: Write failing scheduler test**

```kotlin
@Test fun periodicRequestUsesNetworkConstraint() {
    val request = SyncScheduler.buildRequest(60, false)
    assertEquals(ExistingWorkPolicy.REPLACE, request.policy)
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests '*SyncSchedulerTest*'`
Expected: compilation failure.

- [ ] **Step 3: Implement worker and scheduler**

Use `NetworkType.UNMETERED` for Wi-Fi. Foreground notification for long runs. Worker reads sources, scans, calls `SyncEngine`, and posts a result notification.

- [ ] **Step 4: Run tests**

Run: `./gradlew :app:testDebugUnitTest --tests '*SyncSchedulerTest*'`
Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/cz/plevka/photoprismcompanion/sync app/src/main/java/cz/plevka/photoprismcompanion/notify app/src/test/java/cz/plevka/photoprismcompanion/sync
git commit -m "feat: add background sync worker"
```

---

### Task 6: Compose UI

**Files:**
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/ui/AppNav.kt`
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/ui/HomeScreen.kt`
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/ui/SourcesScreen.kt`
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/ui/DestinationScreen.kt`
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/ui/ScheduleScreen.kt`
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/ui/LogsScreen.kt`
- Test: `app/src/test/java/cz/plevka/photoprismcompanion/ui/FormValidationTest.kt`

**Interfaces:**
- Produces: screens that read/write app settings and start manual sync.

- [ ] **Step 1: Write failing form validation tests**

```kotlin
@Test fun rejectsEmptyHost() = assertFalse(validateDestination(host = "", share = "media", path = "_incoming/x"))
@Test fun acceptsValidDestination() = assertTrue(validateDestination(host = "192.168.1.211", share = "media", path = "_incoming/x"))
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests '*FormValidationTest*'`
Expected: compilation failure.

- [ ] **Step 3: Implement the screens**

Home shows pending/skipped/failed counts and a Sync button. Sources uses `ACTION_OPEN_DOCUMENT_TREE`. Destination collects SMB fields and device name. Schedule sets interval and charging. Logs shows the last 200 results.

- [ ] **Step 4: Run tests**

Run: `./gradlew :app:testDebugUnitTest --tests '*FormValidationTest*'`
Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/cz/plevka/photoprismcompanion/ui app/src/test/java/cz/plevka/photoprismcompanion/ui
git commit -m "feat: add Compose UI"
```

---

### Task 7: Ledger backup and restore

**Files:**
- Create: `app/src/main/java/cz/plevka/photoprismcompanion/data/ledger/LedgerBackup.kt`
- Modify: `app/src/main/java/cz/plevka/photoprismcompanion/sync/SyncEngine.kt`
- Test: `app/src/test/java/cz/plevka/photoprismcompanion/data/ledger/LedgerBackupTest.kt`

**Interfaces:**
- Produces:
  - `suspend fun LedgerBackup.backup(smb: SmbClient, deviceName: String): Result<Unit>`
  - `suspend fun LedgerBackup.restore(smb: SmbClient, deviceName: String): Result<Boolean>`

- [ ] **Step 1: Write failing snapshot test**

```kotlin
@Test fun snapshotContainsUploadedRow() = runTest {
    ledger.recordSuccess("/a.jpg", 10, 1000, "_incoming/x/a.jpg", "x")
    val file = backup.createSnapshot()
    assertTrue(file.length() > 0)
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests '*LedgerBackupTest*'`
Expected: compilation failure.

- [ ] **Step 3: Implement snapshot/restore**

Use `VACUUM INTO` to a cache file. Upload to `_state/<device>/ledger.db.tmp`, then move to `ledger.db`. On first run with an empty ledger, download `ledger.db` and copy rows into Room.

- [ ] **Step 4: Run tests**

Run: `./gradlew :app:testDebugUnitTest --tests '*LedgerBackupTest*'`
Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/cz/plevka/photoprismcompanion/data/ledger app/src/test/java/cz/plevka/photoprismcompanion/data/ledger
git commit -m "feat: backup and restore ledger"
```

---

### Task 8: Build, install, and end-to-end verification

**Files:**
- Create: `docs/verification.md`
- Modify: `.github/workflows/android.yml`

**Interfaces:**
- Consumes: all previous tasks.
- Produces: debug APK and a written verification record.

- [ ] **Step 1: Build the debug APK**

Run: `./gradlew :app:assembleDebug`
Expected: APK at `app/build/outputs/apk/debug/app-debug.apk`.

- [ ] **Step 2: Install on the test phone**

Run: `adb install -r app/build/outputs/apk/debug/app-debug.apk`
Expected: `Success`.

- [ ] **Step 3: Manual end-to-end test**

1. Configure source `DCIM/Camera`.
2. Configure destination `smb://192.168.1.211/media/_incoming/test-device`.
3. Upload one file.
4. Delete the remote file manually.
5. Sync again.
6. Verify the file is skipped.
7. Verify `_state/test-device/ledger.db` exists.
8. Clear app data, restore ledger, sync again, verify skip.

- [ ] **Step 4: Write verification results**

Record the commands, counts, and any failures in `docs/verification.md`.

- [ ] **Step 5: Commit**

```bash
git add docs/verification.md .github/workflows/android.yml
git commit -m "test: verify end-to-end upload and ledger behavior"
```
