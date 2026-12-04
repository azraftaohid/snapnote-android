# SnapNote Camera — Strangler Fig Refactor Plan

Source: read-only codebase audit (IDs `C-1…C-8`, `H-1…H-12`, `M-1…M-11`). Rules: `AGENTS.md`, `.agents/rules/*.md`.

## Ground Rules
- Phases run strictly in order. Each phase ends with the app compiling and **all existing + new tests green**.
- **Gate `G`** (run at the end of every phase, from P0 onward):
  ```bash
  ./gradlew ktlintCheck lintDebug testDebugUnitTest assembleDebug assembleRelease
  ```
- Legacy code may be touched only to wire adapters to new code; it is deleted in the phase that replaces it.
- Package root after P0: `me.azraftaohid.snapnote`. Test FQCNs below assume that root (`…` = `me.azraftaohid.snapnote`).

## Planning Defaults (change only by editing this file)
| Topic | Default | Why |
| :--- | :--- | :--- |
| Legacy `snaps_index.json` data | No importer; Room starts at schema v1 | `applicationId` changes in P0 ⇒ fresh install, no prior data under the new ID |
| Stock demo photo removal | P5, not P0 | 3 Robolectric tests capture via the stock fallback; it is removed together with the `FakeCameraSessionController` seam that replaces it |
| Re-save gallery export | Overwrite the snap's recorded `galleryUri` if still writable, else insert new | Avoids duplicate gallery copies per edit |
| Imported photo `createdAtMillis` | EXIF `DateTimeOriginal` if present, else import time | "Original capture time" for the timestamp stamp |
| Recent Captures order | `createdAtMillis DESC` (re-edit keeps position) | `createdAtMillis` is immutable |

## Phase Map
```mermaid
flowchart LR
  P0["P0 Bootstrap & Identity"] --> P1["P1 Hilt & Core"] --> P2["P2 Room & Storage"] --> P3["P3 Nav3 & Settings"]
  P3 --> P4["P4 Studio Session"] --> P5["P5 Camera Pipeline"] --> P6["P6 Shared Renderer"] --> P7["P7 Captures, Export, Share"] --> P8["P8 Hardening & Legacy Removal"]
```

---

## P0 — Bootstrap, Identity & AI Studio Cleanup
**Fixes:** H-11 · M-10 (AI artifacts, unused plugins/deps) · M-8 (`VIBRATE`) · C-7 (API 24–28 path eliminated by `minSdk 29`)

Tasks
1. Generate wrapper with local Gradle: `gradle wrapper --gradle-version 9.3.1 --distribution-type bin`; commit
   `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`; add `distributionSha256Sum`.
2. Identity: `namespace` + `applicationId` = `me.azraftaohid.snapnote`; `minSdk 29`; keep `compileSdk 36`,
   `targetSdk 36`; align `compileOptions` to Java 17. Mechanical package move of `main`, `test`, `androidTest` sources
   to `me.azraftaohid.snapnote` (imports/`R` only — the one legacy-wide edit allowed; zero logic changes).
3. Remove AI Studio ties: `google-services` + `secrets` plugins (root + app), `googleServices {}`/`secrets {}` blocks,
   `googleServices.missing.passthrough`, AI Studio comments, `metadata.json`, `.env.example`, `public/assets/aistudio/`.
   Unapply KSP (re-added in P1 at `>= 2.3.10`).
4. Delete commented deps and unused catalog entries: Retrofit, OkHttp, Moshi, Firebase*, Credentials, GoogleId,
   Play Services Location, Accompanist, `coil` v2, Room 2.7 entries.
5. Signing: delete `debugConfig` (use AGP default debug keystore); release `signingConfig` only when `KEYSTORE_PATH`,
   `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` exist. `.gitignore` += `*.jks`, `*.keystore`, `keystore.properties`.
