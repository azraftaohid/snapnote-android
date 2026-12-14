# Prompt 03 — Phase 3: Studio Annotation Editor Redesign

> Copy and send everything below the divider to **Claude Opus 5.5** (after Phase 1 is complete). Attach `docs/ui-redesign/mockups/mockup_studio.jpg` if your client supports image input.

---

You are implementing **Phase 3 (Studio Annotation Editor Redesign)** of the SnapNote Camera UI redesign in `/home/coder/project/snapnote-android`.

## Required Reading (Read First)
1. `AGENTS.md`, `.agents/rules/architecture.md`, `.agents/rules/camera-and-media.md`, `.agents/rules/security-and-platform.md`, `.agents/rules/testing-and-build.md`
2. `docs/ui-redesign/DESIGN_SYSTEM.md` and `docs/ui-redesign/SCREEN_SPECS.md` (Section 2: Studio)
3. Visual reference: `docs/ui-redesign/mockups/mockup_studio.jpg`
4. Current Studio files:
   - `app/src/main/java/me/azraftaohid/snapnote/feature/studio/StudioScreen.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/studio/StudioTopBar.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/studio/StudioCanvasStage.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/studio/StudioToolPanels.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/studio/StudioComponents.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/studio/StudioStageOverlays.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/studio/StudioTextOverlayLayer.kt`
5. Existing Studio tests under `app/src/test/java/me/azraftaohid/snapnote/feature/studio/` (especially `StudioCompactTopBarTest.kt`, `StudioScreenTest.kt`, `StudioScreenLandscapeTest.kt`, `StudioTextCursorTest.kt`)

## Scope (Phase 3 Only)
Redesign `feature.studio` (top bar, floating vertical edge size/stroke slider, modular bottom & landscape side tool docks, overlays) while keeping every gesture, undo/redo, draft autosave, IME pan, and `w320dp` guarantee intact.

### Tasks
1. **Top Action Bar (`StudioTopBar.kt`)**:
   - Left: Clean frosted circular `Retake` button (`retake_photo_button`, `48.dp` touch / `40.dp` visual, `HairlineBorder` — no harsh amber border).
   - Center: Grouped dark capsule (`ObsidianSurfaceVariant`, `RoundedCornerShape(50)`, `1.dp` `HairlineBorder`) holding `Undo` (`undo_button`) and `Redo` (`redo_button`) separated by a subtle `1.dp` vertical `HairlineDivider`, each maintaining `>= 48.dp` touch size.
   - Right:
     - `Share` circular icon button (`share_snap_button`).
     - **Responsive Warm Amber `Save` CTA (`save_snap_button`)**:
       - Use `BoxWithConstraints` (or pass `availableWidth` from `StudioScreen`):
       - When width `>= 360.dp`: Warm Amber pill (`ShutterAmber`, `RoundedCornerShape(50)`, `height = 38.dp` inside `48.dp` min touch box) with Check/Download icon + `"Save"` (`R.string.studio_save_short`, `OnShutterAmber`, `labelLarge`).
       - When width `< 360.dp` (e.g., `w320dp` in `StudioCompactTopBarTest`): Compact `40.dp` Warm Amber circular icon button inside `48.dp` touch target so all 6 visible buttons (`retake`, `undo`, `redo`, `share`, `save`, `overflow`) fit within `320.dp` with zero clipping or overlap!
       - Preserve `contentDescription = save_annotated_photo` and `stateDescription = studio_saving_state` while `isSaving`.
     - `Overflow` (`studio_overflow_button`) opening `ObsidianElevated` `DropdownMenu` (`clear_annotations_button`, `editor_settings_button`).
2. **Floating Vertical Edge Size / Stroke Slider (new `feature/studio/StudioEdgeSlider.kt` + `StudioCanvasStage.kt`)**:
   - Mount on `Alignment.CenterStart` inside `StudioCanvasStage` (`padding(start = 6.dp)`), visible when `(activeTool == TEXT || activeTool == SKETCH) && !isLoading && draggingTextId == null`.
   - Visual design: translucent frosted vertical capsule (`SurfaceScrim`, `1.dp` `HairlineBorder`, `RoundedCornerShape(50)`), visual width `28.dp` inside a **`>= 48.dp` touch width**, responsive height clamped safely `(stageHeightDp - 48.dp).coerceIn(112.dp, 184.dp)` so it stays usable when IME is open or in landscape.
   - Displays a crisp track fill from bottom up + live numeric readout pill (`"24"` in `ShutterAmber` for Text; `"6dp"` in `StudioCyan` for Sketch).
   - Gesture & accessibility contract:
     - `pointerInput` handles vertical drag & tap, consuming pointer events so dragging the slider **never** triggers sketch drawing or canvas taps underneath.
     - Calls `onChangeTextSize` + `onTextSizeChangeFinished` (on drag end/cancel/setProgress) in Text mode; calls `onChangeBrushWidth` in Sketch mode.
     - Exposes `progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange)` and `setProgress { target -> ... }` semantics so TalkBack and Compose tests (`performSemanticsAction(SemanticsActions.SetProgress)`) work identically to M3 `Slider`.
     - Preserves exact `testTag`s: `"editor_text_size_slider"` (Text mode) and `"editor_brush_width_slider"` (Sketch mode) and existing `contentDescription`s.
