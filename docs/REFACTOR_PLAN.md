# SnapNote Camera — Strangler Fig Refactor Plan

Source: read-only codebase audit (IDs `C-1…C-8`, `H-1…H-12`, `M-1…M-11`). Rules: `AGENTS.md`, `.agents/rules/*.md`.

## Ground Rules
- Phases run strictly in order (`P0`–`P7`). Each phase ends with the app compiling and **all existing + new tests green**.
- **Gate `G`** (run at the end of every phase, from P0 onward):
  ```bash
  ./gradlew ktlintCheck lintDebug testDebugUnitTest assembleDebug assembleRelease
  ```
- Each screen is rewritten **once** (with its strings, `<plurals>`, single-strategy insets, ≥ 48dp touch targets, and
  TalkBack semantics completed in its own phase — not deferred to the end).
- Legacy code may be touched only to wire adapters to new code; it is deleted in the phase that replaces it.
- Package root after P0: `me.azraftaohid.snapnote`. Test FQCNs below assume that root (`…` = `me.azraftaohid.snapnote`).

## Planning Defaults (change only by editing this file)
| Topic | Default | Why |
| :--- | :--- | :--- |
| Legacy `snaps_index.json` data | No importer; Room starts at schema v1 | `applicationId` changes in P0 ⇒ fresh install, no prior data under the new ID |
| Stock demo photo removal | P4, not P0 | 6 Robolectric tests rely on legacy camera/stock behavior; removed together with `FakeCameraSessionController` in P4 |
| Draft/base persistence | Camera captures crop to active aspect + downscale ≤ 2048 px; gallery imports preserve native aspect ratio (`FULL`, no crop) + downscale ≤ 2048 px, saving bounded JPEG | Prevents OOM (`C-1`) and raw 12–50 MP storage bloat (`M-6`) without clipping imported documents/screenshots |
| Re-save gallery export | Overwrite recorded `galleryUri` if writable; on failure NEVER delete prior photo (fallback to new row or report failure) | Avoids duplicate copies while never destroying the user's prior gallery photo |
| Imported photo `createdAtMillis` | EXIF `DateTimeOriginal` if present, else import time | "Original capture time" for the timestamp stamp |
| Recent Captures order | `createdAtMillis DESC` (re-edit keeps position) | `createdAtMillis` is immutable |

## Phase Map
```mermaid
flowchart LR
  P0["P0 Bootstrap & Toolchain"] --> P1["P1 Hilt & Core"] --> P2["P2 Room, Drafts & Backup"] --> P3["P3 Nav3, Theme & Settings"]
  P3 --> P4["P4 Camera & Bounded Decoder"] --> P5["P5 Renderer & Studio"] --> P6["P6 Captures, Export & Share"] --> P7["P7 Landscape, Cleanup & Release"]
```

---

## P0 — Bootstrap, Identity & Toolchain Cleanup
**Fixes:** H-11 · M-10 (AI artifacts, unused/commented deps, `in-process` flag) · M-8 (`VIBRATE`) · C-7 (API 24–28 path eliminated by `minSdk 29`)

Tasks
1. Generate wrapper with local Gradle: `gradle wrapper --gradle-version 9.3.1 --distribution-type bin`; commit
   `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`; add `distributionSha256Sum`. Require **JDK 21** for
   local builds and Robolectric API 36 tests (or pin `robolectric.properties` `sdk=35` if JDK 17 is used).
2. Identity & bytecode targets: `namespace` + `applicationId` = `me.azraftaohid.snapnote`; `minSdk 29`; keep
   `compileSdk 36`, `targetSdk 36`; explicitly set both `compileOptions` (Java 17) AND
   `kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }`. Mechanical package move of `main`, `test`,
   `androidTest` sources to `me.azraftaohid.snapnote` (imports/`R` only — the one legacy-wide edit allowed).