6. R8: release `isMinifyEnabled = true`, `isShrinkResources = true`; `proguard-rules.pro` keeps line numbers.
7. Manifest: remove `VIBRATE`. Add `ManifestPolicyTest` (only `CAMERA` among `android.permission.*`; banned list absent).
8. Quality gates: apply `org.jlleitschuh.gradle.ktlint` `>= 14.1.0`; `.editorconfig` with
   `ktlint_function_naming_ignore_when_annotated_with = Composable`; `./gradlew ktlintGenerateBaseline`.
   `android.lint { abortOnError = true; baseline = file("lint-baseline.xml") }`; `./gradlew updateLintBaseline`.
9. Remove dead `SDK_INT >= Q` branches in `saveToMediaStore` (now always true).

Done
- [ ] `./gradlew --version` reports Gradle 9.3.1; `gradlew` committed and executable.
- [ ] `grep -rn "com.example\|aistudio\|google-services\|secrets" app/ build.gradle.kts settings.gradle.kts gradle/` → no hits.
- [ ] `./gradlew :app:dependencies --configuration releaseRuntimeClasspath` lists no `firebase`, `okhttp`, `retrofit`, `play-services`.
- [ ] Release APK built with R8 (`app/build/outputs/mapping/release/mapping.txt` exists).
- [ ] All 15 pre-existing tests + `ManifestPolicyTest` green.

Verify: `G` · `./gradlew testDebugUnitTest --tests "….ManifestPolicyTest"`

---

## P1 — Hilt, Dispatchers, Settings Store, Boundary Tests
**Fixes:** M-1 · H-12 (start: manual singleton removed, Compose-free model)

Tasks
1. Add Hilt `>= 2.59.2` (plugin `com.google.dagger.hilt.android`, `hilt-android`, `ksp(hilt-compiler)`,
   `hilt-android-testing`, `kspTest`) and KSP `>= 2.3.10`.
2. `SnapNoteApp` (`@HiltAndroidApp`, registered in manifest); `MainActivity`/`SettingsActivity` `@AndroidEntryPoint`.
3. `core.common`: `@IoDispatcher`, `@DefaultDispatcher`, `@ApplicationScope`, `Clock`, `AppResult`. Debug-only
   `StrictMode` (thread: disk reads/writes + `penaltyLog`; VM: leaked closables).
4. Move models to `core.model` (Compose-free); `TextFontOption → FontFamily` mapping to `core.designsystem`.
5. `core.datastore` + `core.data.SettingsRepository` (interface + impl) with `ReplaceFileCorruptionHandler` and
   `IOException` catch. Legacy `SnapNoteRepository` delegates settings to it.
6. `SnapNoteRepository` becomes `@Singleton @Inject`; delete `getInstance`; `SnapNoteViewModel` → `@HiltViewModel`.
7. Convert Robolectric tests to `@HiltAndroidTest` + `HiltAndroidRule(order = 0)` + `HiltTestApplication`.
8. Add `ArchitectureBoundaryTest` with a legacy allow-list (current god files) that may only shrink.

Done
- [ ] No `getInstance(` in `src/main`; corrupted settings file yields `SnapNoteSettings()` defaults, no crash.
- [ ] `core.model` has zero `androidx.compose` imports (enforced by test).

Verify: `G` · `./gradlew testDebugUnitTest --tests "….core.data.SettingsRepositoryTest" --tests "….ArchitectureBoundaryTest"`

---

## P2 — Room, Relative File Store, Backup Exclusions
**Fixes:** C-4 · H-1 · M-5 (filenames, immutable `createdAtMillis`, ordering, legacy double-burn) · M-6 (storage bounds, point decimation) · M-4 (durable pending delete)

Tasks
1. Room `>= 2.8.5` via KSP + `androidx.room` plugin, schemas in `app/schemas/`. Entities: `snaps` (id UUID,
   `baseFile`, `renderFile` relative, `createdAtMillis`, `updatedAtMillis`, `galleryUri?`, width, height, caption,
   `pendingDeleteAtMillis?`), `text_overlays`, `strokes` (packed float blob), `drafts`; FK cascades.
2. `core.storage.SnapFileStore`: UUID names under `filesDir/snaps|drafts`, temp-file + `fd.sync()` + rename, rejects
   absolute/`..` paths. `StrokeCodec` + `StrokeSimplifier` (min normalized distance).