3. **Photo Canvas Stage Refinement (`StudioCanvasStage.kt`, `StudioStageOverlays.kt`)**:
   - Use matte `#0B0C0E` stage surround, clean `RoundedCornerShape(16.dp)` frame with `1.dp` `HairlineBorder` (no thick box outline).
   - Polish `StudioDragToTrashZone`, `StudioWorkflowHintPill`, and `StudioSavedBanner` with `SurfaceScrim` / matte surfaces and hairline borders.
4. **Modular Bottom Dock & Landscape Side Dock (`StudioToolPanels.kt`, `StudioComponents.kt`)**:
   - Remove the cramped horizontal sliders from `TextToolControlPanel` and `SketchToolControlPanel` (since they now live cleanly on the floating edge slider!).
   - **Text Panel (`TextToolControlPanel`)**:
     - Row 1 (clean horizontal strip with visual grouping — no heavy M3 `FilterChip` borders):
       - Compact `+ Text` pill (`add_another_text_button`, `ObsidianSurfaceVariant`, `HairlineBorder`, `ShutterAmber` icon/text).
       - Grouped dark capsule containing the 4 background styles (`Glass`, `Solid`, `Shadow`, `Stamp`, preserving `editor_text_bg_*` tags; active uses `ShutterAmberContainer` + `1.dp` `ShutterAmber` border).
       - Grouped dark capsule containing the 4 fonts (`Grotesk`, `Jakarta`, `Marker`, `Mono`, rendered in their actual `FontProvider` family, preserving `editor_text_font_*` tags; active uses subtle `ObsidianElevated` + `ShutterAmber` or `TextPrimaryDark` accent).
     - Row 2: Full-width `ColorSwatchRow` (`editor_text_color_0..7`).
   - **Sketch Panel (`SketchToolControlPanel`)**:
     - Row 1: 4 tactile icon + label brush pills (`Pen` / `Edit`, `Marker` / `BorderColor`, `Arrow` / `NorthEast`, `Glow` / `AutoAwesome`), preserving `editor_brush_type_*` tags and `>= 48.dp` touch height. Active brush uses `StudioCyanContainer` + `1.dp` `StudioCyan` border + `StudioCyan` icon/text (disciplined secondary accent).
     - Row 2: Full-width `ColorSwatchRow` (`editor_brush_color_0..7`).
   - **Mode Switcher (`StudioModeTabBar`)**:
     - Compact centered capsule (`widthIn(max = 260.dp)` portrait, full width in landscape side dock, `ObsidianSurfaceVariant`, `RoundedCornerShape(50)`, `1.dp` `HairlineBorder`, `4.dp` padding):
       - `Text` (`mode_tab_text`): active `ShutterAmber` / `OnShutterAmber`.
       - `Sketch` (`mode_tab_sketch`): active `StudioCyan` / `OnStudioCyan`.
     - Uses concise labels (`R.string.studio_mode_text_short`, `R.string.studio_mode_sketch_short`).
5. **Strings (`res/values/strings.xml`)**:
   - Add `studio_save_short`, `studio_mode_text_short`, `studio_mode_sketch_short`. Remove any strings that become completely unused so Android Lint `UnusedResources` stays clean.
6. **Tests**:
   - Verify `StudioCompactTopBarTest.kt` (`w320dp-h640dp`) passes without weakening any assertion.
   - Add tests verifying the floating vertical edge slider (`editor_text_size_slider` and `editor_brush_width_slider`): `>= 48.dp` touch width, visible in Text & Sketch modes, hidden while dragging text to trash, and `SetProgress` updates text size / brush width accurately.
   - Ensure `StudioScreenTest.kt`, `StudioScreenLandscapeTest.kt`, and `StudioTextCursorTest.kt` all pass.

## Verification Gate (Mandatory Before Finishing)
```bash
./gradlew ktlintCheck lintDebug testDebugUnitTest
./gradlew lintRelease assembleDebug assembleRelease
```
Report exact commands and outcomes.