3. Remove AI Studio ties & Gradle workarounds: `google-services` + `secrets` plugins (root + app), `googleServices {}`/
   `secrets {}` blocks, `googleServices.missing.passthrough`, AI Studio comments, `metadata.json`, `.env.example`,
   `public/assets/aistudio/`, and `kotlin.compiler.execution.strategy=in-process` from `gradle.properties`. Unapply KSP
   (re-added in P1 at `>= 2.3.10`).
4. Delete commented deps and unused catalog entries: commented `androidx-navigation-compose` (in `libs.versions.toml`
   and `app/build.gradle.kts`), Retrofit, OkHttp, Moshi, Firebase*, Credentials, GoogleId, Play Services Location,
   Accompanist, `coil` v2, Room 2.7 entries.
5. Signing: delete `debugConfig` (use AGP default debug keystore); release `signingConfig` only when `KEYSTORE_PATH`,
   `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` exist. `.gitignore` += `*.jks`, `*.keystore`, `keystore.properties`.
6. R8: release `isMinifyEnabled = true`, `isShrinkResources = true`; `proguard-rules.pro` keeps line numbers.
7. Manifest: remove `VIBRATE`. Add `ManifestPolicyTest` (only `CAMERA` among `android.permission.*`; banned list absent).
8. Quality gates (no line-numbered baselines): apply `org.jlleitschuh.gradle.ktlint` `>= 14.2.0`; `.editorconfig` with
   `ktlint_function_naming_ignore_when_annotated_with = Composable`; scope ktlint `filter { exclude(...) }` to legacy
   file paths only (removing each path as its phase replaces it; ban global `./gradlew ktlintFormat` until exclusions
   are empty). Configure `android.lint { abortOnError = true }` (no line-numbered `lint-baseline.xml`; any temporary
   legacy ignores must be path-scoped in `lint.xml` and removed in P7).
9. Remove dead `SDK_INT >= Q` branches in `saveToMediaStore` (now always true).

Done
- [x] `./gradlew --version` reports Gradle 9.3.1; `gradlew` committed and executable.
- [x] `grep -rn "com.example\|aistudio\|google-services\|secrets\|in-process\|navigation-compose" app/ build.gradle.kts settings.gradle.kts gradle/ gradle.properties` → no hits.
- [x] `./gradlew :app:dependencies --configuration releaseRuntimeClasspath` lists no `firebase`, `okhttp`, `retrofit`, `play-services`.
- [x] Release APK built with R8 (`app/build/outputs/mapping/release/mapping.txt` exists).
- [x] All 15 pre-existing tests + `ManifestPolicyTest` green.

Verify: `G` · `./gradlew testDebugUnitTest --tests "….ManifestPolicyTest"`

---

## P1 — Hilt, Dispatchers, Core Model/DesignSystem, Settings Store, Boundary Tests
**Fixes:** M-1 · C-5 (`CancellationException` safety) · H-12 (start: manual singleton removed, Compose-free & string-free model)

