# Prompt 02 — Phase 2: Camera Screen Redesign

> Copy and send everything below the divider to **Claude Opus 5.5** (after Phase 1 is complete). Attach `docs/ui-redesign/mockups/mockup_camera.jpg` if your client supports image input.

---

You are implementing **Phase 2 (Camera Screen Redesign)** of the SnapNote Camera UI redesign in `/home/coder/project/snapnote-android`.

## Required Reading (Read First)
1. `AGENTS.md`, `.agents/rules/architecture.md`, `.agents/rules/camera-and-media.md`, `.agents/rules/security-and-platform.md`, `.agents/rules/testing-and-build.md`
2. `docs/ui-redesign/DESIGN_SYSTEM.md` and `docs/ui-redesign/SCREEN_SPECS.md` (Section 1: Camera)
3. Visual reference: `docs/ui-redesign/mockups/mockup_camera.jpg`
4. Current Camera files:
   - `app/src/main/java/me/azraftaohid/snapnote/feature/camera/CameraUiState.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/camera/CameraViewModel.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/camera/CameraScreen.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/camera/CameraPortraitLayout.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/camera/CameraLandscapeLayout.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/camera/CameraTopHudBar.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/camera/CameraControls.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/camera/CameraComponents.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/camera/CameraViewfinder.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/camera/CameraViewfinderLayout.kt`
5. Existing Camera tests under `app/src/test/java/me/azraftaohid/snapnote/feature/camera/`

## Scope (Phase 2 Only)
Redesign `feature.camera` (portrait + landscape) and its strings/tests to match `SCREEN_SPECS.md` §1 and `mockup_camera.jpg`.

### Tasks
1. **ViewModel & State (`CameraUiState.kt`, `CameraViewModel.kt`)**:
   - Add `val latestSnapRenderFile: File? = null` to `CameraUiState`. Populate it from `snapRepository.snaps` (`snaps.firstOrNull()?.renderFile?.let(snapFileStore::snapFile)`) when collecting snaps in `CameraViewModel` (never perform file I/O on Main thread — resolving the `File` reference is non-blocking, and Coil decodes bounded on IO).
   - Add `fun onSelectPostCaptureMode(behavior: PostCaptureBehavior)` to `CameraViewModel` (persists via `settingsRepository.updatePostCaptureBehavior(behavior)`, emits `SETTINGS_UPDATE_FAILED` snackbar on `AppResult.Error`). Keep `onCyclePostCaptureMode()` intact for landscape/compact cycle use if needed.
2. **Minimal Top HUD (`CameraTopHudBar.kt`)**:
   - Left: Frosted `"Import"` pill (`SurfaceScrim`, `HairlineBorder`, `heightIn(min = 48.dp)`, `testTag = "import_photo_button"`). On narrow viewports (`< 360.dp`), collapse gracefully to a `48.dp` frosted icon circle so top HUD never crowds.
   - Right: Three frosted `48.dp` (`40.dp` visual) circular controls: Aspect Ratio (`toggle_aspect_ratio_button`), Flash (`toggle_flash_button`), and Settings (`open_settings_button`). Use `HairlineBorder` by default; tint active Flash / non-4:3 ratio with `ShutterAmber`.
   - Keep animated `flash_status_pill` and `aspect_ratio_status_pill` below the bar using `SurfaceScrim` + `HairlineBorder`.
3. **Quiet Viewfinder & Composition Grid (`CameraComponents.kt`, `CameraViewfinder.kt`)**:
   - Soften `CompositionGridOverlay` hairlines to `Color.White.copy(alpha = 0.14f)` and remove the persistent bright amber center cross reticle.
   - Refine `focus_reticle_ring` to crisp minimal corner brackets on tap-to-focus.