3. `SnapRepository`: `Flow<List<Snap>>` ordered `createdAtMillis DESC` excluding pending deletes; save = new render
   file → `@Transaction` upsert (preserve `createdAtMillis`) → delete superseded file; `baseFile` required (no
   render-as-base fallback). Startup job on `@ApplicationScope`: finalize pending deletes, sweep unreferenced files.
4. `DraftRepository` (used from P4): create from file/bitmap, autosave doc, load, delete.
5. Legacy `SnapNoteRepository` delegates persistence to the new repositories; delete JSON/`org.json` index code.
6. Backup: `data_extraction_rules.xml` (cloud + device-transfer) and `backup_rules.xml` exclude `file:snaps/`,
   `file:drafts/`, `database:.`.

Done
- [ ] `grep -rn "snaps_index\|absolutePath" app/src/main` → no persistence hits.
- [ ] Concurrent save/delete test ends with a consistent DB and file set; re-save keeps `createdAtMillis` and list position.
- [ ] Deleting then killing the process (new repository instance) never resurrects the snap.

Verify: `G` · `./gradlew testDebugUnitTest --tests "….core.database.*" --tests "….core.storage.*" --tests "….core.data.SnapRepositoryTest" --tests "….BackupRulesTest"`

---

## P3 — Navigation 3 Single Activity, Settings Feature, Edge-to-Edge
**Fixes:** M-2 · H-3 · M-10 (`Crossfade` dual composition) · M-9 (Settings back description)

Tasks
1. Add `navigation3-runtime`/`navigation3-ui` `1.2.x`, `lifecycle-viewmodel-navigation3`,
   `hilt-lifecycle-viewmodel-compose`, Kotlin serialization plugin + `kotlinx-serialization-core`; bump Compose BOM
   and lifecycle to the versions Nav3 requires (pinned in catalog).
2. `navigation/`: `CameraKey`, `CapturesKey`, `StudioKey(draftId, snapId?)`, `SettingsKey`; `rememberNavBackStack` +
   `NavDisplay` with saveable-state + ViewModel-store decorators. Legacy Camera/Captures/Studio screens become
   entries fed by the activity-scoped legacy `SnapNoteViewModel` obtained at host level (temporary adapter).
3. Delete `Crossfade`, `WorkspaceStage` routing, and the central `BackHandler`; back = `NavDisplay.onBack`.
4. `feature.settings`: `SettingsRoute/Screen/ViewModel`; sliders hold local drag state, persist on
   `onValueChangeFinished`. Delete `SettingsActivity` + manifest entry.
5. `enableEdgeToEdge(SystemBarStyle.dark(TRANSPARENT), SystemBarStyle.dark(TRANSPARENT))`.

Done
- [ ] Manifest declares exactly one Activity; `SettingsRobolectricTest` drives Settings inside `MainActivity` with unchanged tags.
- [ ] Dragging a slider performs 0 writes until release, then exactly 1 (fake repository).
- [ ] Back stack (e.g. Camera → Captures → Settings) survives `scenario.recreate()`.

Verify: `G` · `./gradlew testDebugUnitTest --tests "….feature.settings.*" --tests "….navigation.NavigationRecreateTest"`

---

## P4 — Studio Session: ViewModel, Drafts, Save Safety, Unsaved Guard
**Fixes:** C-3 · C-5 · H-2 · M-4 (unsaved-edit dialog) · H-8 (undo coverage) · M-11 (style target) · H-10 (bitmap release)

Tasks
1. `feature.studio.StudioViewModel` (`@AssistedInject` with `StudioKey` + `SavedStateHandle`), immutable
   `StudioUiState`; legacy studio state removed from `SnapNoteViewModel`.
2. Drafts: legacy camera/import hand a Bitmap to `DraftRepository.createFromBitmap` on `@IoDispatcher` (adapter until
   P5), then navigate `StudioKey(draftId)`. Doc autosaves (debounced); VM restores from `draftId` on init.