Tasks
1. Add Hilt `>= 2.59.2` (plugin `com.google.dagger.hilt.android`, `hilt-android`, `ksp(hilt-compiler)`,
   `hilt-android-testing`, `kspTest`; Robolectric tests use `HiltTestApplication`, avoiding Dagger #5261) and KSP `>= 2.3.10`.
2. `SnapNoteApp` (`@HiltAndroidApp`, registered in manifest); `MainActivity`/`SettingsActivity` `@AndroidEntryPoint`.
3. `core.common`: `@IoDispatcher`, `@DefaultDispatcher`, `@ApplicationScope`, `Clock`, `AppResult` (repository helpers
   explicitly rethrow `CancellationException`). Debug-only `StrictMode` (disk reads/writes + leaked closables).
4. Move models to `core.model` (100% Compose-free AND display-string-free from P1). Extract all enum `@StringRes`
   labels (`PostCaptureBehavior`, `TextBgStyle`, `TextFontOption`, `BrushType`, `CameraAspectRatio`) into
   `core.designsystem` immediately in P1. Introduce single `core.rendering.FontProvider` loading `res/font/*.ttf`
   `Typeface`s via `ResourcesCompat` + `core.designsystem` `FontFamily` bridge (one font mapper, zero duplicates).
5. `core.datastore` + `core.data.SettingsRepository` (interface + impl) with `ReplaceFileCorruptionHandler` and
   `IOException` catch (rethrowing `CancellationException`). Legacy `SnapNoteRepository` delegates settings to it.
6. `SnapNoteRepository` becomes `@Singleton @Inject`; delete `getInstance`; `SnapNoteViewModel` → `@HiltViewModel`.
7. Convert Robolectric tests to `@HiltAndroidTest` + `HiltAndroidRule(order = 0)` + `HiltTestApplication`.
8. Add `ArchitectureBoundaryTest` (package boundaries only in P1: no Compose imports in non-UI `core.*`, no
   cross-`feature.*` imports, no `com.example`, no `GlobalScope`; 500-line limit is a guideline, not a test failure).

Done
- [x] No `getInstance(` in `src/main`; corrupted settings file yields `SnapNoteSettings()` defaults, no crash.
- [x] `core.model` has zero `androidx.compose` imports and zero hardcoded display strings.
- [x] `ArchitectureBoundaryTest` green on package boundaries.

Verify: `G` · `./gradlew testDebugUnitTest --tests "….core.data.SettingsRepositoryTest" --tests "….ArchitectureBoundaryTest"`

---

## P2 — Room, Relative File Store, Drafts & Allow-List Backup Rules
**Fixes:** C-4 · H-1 · H-2 (7-day draft sweep safety) · M-5 (filenames, immutable `createdAtMillis`, ordering, legacy double-burn) · M-6 (storage cleanup, point decimation) · M-4 (durable pending delete)

Tasks
1. Room `>= 2.8.5` via KSP + `androidx.room` plugin + `androidx.room:room-testing` (for migration tests), schemas in
   `app/schemas/`. Entities: `snaps` (id UUID, `baseFile`, `renderFile` relative, `createdAtMillis`, `updatedAtMillis`,
   `galleryUri?`, width, height, caption, `pendingDeleteAtMillis?`), `text_overlays`, `strokes` (packed float blob),
   `drafts` (with `updatedAtMillis`); FK cascades.
2. `core.storage.SnapFileStore`: UUID names under `filesDir/snaps|drafts`, temp-file + `fd.sync()` + rename, rejects
   absolute/`..` paths. `StrokeCodec` + `StrokeSimplifier` (min normalized distance).
3. `SnapRepository`: `Flow<List<Snap>>` ordered `createdAtMillis DESC` excluding pending deletes; save = new render
   file → `@Transaction` upsert (preserve `createdAtMillis`) → delete superseded file; `baseFile` required (no
   render-as-base fallback); `clearAllSnaps()` support for Settings; rethrow `CancellationException`. Startup job on
   `@ApplicationScope`: finalize pending deletes and sweep unreferenced snap files.
4. `DraftRepository`: create from bounded draft file, autosave doc, load, delete. Startup sweep deletes ONLY abandoned
   drafts older than **7 days** (never races with an active restoring `StudioKey(draftId)`).
5. Legacy `SnapNoteRepository` delegates persistence to the new repositories; delete JSON/`org.json` index code and add
   `snaps_index.json` to `ArchitectureBoundaryTest` forbidden tokens.
6. Backup (H-1): switch `data_extraction_rules.xml` (`<cloud-backup>` + `<device-transfer>`) and `backup_rules.xml`
   to an explicit **allow-list** (`<include domain="file" path="datastore/" />` only). Add `BackupRulesTest`.

Done
- [x] `grep -rn "snaps_index\|absolutePath" app/src/main` → no persistence hits; `snaps_index.json` banned by test.
- [x] Concurrent save/delete test ends with consistent DB + file set; re-save keeps `createdAtMillis` and list position.
- [x] Deleting then killing process (new repo instance) never resurrects the snap; startup sweep leaves < 7-day drafts intact.
- [x] `BackupRulesTest` verifies strict `datastore/` allow-list in both XML files.

Verify: `G` · `./gradlew testDebugUnitTest --tests "….core.database.*" --tests "….core.storage.*" --tests "….core.data.SnapRepositoryTest" --tests "….core.data.DraftRepositoryTest" --tests "….BackupRulesTest"`

---

## P3 — Navigation 3 Single Activity, Dark Theme & Settings Feature
**Fixes:** M-2 · H-3 · H-9 (Settings 48dp) · M-6 ("Clear All Snaps") · M-8 (Settings insets) · M-9 (Settings strings/a11y) · M-10 (`Crossfade`)

Tasks
1. Pin exact Navigation 3 `1.2.2` (`navigation3-runtime`, `navigation3-ui`), `lifecycle-viewmodel-navigation3`,
   `hilt-lifecycle-viewmodel-compose`, Kotlin serialization plugin + `kotlinx-serialization-core`, plus matching Compose
   BOM and lifecycle versions. Verify Kotlin `2.2.10` metadata compatibility for every added artifact before writing code.
2. `navigation/`: `CameraKey`, `CapturesKey`, `StudioKey(draftId, snapId?)`, `SettingsKey`; `rememberNavBackStack` +
   `NavDisplay` with saveable-state + ViewModel-store decorators. Legacy Camera/Captures/Studio screens become entries
   fed by the activity-scoped legacy `SnapNoteViewModel` at host level (temporary adapter).
3. Delete `Crossfade` and `WorkspaceStage` routing; `NavDisplay.onBack` handles screen pops (Studio will add its
   Studio-local `BackHandler` in P5).
4. Dark window theme & edge-to-edge (H-3): set dark window background (`#0D0F14`) in `themes.xml` (renaming placeholder
   `Theme.MyApplication` → `Theme.SnapNote`) so system Light Mode never flashes white before Compose draws; call
   `enableEdgeToEdge(SystemBarStyle.dark(TRANSPARENT), SystemBarStyle.dark(TRANSPARENT))`.
5. `feature.settings`: `SettingsRoute/Screen/ViewModel`; sliders hold local drag state and persist on
   `onValueChangeFinished`; add **"Clear All Snaps"** action with confirmation dialog (`M-6`); complete Settings
   strings (`strings.xml`), single-strategy insets (`statusBarsPadding()` + `displayCutoutPadding()`, `navigationBarsPadding()`),
   ≥ 48dp touch targets, single-node switch/radio rows, and TalkBack ("Navigate back"). Delete `SettingsActivity` +
   manifest entry; remove `SettingsActivity` from ktlint legacy exclusions.

Done
- [x] Manifest declares exactly one Activity; `SettingsRobolectricTest` drives Settings inside `MainActivity` with unchanged tags.
- [x] Dragging a slider performs 0 writes until release, then 1; "Clear All Snaps" clears repository after confirmation.
- [x] Back stack (Camera → Captures → Settings) survives `scenario.recreate()`; Settings passes 48dp & a11y checks.
- [x] `themes.xml` sets `#0D0F14` window background; no `Crossfade` or `SettingsActivity` remains.

Verify: `G` · `./gradlew testDebugUnitTest --tests "….feature.settings.*" --tests "….navigation.NavigationRecreateTest"`

---

## P4 — Camera Pipeline, Bounded Decoder & Import
**Fixes:** C-1 · C-2 · C-5 (OOM prevention via bounded decode) · C-6 · C-8 · H-5 · H-6 · H-9 (Camera 48dp) · H-10 (EXIF + front mirror) · M-6 (bounded draft JPEG) · M-7 · M-8 (Camera insets) · M-9 (Camera strings/a11y)

Tasks
1. `feature.camera`: `CameraViewModel`, `CameraScreen`, `CameraSessionController` interface + CameraX impl;
   `FakeCameraSessionController` via `@TestInstallIn` in tests.
2. `core.media.BoundedBitmapDecoder` (+ `androidx.exifinterface`) with 8-orientation EXIF table: bounds pass →
   `inSampleSize` → EXIF transform (never re-mirroring front camera) → active aspect crop (`4:3`, `16:9`, `1:1`, `FULL`)
   for camera captures or `FULL` (no crop, native aspect ratio preserved) for gallery imports
   → exact downscale longest side ≤ 2048 px → save *that* bounded JPEG as `filesDir/drafts/<uuid>.jpg` (delete raw temp
   file; never persist raw 12–50 MP sensor files). Used by both camera capture and gallery import.
3. CameraX capture: `takePicture(OutputFileOptions` with `Metadata.isReversedHorizontal = (lensFacing == FRONT)`,
   executor, `OnImageSavedCallback`) into a temp file, then `BoundedBitmapDecoder` creates the bounded draft file via
   `DraftRepository`. `ResolutionSelector` with `ResolutionStrategy`.
