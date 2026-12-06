---
trigger: model_decision
description: "Load when editing any Gradle file, the version catalog, the wrapper, ktlint/Lint config, or test sources, and ALWAYS before declaring a SnapNote task complete (verification gate, required tests per layer, AGP 9 built-in Kotlin constraints)."
---
# Testing & Build Rules

## Toolchain (AGP 9.1.1 · Gradle 9.3.1 · Kotlin 2.2.10 built-in)
- Build only via `./gradlew` (wrapper pinned to `9.3.1` with `distributionSha256Sum`).
- Require **JDK 21** for local builds and Robolectric API 36 tests (or pin `robolectric.properties` `sdk=35` on JDK 17).
- Explicitly set both `compileOptions` (Java 17) AND `kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }`.
- AGP 9 built-in Kotlin: NEVER apply `org.jetbrains.kotlin.android`, `kotlin-kapt`, or `com.android.legacy-kapt`;
  never set `android.builtInKotlin=false`.
- Allowed Kotlin plugins: `org.jetbrains.kotlin.plugin.compose`, `org.jetbrains.kotlin.plugin.serialization`, both at
  the catalog `kotlin` version.
- Annotation processing: KSP `2.3.10` only — `ksp(libs.hilt.compiler)`, `ksp(libs.androidx.room.compiler)`,
  `kspTest(libs.hilt.compiler)`.
- Key versions in `gradle/libs.versions.toml`: Hilt `2.59.2` (Robolectric tests use `HiltTestApplication`), Room `2.8.5`
  (+ `androidx.room:room-testing`), Navigation 3 `1.2.2`, Coil 3 `3.3.0`, Robolectric `4.18.1`, `ktlint-gradle` `14.2.0`.
- Every version lives in `gradle/libs.versions.toml`; no inline versions, no commented-out deps, no unused plugins.
- `minSdk 29`, `compileSdk 36`, `targetSdk 36`; no `SDK_INT < 29` branches.
- Configuration cache and build cache stay on; new build logic must be configuration-cache safe.

## Verification Gate (mandatory before "done")
```bash
./gradlew ktlintCheck lintDebug testDebugUnitTest
./gradlew lintRelease assembleDebug assembleRelease   # when Gradle, manifest, res, DI, Room, NavKeys, or R8 changed
```
- Report exact commands and outcomes. Red gate = not done.
- Never `@Ignore`, delete, or loosen an existing assertion to pass. An intended behavior change updates the test in
  the same change and states why.
- Keep ktlint and Android Lint clean across the entire codebase without baselines or path exclusions; `./gradlew ktlintFormat`
  may be used freely. `@Suppress` requires a one-line justification comment.

## Required Tests by Layer
| Layer | Harness | Must cover |
| :--- | :--- | :--- |
| `core.model`, specs, codecs | JUnit | Stroke codec + decimation, contrast choice per palette color, timestamp format (inject Locale + 24h flag) |
| `core.database` | Robolectric + `Room.inMemoryDatabaseBuilder` | DAO queries, cascades, `createdAtMillis DESC`, soft delete; migration test via `room-testing` per bump |
| `core.datastore` | Robolectric + `TemporaryFolder` | Round trip; corrupted file ⇒ defaults |
| `core.storage`, `core.media` | Robolectric, `@GraphicsMode(NATIVE)` for pixels | Atomic write, `..`/absolute path rejection, aspect crop + bounded decode ≤ 2048, 8 EXIF orientations, no double front-mirror, new-row `IS_PENDING` `delete(uri)` vs safe overwrite failure preserving prior photo, share `ClipData` + flags |
| `core.rendering` | Robolectric NATIVE | Same normalized pixel at two output sizes; banner contrast; stamp placement; consistent glow |
| ViewModels | JUnit + `kotlinx-coroutines-test` (`StandardTestDispatcher`, `MainDispatcherRule`) + fakes | Every intent, failure paths, `CancellationException` rethrow, session-key races, capture/import mutex, reactive `zoomState`, `SavedStateHandle` restore |
| Screens | Robolectric Compose + `@HiltAndroidTest`, `@Config(application = HiltTestApplication::class)` | Flows by `testTag`, `scenario.recreate()`, unsaved-edit dialog, 48dp targets, re-edit card image update |
- CameraX never runs in JVM tests: bind `FakeCameraSessionController` via `@TestInstallIn` (used by camera-dependent
  Robolectric tests); it writes a generated JPEG to the requested file.
- Generate bitmap/JPEG fixtures in code; never commit binary fixtures > 50 KB.
- Use injected dispatchers; no `Thread.sleep`, no wall-clock waits; `waitUntil` timeouts ≤ 5 s.
- Isolate state per test (in-memory DB, `TemporaryFolder`, fresh Hilt component); no shared singletons.
- `ArchitectureBoundaryTest` scans `src/main/java` and enforces package boundaries (no Compose imports in non-UI
  `core.*`, no cross-`feature.*` imports, forbidden tokens: `com.example`, `GlobalScope`, `snaps_index.json`,
  `toBitmap()`, `decodeResource(`, `isFakeBoldText`, `MyApplicationTheme`, `SnapNoteRepository`, `SnapNoteViewModel`).
  The 500-line limit is a guideline in `architecture.md`, not a test failure.
- `ManifestPolicyTest` and allow-list `BackupRulesTest` run in every gate.

## Banned Verification Shortcuts
- No throwaway scripts (`*.sh`, `*.py`, standalone `*.kts`, `main()` probes, `scratch/` files) committed or used as
  proof. Anything worth checking becomes a test or a Gradle task.
- No `println`/`Log.d` debugging left behind; no network-dependent tests.
- Never claim emulator/device verification that was not performed; list manual checks separately.