3. Save: single-flight, scoped to `draftId`; `isSaving` disables Save/Share/Back/Retake; results for a stale session
   are dropped; failures (`IOException`, render `OutOfMemoryError`) map to an error snackbar, never a crash.
4. `isDirty` vs last saved doc; Back/Retake while dirty ⇒ Discard / Keep editing dialog; Discard deletes the draft.
5. Unified `applyEdit` history: text commit/move/scale/style/delete/stroke each push one snapshot; cap 50.
6. Style controls without an editing badge update only the pending style.
7. Bitmap reference released when the Studio entry is popped (no `capturedBitmap` in shared state).

Done
- [ ] Save-then-Retake test: completing save #1 never changes the session of capture #2; two distinct snaps persist.
- [ ] Repository failure ⇒ `isSaving == false`, error shown, app alive.
- [ ] New ViewModel with the same `SavedStateHandle` restores image + annotations (process-death simulation); `recreate()` keeps edits.
- [ ] Back with unsaved edits shows the dialog; clean Back does not.

Verify: `G` · `./gradlew testDebugUnitTest --tests "….feature.studio.*"`

---

## P5 — Camera Pipeline & Import
**Fixes:** C-1 · C-2 · C-6 · C-8 · H-5 · H-6 · H-10 (EXIF) · M-7

Tasks
1. `feature.camera`: `CameraViewModel`, `CameraScreen`, `CameraSessionController` interface + CameraX impl;
   `FakeCameraSessionController` via `@TestInstallIn` in tests.
2. Capture to `filesDir/drafts/<uuid>.jpg` via `OutputFileOptions`; `ResolutionSelector` with `ResolutionStrategy`.
3. `core.media.BoundedBitmapDecoder` (+ `androidx.exifinterface`) with the corrected EXIF table; used by camera and
   import. Import copies the picked URI into a draft file first.
4. Delete `img_sample_capture_*.jpg`, `loadStudioSampleBitmap`, `captureStudioSampleFrame`, `buildFallbackBitmap`,
   `imageProxyToOrientedBitmap`, and the legacy Bitmap→draft adapter. Failures ⇒ error UiState + snackbar.
5. Bind effect per `camera-and-media.md`: `awaitInstance`, PreviewView-keyed, `hasCamera` gating, Retry, error reset
   on Retry/lens change/`ON_RESUME`; `PERFORMANCE` mode; zoom clamp; `DisplayListener` rotation; executor lifecycle.
6. Permission re-check on `ON_RESUME`; permanently-denied CTA opens app settings; import usable without permission.
7. Migrate the 3 capture-dependent Robolectric tests to the fake controller (tags unchanged).

Done
- [ ] Decoding a generated 4000×3000 JPEG yields longest side ≤ 2048; all 8 EXIF orientations place corners correctly.
- [ ] Bind failure → Error → Retry → Bound in `CameraViewModelTest`; no permanent lockout path exists.
- [ ] `ArchitectureBoundaryTest` forbids `toBitmap()` and `decodeResource(`; no stock image in `res/`.
- [ ] Camera state survives `recreate()`; zoom chips only show supported ratios (fake zoom range).

Verify: `G` · `./gradlew testDebugUnitTest --tests "….core.media.*" --tests "….feature.camera.*"`

---

## P6 — Shared Renderer, Live Timestamp, Editing Gestures
**Fixes:** H-7 · H-8 (gestures) · M-11 (dot/arrow) · M-5 (stamp uses `createdAtMillis`) · H-9 (Studio top bar)

Tasks
1. `core.rendering.AnnotationRenderSpec` + `AnnotationRenderer` (android `Canvas`). Export and Studio preview both
   call it; delete `drawSketchStrokeOnCanvas`, `drawSmoothComposePath`, committed-badge drawing, and the repository's
   private renderer.
2. Fonts: one weight per static TTF; live text field uses `FontFamily(spec.typeface(…))`; remove `isFakeBoldText`.
3. Timestamp: `TimestampFormatter(locale, is24h)` over `createdAtMillis`; drawn live in preview.
4. Gestures: no visual-only auto-lift (keep the badge visible via IME-aware canvas offset instead); drag state cleared
   in `finally`; badges ignore input in SKETCH; tap = dot; short arrows dropped.