4. Concurrency & binding: enforce mutual exclusion/cancellation between Shutter capture and Gallery import; bind in one
   PreviewView-keyed effect (`awaitInstance`, `hasCamera` gating, Retry, reset error on Retry/lens/`ON_RESUME`);
   `PERFORMANCE` mode; observe `cameraInfo.zoomState` reactively (handle `null` initial value) and clamp supported zoom
   chips; `DisplayListener` rotation; executor lifecycle; flash via `imageCapture.flashMode` when `hasFlashUnit()`.
5. Permission & Import: re-check `CAMERA` on `ON_RESUME`; permanently-denied CTA opens app settings; `PickVisualMedia.ImageOnly`
   import works without camera permission and shares the capture/import mutex.
6. Camera UI polish (done once): all strings in `strings.xml`, single-strategy insets, ≥ 48dp touch targets, shutter
   keeps `contentDescription` + adds `stateDescription` while capturing.
7. Delete `img_sample_capture_*.jpg`, `loadStudioSampleBitmap`, `captureStudioSampleFrame`, `buildFallbackBitmap`,
   `imageProxyToOrientedBitmap`, and legacy camera files; remove replaced camera files from ktlint exclusions. Add
   `toBitmap()` and `decodeResource(` to `ArchitectureBoundaryTest` forbidden tokens.
