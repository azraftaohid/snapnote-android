# SnapNote Camera — Agent Guide

Offline Android camera that opens text/sketch annotation tools right after capture and saves editable snaps on-device.

## Verify (mandatory before declaring any task done)
Phase 0 of `docs/REFACTOR_PLAN.md` creates `./gradlew`, `ktlintCheck` (legacy path filter), and Android Lint. Until
Phase 0 lands, the only allowed build action is `gradle wrapper --gradle-version 9.3.1` (JDK 21 for Robolectric API 36
tests, or JDK 17 with `robolectric.properties` `sdk=35`).

```bash
./gradlew ktlintCheck lintDebug testDebugUnitTest        # every change
./gradlew assembleDebug assembleRelease                  # + any change to Gradle, manifest, res, DI, Room, NavKeys, R8
./gradlew testDebugUnitTest --tests "<fully.qualified.Test>"   # iterate; then rerun the full gate
```
- Done = full gate green, with exact commands and results reported. Manual/device checks are listed separately, never implied.
- Never `@Ignore`, delete, or weaken an existing test to get green.
- No line-numbered ktlint/Lint baselines on legacy god files: scope exclusions to legacy file paths (may only shrink),
  and never run global `./gradlew ktlintFormat` until all legacy exclusions are removed.

## Red Lines (never cross)
1. **Offline only.** The only `android.permission.*` is `CAMERA`. No `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`,
   storage or `READ_MEDIA_*` permissions. No OkHttp/Retrofit/Ktor/Firebase/Play Services/`coil-network-*`.
2. **No Main-thread I/O.** Bitmap decode/encode, file, Room, DataStore, and ContentResolver work runs on the injected
   `@IoDispatcher`. Never `ImageProxy.toBitmap()` on full-res frames; never decode without bounds.
3. **No silent fallbacks.** Never substitute a bundled/stock/preview image for a failed capture or import. Never show
   "Saved"/"Exported" unless that operation's result succeeded.
4. **No hardcoded secrets or paths.** No keystores, passwords, API keys, or `.env` in VCS. Persist only relative,
   UUID-named filenames under `filesDir`; never absolute paths.
5. **No MediaStore orphans or destructive overwrites.** Insert new rows with `IS_PENDING=1`, clear on success, and
   `delete(uri)` on new-row failure. If overwriting an existing `galleryUri` fails, NEVER delete the user's prior photo.
6. **Build constraints.** AGP 9 built-in Kotlin: no `org.jetbrains.kotlin.android`, no `kapt`. KSP only. No
   `GlobalScope`, no manual singletons, no new Activities. Never swallow `CancellationException`.
7. **Never lose user work.** Back/Retake with unsaved edits must confirm; drafts flush on `ON_STOP` and survive
   rotation and process death.

## Strangler Fig Rule
- Work only inside the current phase of `docs/REFACTOR_PLAN.md`; name the phase (e.g. `P4`) in plans and commits.
- Every new or edited file follows the target architecture in `.agents/rules/architecture.md`.
- Do not refactor, reformat, rename, or "tidy" legacy files outside the current task. Touch legacy code only to wire
  an adapter to new code.
- Delete legacy code in the phase that replaces it, in the same change that removes its last caller.
- Existing Compose `testTag`s are a contract: renaming one requires updating its tests in the same change.
- Do not add a dependency that is not named in the plan without first adding it to the plan.

## Rule Index
| Load when working on… | File |
| :--- | :--- |
| Packages, ViewModels, UDF state, Hilt, Navigation 3, Room, DataStore, drafts, rotation | `.agents/rules/architecture.md` |
| CameraX, permissions, import, decoding/EXIF, rendering, timestamp, thumbnails, MediaStore, share | `.agents/rules/camera-and-media.md` |
| Manifest, permissions, backup rules, R8, edge-to-edge/insets, accessibility, strings | `.agents/rules/security-and-platform.md` |
| Gradle, catalog, ktlint/Lint, tests, verification gate | `.agents/rules/testing-and-build.md` |
| Phase scope, audit IDs (C-*, H-*, M-*), Done criteria | `docs/REFACTOR_PLAN.md` |