5. Studio top bar: Undo/Redo/Share/Save visible, Settings + Clear in overflow; all targets ≥ 48dp at `w320dp`.

Done
- [ ] Renderer test: identical normalized-pixel colors at 400×500 and 800×1000; banner text color matches spec for all 8 palette colors.
- [ ] `TimestampFormatterTest`: `en_US` 12h vs `de_DE` 24h; saved stamp equals `createdAtMillis`, not save time.
- [ ] Gesture tests: stroke across a badge in SKETCH mode is recorded; cancelled drag hides the trash zone.
- [ ] `@Config(qualifiers = "w320dp-h640dp")` top-bar test: every action displayed and ≥ 48dp.

Verify: `G` · `./gradlew testDebugUnitTest --tests "….core.rendering.*" --tests "….feature.studio.*"`

---

## P7 — Recent Captures, MediaStore Export, Share
**Fixes:** H-4 · C-7 (truthful export result) · M-3 · M-6 (`IS_PENDING` orphans)

Tasks
1. `feature.captures`: `CapturesViewModel`, Coil 3 `AsyncImage` (`io.coil-kt.coil3:coil-compose` only) on render
   files; delete `LruCache`, `getCachedThumbnail`, `produceState` loaders; undo-delete via soft delete.
2. `core.media.MediaStoreExporter` over `MediaStoreClient`: pending cycle, delete on failure, overwrite recorded
   `galleryUri` or insert new. Export only on explicit Save; distinct copy for in-app-only success.
3. `ShareIntentFactory`: stored render file, or dirty Studio → `cacheDir/shared/<uuid>.jpg`; `ClipData`, read grant,
   chooser, `ActivityNotFoundException` snackbar; startup purge of shared files > 24 h. Share never calls the exporter.
4. Delete remaining legacy `SnapNoteRepository` export/share code and `MainActivity` `runCatching { startActivity }`.

Done
- [ ] Re-editing a snap changes its card's image model (new render file) — asserted at `CapturesViewModel` level.
- [ ] Exporter failure mid-write deletes the row (fake client records `delete(uri)`); success clears `IS_PENDING`.
- [ ] Sharing from Studio/Captures makes 0 exporter calls and 0 DB writes; intent has `ClipData` + `FLAG_GRANT_READ_URI_PERMISSION`.

Verify: `G` · `./gradlew testDebugUnitTest --tests "….feature.captures.*" --tests "….core.media.MediaStoreExporterTest" --tests "….core.media.ShareIntentFactoryTest"`

---

## P8 — Platform Hardening & Legacy Removal
**Fixes:** H-12 (closure) · H-9 (all screens) · M-8 · M-9 · M-10 (remaining dead code)

Tasks
1. Insets: single strategy per screen, remove `safeDrawing` + `navigationBarsPadding` double padding,
   `displayCutoutPadding()` on all top bars; landscape layouts for Camera/Studio/Captures/Settings.
2. Monochrome launcher vector `ic_launcher_monochrome.xml`.
3. Accessibility: 48dp everywhere, selectable swatches with color names, single-node switch/radio rows, shutter keeps
   description while capturing.
4. Strings: move all hardcoded UI text/enum labels to resources with `<plurals>`; locale-aware dates; delete unused
   strings/colors and `Theme.MyApplication`/`MyApplicationTheme` placeholder names.
5. Delete legacy `ui/` package, `SnapNoteViewModel`, `SnapNoteRepository`, unused `StudioBottomToolDock` params; empty
   `ArchitectureBoundaryTest` allow-list (≤ 500 lines per file); delete ktlint + Lint baselines.
6. Re-verify R8 release (no added keep rules without justification).

Done
- [ ] `lint-baseline.xml` and ktlint baseline removed; `./gradlew ktlintCheck lintRelease` green without them.
- [ ] `ArchitectureBoundaryTest` allow-list empty; no Kotlin file > 500 lines.
- [ ] Every screen passes `recreate()` + 48dp + landscape (`qualifiers = "land"`) tests.
- [ ] Manual release smoke checklist (device): capture, import, annotate, rotate mid-edit, save, re-edit, share, delete/undo, TalkBack pass — results recorded in the PR.