8. Migrate all **6** camera-dependent Robolectric tests in `ExampleRobolectricTest` (3 shutter captures, zoom `2.0x`,
   rear flash, front lens/flash) to `FakeCameraSessionController` (existing `testTag`s unchanged).

Done
- [x] Decoding a 4000×3000 JPEG crops to active aspect (`4:3`, `16:9`, `1:1`, `FULL`) and saves bounded draft ≤ 2048 px; all 8 EXIF orientations pass; front capture mirrors once at capture time.
- [x] Bind failure → Error → Retry → Bound in `CameraViewModelTest`; shutter/import mutex blocks concurrent race; reactive `zoomState` handles `null` initial value and clamps chips.
- [x] `ArchitectureBoundaryTest` forbids `toBitmap()` and `decodeResource(`; no stock image in `res/`.
- [x] All 6 migrated camera Robolectric tests + `recreate()` + 48dp target tests green.

Verify: `G` · `./gradlew testDebugUnitTest --tests "….core.media.*" --tests "….feature.camera.*" --tests "….ArchitectureBoundaryTest"`

---

## P5 — Shared Renderer & Studio Session
**Fixes:** C-3 · C-5 · H-2 · H-7 · H-8 · H-9 (Studio 48dp top bar) · H-10 (bitmap release & Retake pop) · M-4 (unsaved guard) · M-5 (live `createdAtMillis` stamp) · M-8 (Studio insets) · M-9 (Studio strings/a11y) · M-11

Tasks
1. `core.rendering`: `AnnotationRenderSpec` + `AnnotationRenderer` (single `android.graphics.Canvas` renderer for both
   Studio preview and export) + live `TimestampFormatter(locale, is24h)` over `createdAtMillis`.
2. WYSIWYG & Fonts (H-7): avoid hardware-vs-software `BlurMaskFilter` divergence on Neon Glow (render glow via layered
   alpha strokes or software-backed layer consistently across preview and export); inject the single `FontProvider` into
   both `AnnotationRenderer` and Studio's live text field (`FontFamily(fontProvider.typeface(option))`); remove
   `isFakeBoldText` and add `isFakeBoldText` to `ArchitectureBoundaryTest` forbidden tokens.