4. **Thumb-Zone Zoom & Post-Capture Mode Rail (`CameraControls.kt`, `CameraPortraitLayout.kt`)**:
   - Refine `ZoomTogglePill` to `SurfaceScrim` + `HairlineBorder` with subtle elevated pill + `ShutterAmber` text on the selected option (`zoom_toggle_pill`, `zoom_option_*`, `>= 48.dp` targets).
   - Add a sleek 3-option `PostCaptureModeRail` (`testTag = "post_capture_mode_rail"`, `selectableGroup()`) directly above the shutter row:
     - `Text` (`post_capture_mode_instant_text`), `Sketch` (`post_capture_mode_freehand_sketch`), `Ask` (`post_capture_mode_ask_every_time`).
     - Each option `>= 48.dp` touch target, `Role.RadioButton`. Active item shows bold `TextPrimaryDark` label + `4.dp` dot underneath (`ShutterAmber` for Text/Ask, `StudioCyan` for Sketch); inactive uses `TextMutedDark`.
   - Ensure `PortraitZoomAndControlsOverlay` still places `zoom_toggle_pill` **strictly inside** `viewfinder_frame_container` AND strictly above `post_capture_mode_rail`, `camera_workflow_hint_pill` (when enabled), and the shutter deck across both `w411dp-h891dp` and `w360dp-h640dp` for all 4 aspect ratios!
5. **Symmetrical 3-Slot Bottom Shutter Deck (`CameraPortraitLayout.kt`, `CameraControls.kt`)**:
   - Remove the cluttered tiny text labels (`Import`, `Flip`, `Snaps`) under bottom icons; preserve all TalkBack `contentDescription`s.
   - **Left**: `SnapsThumbnailButton` (`testTag = "open_recent_snaps_button"`, `>= 48.dp` touch target, `52.dp` visual `RoundedCornerShape(14.dp)` preview). Renders bounded Coil `AsyncImage` of `uiState.latestSnapRenderFile` when present (fallback to subtle `ObsidianSurfaceVariant` + `Collections` icon), with `ShutterAmber` count `Badge` when `savedSnapCount > 0`.
   - **Center**: Redesigned `ShutterReleaseButton` (`testTag = "capture_shutter_button"`, `80.dp`): crisp `2.5.dp` white outer ring, `4.dp` breathing gap, solid inner circle (`ShutterAmber` for Text/Ask, `StudioCyan` for Sketch) with a single centered dark glyph (`TextFields` / `Brush` / `PhotoCamera`, `24.dp`) — **no `8sp` text inside the shutter**. Keep `CircularProgressIndicator` and `stateDescription` while `isCapturing`.
   - **Right**: Clean `52.dp` frosted circular **Flip Lens** button (`switch_camera_lens_button`).
6. **Landscape Parity (`CameraLandscapeLayout.kt`)**:
   - Update top HUD (`compactVertical = true`) and right control deck to use the redesigned thumbnail button, shutter button, frosted lens flip, and compact post-capture mode selector without clipping or overlapping on landscape viewports.
7. **Strings (`res/values/strings.xml`)**:
   - Add `camera_mode_text`, `camera_mode_sketch`, `camera_mode_ask`.
   - Audit for any now-unused camera strings (e.g., `shutter_label_*`, `camera_action_flip`, `camera_action_snaps` if unused) and remove them cleanly if and only if no code/test references them, keeping Android Lint `UnusedResources` 100% green.
8. **Tests**:
   - Update `CameraPortraitZoomPlacementTest.kt`: remove `"import_photo_button"` from `lowerControlTags` (verify it stays above/non-overlapping with `zoom_toggle_pill`), and add `"post_capture_mode_rail"` to `lowerControlTags`.
   - Update any test assertions in `CameraScreenTest.kt` / `CameraScreenLandscapeTest.kt` affected by moving post-capture mode to the thumb-zone mode rail (never weaken assertions — assert the new direct mode selection, 48dp targets, and thumbnail button semantics).
   - Add tests in `CameraViewModelTest.kt` for `onSelectPostCaptureMode` and `latestSnapRenderFile`.

## Verification Gate (Mandatory Before Finishing)
```bash
./gradlew ktlintCheck lintDebug testDebugUnitTest
./gradlew lintRelease assembleDebug assembleRelease
```
Report exact commands and outcomes.