Verify: `G` · `./gradlew lintRelease` · `./gradlew testDebugUnitTest --tests "….ArchitectureBoundaryTest"`

---

## Audit Traceability
| ID | Finding (short) | Phase | Done criterion |
| :--- | :--- | :--- | :--- |
| C-1 | Full-res `toBitmap()` OOM | P5 | File capture + bounded decode ≤ 2048; `toBitmap()` forbidden |
| C-2 | Main-thread density-scaled sample decode | P5 | Sample image + loader deleted; `decodeResource(` forbidden |
| C-3 | Save-then-Retake cross-snap corruption | P4 | Session-keyed save test passes |
| C-4 | Non-atomic JSON index, races | P2 | Room transactions + atomic files; concurrency test |
| C-5 | Uncaught save exceptions | P4 | Failure ⇒ error state, no crash |
| C-6 | Permanent camera lockout | P5 | Error → Retry → Bound test |
| C-7 | Silent export failure + false toast | P0 (API ≤ 28 removed), P7 | Exporter `Result` drives copy |
| C-8 | Silent stock-photo fallback | P5 | Fallback code + asset deleted; error UiState |
| H-1 | Photos in Auto Backup | P2 | `BackupRulesTest` |
| H-2 | Process death loses edits | P4 | Draft restore test |
| H-3 | Invisible system bar icons | P3 | `SystemBarStyle.dark` in sole Activity |
| H-4 | Stale thumbnails | P7 | Coil 3 + new render file per save |
| H-5 | Bind before `PreviewView` | P5 | PreviewView-keyed bind effect |
| H-6 | Permission never refreshed | P5 | `ON_RESUME` re-check + settings CTA |
| H-7 | WYSIWYG divergences | P6 | Single renderer, scale-invariance test |
| H-8 | Gesture & undo defects | P4 (undo), P6 (gestures) | History + gesture tests |
| H-9 | Top-bar overflow, < 48dp targets | P6 (Studio), P8 (all) | 320dp + 48dp tests |
| H-10 | EXIF swap, bitmap retention | P4 (release), P5 (EXIF) | 8-orientation test; bitmap released on pop |
| H-11 | Unhardened/unbuildable release | P0 | Wrapper, R8, env signing, identity |
| H-12 | God files, singleton, coupling | P1 (start), P8 (closure) | Boundary test, empty allow-list |
| M-1 | DataStore `IOException` | P1 | Corruption test ⇒ defaults |
| M-2 | Per-frame slider writes, no VM | P3 | 0-then-1 write test; `SettingsViewModel` |
| M-3 | Share re-saves, no `ClipData` | P7 | 0 exporter calls; `ClipData` asserted |
| M-4 | No unsaved guard; pending delete lost | P2 (durable delete), P4 (guard) | Restart test; dialog test |
| M-5 | Timestamp names, `createdAt` overwrite, stamp time | P2, P6 | UUID names; immutable `createdAtMillis`; stamp test |
| M-6 | Pending orphans, unbounded storage | P2 (sweep, decimation), P7 (`IS_PENDING`) | Sweep test; exporter failure test |
| M-7 | `COMPATIBLE` mode, zoom, rotation, executor | P5 | `PERFORMANCE`, clamp test, `DisplayListener` |
| M-8 | Monochrome icon, insets, `VIBRATE` | P0 (`VIBRATE`), P8 | `ManifestPolicyTest`; vector monochrome |
| M-9 | A11y & i18n gaps | P3 (Settings back), P8 | Semantics/48dp tests; strings in resources |
| M-10 | Unused plugins, AI docs, dead code, `Crossfade` | P0, P3, P8 | Grep/dependency checks; `Crossfade` gone |
| M-11 | Dot/arrow bugs; style hits `lastOrNull()` | P4 (style), P6 (dot/arrow) | Style-target + arrow tests |