3. `feature.studio`: `StudioViewModel` (`@AssistedInject` with `StudioKey` + `SavedStateHandle`), immutable
   `StudioUiState`, `StudioRoute/Screen` (single active editing Bitmap, released when Studio leaves the back stack).
4. Drafts & Save safety: restore from `StudioKey(draftId)` on init; autosave debounced on `@IoDispatcher` + flush
   pending debounced draft writes on `ON_STOP` (H-2). Single-flight Save scoped to `draftId`; `isSaving` disables
   Save/Share/Back/Retake; stale session results dropped; repository wrappers rethrow `CancellationException` and map
   I/O errors to snackbar (no crash; OOM prevented by bounded decode + single active bitmap).
5. Studio Back, Retake & Unsaved Guard: keep a Studio-local `BackHandler` to close active text editing, confirm
   Discard/Keep editing when `isDirty`, and block Back while `isSaving` (clean pops delegate to `NavDisplay.onBack`).
   `Retake` always pops back to `CameraKey` (never pushes a second `CameraKey` over Studio); Discard deletes the draft.
6. Undo & Gestures: unified `applyEdit` history (text commit/move/scale/style/delete/stroke; continuous gestures push
   at start; cap 50); style controls without an editing badge update pending style only; no visual-only auto-lift
   (IME-aware canvas offset); drag state cleared in `try/finally`; badges ignore input in SKETCH; tap = dot; short arrows dropped.
7. Studio UI polish (done once): top bar has Undo/Redo/Share/Save visible and Settings + Clear in overflow, all ≥ 48dp
   at `w320dp`; single-strategy insets (`displayCutoutPadding()`, `imePadding()`, no double bottom padding); selectable
   color swatches with localized color names; all strings in `strings.xml`.
8. Delete legacy studio drawing/state code (`drawSketchStrokeOnCanvas`, `drawSmoothComposePath`, repository private
   renderer, studio state in `SnapNoteViewModel`, legacy `AnnotationStudioScreen.kt`); remove from ktlint exclusions.

Done
- [x] Save-then-Retake test: save #1 never mutates capture #2; `Retake` pops back to `CameraKey` (stack size never grows).
- [x] New ViewModel with same `SavedStateHandle` restores image + annotations; `ON_STOP` flushes pending debounced draft; `recreate()` keeps edits.
- [x] Studio-local `BackHandler`: closes active text editing first, shows Discard dialog when dirty, blocked while `isSaving`, pops cleanly when clean.
- [x] Renderer test: identical normalized pixels at 400×500 and 800×1000; banner contrast for all 8 palette colors; consistent glow; `TimestampFormatterTest` (`en_US` 12h vs `de_DE` 24h over `createdAtMillis`).
- [x] Gesture, undo, style-target, and `w320dp-h640dp` 48dp top-bar tests green; `isFakeBoldText` banned.

Verify: `G` · `./gradlew testDebugUnitTest --tests "….core.rendering.*" --tests "….feature.studio.*" --tests "….ArchitectureBoundaryTest"`

---

## P6 — Recent Captures, MediaStore Export & Share
**Fixes:** H-4 · C-7 (truthful export & safe overwrite) · H-9 (Captures 48dp) · M-3 · M-6 (`IS_PENDING` new-row cleanup) · M-8 (Captures insets) · M-9 (Captures strings/a11y)

Tasks
1. `feature.captures`: `CapturesRoute/Screen/ViewModel`, Coil 3 `AsyncImage` (`io.coil-kt.coil3:coil-compose` only) on
   render files; delete `LruCache`, `getCachedThumbnail`, `produceState` loaders; undo-delete via soft delete. Complete
   Captures strings (`<plurals>`), single-strategy insets, ≥ 48dp targets, and TalkBack semantics in P6.
2. Replace the legacy `getCachedThumbnail` assertion in `ExampleRobolectricTest` with a Compose UI test verifying that
   re-editing a snap updates the displayed card image in `CapturesScreen` (new render file model / updated image).
