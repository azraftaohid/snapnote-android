---
trigger: model_decision
description: "Load when editing any Gradle file, the version catalog, the wrapper, ktlint/Lint config, or test sources, and ALWAYS before declaring a SnapNote task complete (verification gate, required tests per layer, AGP 9 built-in Kotlin constraints)."
---
# Testing & Build Rules

## Toolchain (AGP 9.1.1 · Gradle 9.3.1 · Kotlin 2.2.10 built-in)
- Build only via `./gradlew` (wrapper pinned to 9.3.1 with `distributionSha256Sum`); JDK 17+.
- AGP 9 built-in Kotlin: NEVER apply `org.jetbrains.kotlin.android`, `kotlin-kapt`, or `com.android.legacy-kapt`;
  never set `android.builtInKotlin=false`.
- Allowed Kotlin plugins: `org.jetbrains.kotlin.plugin.compose`, `org.jetbrains.kotlin.plugin.serialization`, both at
  the catalog `kotlin` version.
- Annotation processing: KSP `>= 2.3.10` only — `ksp(libs.hilt.compiler)`, `ksp(libs.androidx.room.compiler)`,
  `kspTest(libs.hilt.compiler)`.
- Minimums: Hilt `>= 2.59.2`, Room `>= 2.8.5`, Navigation 3 `1.2.x`, `ktlint-gradle >= 14.1.0`.
- Every version lives in `gradle/libs.versions.toml`; no inline versions, no commented-out deps, no unused plugins.
- `minSdk 29`, `compileSdk 36`, `targetSdk 36`; no `SDK_INT < 29` branches.
- Configuration cache and build cache stay on; new build logic must be configuration-cache safe.

## Verification Gate (mandatory before "done")
```bash
./gradlew ktlintCheck lintDebug testDebugUnitTest
./gradlew assembleDebug assembleRelease   # when Gradle, manifest, res, DI, Room, NavKeys, or R8 changed
```
- Report the exact commands and outcomes. Red gate = not done.
- Never `@Ignore`, delete, or loosen an existing assertion to pass. An intended behavior change updates the test in
  the same change and states why.
- `lint-baseline.xml` and the ktlint baseline may only shrink; new code never gets baseline entries. `@Suppress`
  requires a one-line justification comment.

## Required Tests by Layer
| Layer | Harness | Must cover |
| :--- | :--- | :--- |
| `core.model`, specs, codecs | JUnit | Stroke codec + decimation, contrast choice per palette color, timestamp format (inject Locale + 24h flag) |
| `core.database` | Robolectric + `Room.inMemoryDatabaseBuilder` | DAO queries, cascades, `createdAtMillis DESC`, soft delete; migration test per version bump |
| `core.datastore` | Robolectric + `TemporaryFolder` | Round trip; corrupted file ⇒ defaults |
| `core.storage`, `core.media` | Robolectric, `@GraphicsMode(NATIVE)` for pixels | Atomic write, `..`/absolute path rejection, bounded decode ≤ 2048, 8 EXIF orientations, IS_PENDING cleanup via fake `MediaStoreClient`, share `ClipData` + flags |
| `core.rendering` | Robolectric NATIVE | Same normalized pixel at two output sizes; banner contrast; stamp placement |
| ViewModels | JUnit + `kotlinx-coroutines-test` (`StandardTestDispatcher`, `MainDispatcherRule`) + fakes | Every intent, failure paths, session-key races, `SavedStateHandle` restore |
| Screens | Robolectric Compose + `@HiltAndroidTest`, `@Config(application = HiltTestApplication::class)` | Flows by `testTag`, `scenario.recreate()` keeps state, unsaved-edit dialog, 48dp targets |
- CameraX never runs in JVM tests: bind `FakeCameraSessionController` via `@TestInstallIn`; it writes a generated
  JPEG to the requested draft file.
- Generate bitmap/JPEG fixtures in code; never commit binary fixtures > 50 KB.
- Use injected dispatchers; no `Thread.sleep`, no wall-clock waits; `waitUntil` timeouts ≤ 5 s.
- Isolate state per test (in-memory DB, `TemporaryFolder`, fresh Hilt component); no shared singletons.
- `ArchitectureBoundaryTest` scans `src/main/java` and enforces: no Compose imports in non-UI `core.*`; no
  cross-`feature.*` imports; files ≤ 500 lines (legacy allow-list shrinks each phase, empty after P8); forbidden
  tokens `toBitmap()`, `decodeResource(`, `isFakeBoldText`, `GlobalScope`, `snaps_index.json`, `com.example`.
- `ManifestPolicyTest` and `BackupRulesTest` run in every gate.

## Banned Verification Shortcuts
- No throwaway scripts (`*.sh`, `*.py`, standalone `*.kts`, `main()` probes, `scratch/` files) committed or used as
  proof. Anything worth checking becomes a test or a Gradle task.
- No `println`/`Log.d` debugging left behind; no network-dependent tests.
- Never claim emulator/device verification that was not performed; list manual checks separately.