3. `core.media.MediaStoreExporter` over injectable `MediaStoreClient`:
   - New row: insert `Pictures/SnapNote` with `IS_PENDING=1` → write → `IS_PENDING=0`; on failure, `resolver.delete(uri)`.
   - Existing `galleryUri`: overwrite when writable; if overwrite fails, **NEVER delete the user's prior photo** — fall
     back to inserting a new row (or keep the old photo intact and report failure).
   - Export only on explicit Save; distinct copy for gallery export success vs in-app-only success.
4. `ShareIntentFactory`: stored render file, or dirty Studio → `cacheDir/shared/<uuid>.jpg` on `@IoDispatcher`;
   `ClipData`, `FLAG_GRANT_READ_URI_PERMISSION`, `createChooser`, `ActivityNotFoundException` snackbar; startup purge of
   `cacheDir/shared` > 24 h. Share never calls `MediaStoreExporter` or writes Room.
5. Delete remaining legacy `SnapNoteRepository` export/share code, legacy `RecentCapturesScreen.kt`, and `MainActivity`
   `runCatching { startActivity }`; remove replaced files from ktlint exclusions.

Done
- [x] Compose UI test confirms re-editing a snap updates the displayed card image in `CapturesScreen`.
- [x] Exporter tests: new-row failure mid-write calls `delete(uri)`; existing `galleryUri` overwrite failure NEVER calls `delete(uri)` on the prior photo; success clears `IS_PENDING`.
- [x] Sharing from Studio/Captures makes 0 exporter calls and 0 DB writes; intent has `ClipData` + `FLAG_GRANT_READ_URI_PERMISSION`.
- [x] Captures passes `recreate()`, 48dp targets, and `<plurals>`/TalkBack checks.

Verify: `G` · `./gradlew testDebugUnitTest --tests "….feature.captures.*" --tests "….core.media.MediaStoreExporterTest" --tests "….core.media.ShareIntentFactoryTest"`

---

## P7 — Landscape Polish, Legacy Removal & Release Verification
**Fixes:** H-12 (closure) · M-8 (monochrome vector, landscape) · M-10 (remaining dead code/resources)

Tasks
1. Landscape polish: verify and refine landscape layouts (`qualifiers = "land"`) across Camera, Studio, Captures, and
   Settings with single-strategy insets and no clipping or overlapping controls.
2. Monochrome adaptive launcher vector `ic_launcher_monochrome.xml`.
3. Delete remaining legacy files (`ui/` package, `SnapNoteViewModel`, `SnapNoteRepository`, unused `StudioBottomToolDock`
   params, unused resources `purple_*`/`teal_*`/unused strings, `MyApplicationTheme`).
4. Remove all ktlint legacy file path exclusions (and any temporary legacy `lint.xml` ignores) so `ktlintCheck` and
   `lintRelease` run clean across 100% of the codebase with zero exclusions or baselines.
5. Re-verify R8 release build (`assembleRelease`, no unjustified keep rules).

Done
- [x] Zero ktlint legacy exclusions and zero Lint ignores/baselines; `./gradlew ktlintCheck lintRelease` green.
- [x] Every screen passes `recreate()` + 48dp + landscape (`qualifiers = "land"`) tests.
- [x] `./gradlew assembleRelease` succeeds with R8 minification & resource shrinking.
- [ ] Manual release smoke checklist (device, reported separately): capture, import, annotate, rotate mid-edit, save, re-edit, share, delete/undo, Clear All Snaps, TalkBack pass.

Verify: `G` · `./gradlew lintRelease` · `./gradlew testDebugUnitTest --tests "….ArchitectureBoundaryTest"`

---

## Audit Traceability
| ID | Finding (short) | Phase | Done criterion |
| :--- | :--- | :--- | :--- |
| C-1 | Full-res `toBitmap()` OOM | P4 | File capture + aspect crop + bounded decode ≤ 2048; `toBitmap()` forbidden |
| C-2 | Main-thread density-scaled sample decode | P4 | Sample image + loader deleted; `decodeResource(` forbidden |
| C-3 | Save-then-Retake cross-snap corruption | P5 | Session-keyed single-flight save test passes |
| C-4 | Non-atomic JSON index, races | P2 | Room transactions + atomic files; concurrency test |
| C-5 | Uncaught save exceptions / OOM contract | P1, P4, P5 | Rethrow `CancellationException`; bounded decode; error state, no crash |
| C-6 | Permanent camera lockout | P4 | Error → Retry → Bound test |
| C-7 | Silent export failure + false toast | P0 (API ≤ 28 removed), P6 | Exporter `Result` drives copy; safe overwrite preserves prior photo |
| C-8 | Silent stock-photo fallback | P4 | Fallback code + asset deleted; error UiState |
| H-1 | Photos in Auto Backup | P2 | Allow-list `BackupRulesTest` (`datastore/` only) |
| H-2 | Process death loses edits | P2 (7-day sweep), P5 | Draft restore + `ON_STOP` flush test |
| H-3 | Invisible system bar icons / white flash | P3 | Dark `#0D0F14` `themes.xml` + `SystemBarStyle.dark` in sole Activity |
| H-4 | Stale thumbnails | P6 | Coil 3 + new render file + Compose UI card-update test |
| H-5 | Bind before `PreviewView` | P4 | PreviewView-keyed bind effect |
| H-6 | Permission never refreshed | P4 | `ON_RESUME` re-check + settings CTA |
| H-7 | WYSIWYG divergences | P5 | Single renderer, consistent glow, single `FontProvider`, scale-invariance test |
| H-8 | Gesture & undo defects | P5 | Unified history + gesture tests |
| H-9 | Top-bar overflow, < 48dp targets | P3, P4, P5, P6 | Per-screen 48dp tests + Studio `w320dp` top-bar test |
| H-10 | EXIF swap, front mirror, bitmap retention | P4 (EXIF + mirror), P5 (release) | 8-orientation + single-mirror test; bitmap released on pop/`Retake` |
| H-11 | Unhardened/unbuildable release | P0 | Wrapper, JDK/jvmTarget 17, R8, env signing, identity |
| H-12 | God files, singleton, coupling | P1 (start), P7 (closure) | Boundary test, legacy files & exclusions removed |
| M-1 | DataStore `IOException` | P1 | Corruption test ⇒ defaults |
| M-2 | Per-frame slider writes, no VM | P3 | 0-then-1 write test; `SettingsViewModel` |
| M-3 | Share re-saves, no `ClipData` | P6 | 0 exporter calls; `ClipData` + read grant asserted |
| M-4 | No unsaved guard; pending delete lost | P2 (durable delete), P5 (guard) | Restart test; Studio `BackHandler` dialog test |
| M-5 | Timestamp names, `createdAt` overwrite, stamp time | P2, P5 | UUID names; immutable `createdAtMillis`; live stamp test |
| M-6 | Pending orphans, unbounded storage | P2 (sweep/decimation), P3 (Clear All), P4 (bounded draft), P6 (new-row delete) | Sweep, Clear All, bounded draft ≤ 2048, exporter failure tests |
| M-7 | `COMPATIBLE` mode, zoom, rotation, executor, mutex | P4 | `PERFORMANCE`, reactive `zoomState`, `DisplayListener`, shutter/import mutex |
| M-8 | Monochrome icon, insets, `VIBRATE` | P0 (`VIBRATE`), P3–P6 (insets), P7 (monochrome/land) | `ManifestPolicyTest`; single insets; vector monochrome |
| M-9 | A11y & i18n gaps | P3–P6 | Per-screen strings, `<plurals>`, 48dp, TalkBack semantics tests |
| M-10 | Unused plugins, AI docs, dead code, `Crossfade` | P0, P3, P7 | Grep/dep checks; `in-process`/commented deps/`Crossfade`/legacy gone |
| M-11 | Dot/arrow bugs; style hits `lastOrNull()` | P5 | Pending style-target + dot/short-arrow tests |
