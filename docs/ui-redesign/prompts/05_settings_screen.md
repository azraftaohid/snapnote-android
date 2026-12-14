# Prompt 05 — Phase 5: Settings Screen Redesign

> Copy and send everything below the divider to **Claude Opus 5.5** (after Phase 1 is complete). Attach `docs/ui-redesign/mockups/mockup_settings.jpg` if your client supports image input.

---

You are implementing **Phase 5 (Settings Screen Redesign)** of the SnapNote Camera UI redesign in `/home/coder/project/snapnote-android`.

## Required Reading (Read First)
1. `AGENTS.md`, `.agents/rules/architecture.md`, `.agents/rules/security-and-platform.md`, `.agents/rules/testing-and-build.md`
2. `docs/ui-redesign/DESIGN_SYSTEM.md` and `docs/ui-redesign/SCREEN_SPECS.md` (Section 4: Settings)
3. Visual reference: `docs/ui-redesign/mockups/mockup_settings.jpg`
4. Current Settings files:
   - `app/src/main/java/me/azraftaohid/snapnote/feature/settings/SettingsScreen.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/settings/SettingsSections.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/settings/SettingsComponents.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/settings/BackupSection.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/core/rendering/AnnotationRenderSpec.kt`
5. Existing tests:
   - `app/src/test/java/me/azraftaohid/snapnote/feature/settings/SettingsScreenTest.kt`
   - `app/src/test/java/me/azraftaohid/snapnote/feature/settings/SettingsScreenLandscapeTest.kt`
   - `app/src/test/java/me/azraftaohid/snapnote/SettingsRobolectricTest.kt`

## Scope (Phase 5 Only)
Redesign `feature.settings` to eliminate nested cards-inside-cards, introduce the compact 3-way segmented `After Capture` selector, add real-time **Text Defaults** and **Sketch Defaults** live preview banners, and calm the Backup & Reset footer — while preserving all DataStore persistence semantics (sliders persist on `onValueChangeFinished`), TalkBack merged rows, backup import/export dialogs, and existing `testTag`s.

### Tasks
1. **Flat Grouped Section Architecture (`SettingsComponents.kt`, `SettingsScreen.kt`)**:
   - Replace `SettingsSectionCard` with `StudioSectionGroup` (from `core.designsystem`, uppercase monospace eyebrow above unified `#14161A` `RoundedCornerShape(20.dp)` container with `1.dp` `HairlineBorder`).
   - Refactor `SettingSwitchRow` into a **flat** row inside the group (no nested `ObsidianElevated` rounded box background; separate consecutive rows with `StudioHairlineDivider()`). Preserve `heightIn(min = 48.dp)`, row-level `toggleable(role = Role.Switch)`, `onCheckedChange = null` on `Switch`, and all existing `testTag`s.
   - Update `SettingsConfirmDialog` and `BackupImportDialogs` to use `ObsidianElevated` surface, `20.dp` radius, and `1.dp` `HairlineBorder`.
2. **After Capture Section (`SettingsSections.kt`)**:
   - Replace the 3 large stacked radio cards with a compact 3-way `StudioSegmentedControl` (`Text`, `Sketch`, `Ask`):
     - Preserve exact testTags: `setting_behavior_instant_text`, `setting_behavior_freehand_sketch`, `setting_behavior_ask_every_time` and `Role.RadioButton` + `selectableGroup()`.
     - Active fill: `ShutterAmber` for `Text` & `Ask`, `StudioCyan` for `Sketch`.
   - Render a single crisp helper caption underneath showing `stringResource(settings.postCaptureBehavior.descriptionRes())`.
   - Separate with `StudioHairlineDivider()` followed by the flat `Auto-Open Keyboard` switch row (`setting_auto_keyboard_switch`).
3. **Text Defaults Section + Live Preview (`SettingsSections.kt`)**:
   - Add a **Live Text Preview Banner** (`testTag = "settings_text_live_preview"`, `76.dp`–`84.dp` height, `RoundedCornerShape(14.dp)`, subtle dark gradient backdrop with `HairlineBorder`) at the top of the card:
     - Renders a live Compose badge reflecting `defaultTextBgStyle` (using `AnnotationRenderSpec.textColorArgb`, `textContainerColorArgb`, `textCornerRadiusDp`), `defaultTextFont` (`toComposeFontFamily()`), `defaultTextColorArgb`, and `defaultTextSizeSp` (clamped proportionally inside the preview banner so `48sp` never clips vertically), displaying `stringResource(R.string.settings_text_preview_sample_format, textSizeSliderValue.roundToInt())`.
   - Below `StudioHairlineDivider()`:
     - Compact **Style** pill row (`setting_text_bg_*`),
     - Compact **Font** pill row (`setting_text_font_*` rendered in their own font family),
     - **Size** row (`setting_text_size_slider`, `ShutterAmber` slider + right-aligned `24 sp` readout, persists on `onValueChangeFinished`),
     - **Color** row (`ColorSwatchRow`, `setting_text_color_0..7`).
4. **Sketch Defaults Section + Live Preview (`SettingsSections.kt`)**:
   - Add a **Live Brush Preview Banner** (`testTag = "settings_sketch_live_preview"`, `68.dp` height, `RoundedCornerShape(14.dp)`, subtle dark canvas strip with `HairlineBorder`) at the top of the card:
     - Draws a smooth sample normalized curve (or straight arrow for `ARROW_CALLOUT`) using Compose `Canvas` reflecting `defaultBrushType` (`INK_PEN`, `HIGHLIGHTER`, `ARROW_CALLOUT`, `NEON_GLOW`), `defaultBrushColorArgb`, and `brushWidthSliderValue` live as the user adjusts the slider or picks colors!
   - Below `StudioHairlineDivider()`:
     - Compact **Brush** pill row (`setting_brush_type_*`, `StudioCyan` active tint),
     - **Width** row (`setting_brush_width_slider`, `StudioCyan` slider + right-aligned `6 dp` readout, persists on `onValueChangeFinished`),
     - **Color** row (`ColorSwatchRow`, `setting_brush_color_0..7`).
5. **Camera & Export Section (`SettingsSections.kt`)**:
   - Compact **Aspect Ratio** 4-segment pill selector (`4:3`, `16:9`, `1:1`, `Full`, preserving `setting_aspect_ratio_*` tags).
   - `StudioHairlineDivider()` followed by flat toggle rows (`setting_timestamp_switch`, `setting_grid_switch`, `setting_haptics_switch`, `setting_workflow_hints_switch`) separated by hairlines.
6. **Backup & Data / Reset Sections (`BackupSection.kt`, `SettingsScreen.kt`)**:
   - Refactor `BackupSection` into a clean `StudioSectionGroup` with flat interactive list rows (`export_settings_button`, `export_all_button`, `import_backup_button`, `minHeight = 52.dp`, leading icon + title/subtitle + trailing chevron, separated by hairlines) plus the unencrypted notice footer text and inline busy progress row.
   - Group `Clear All Snaps` (`clear_all_snaps_button`, `CoralAlert`) and `Reset to Defaults` (`reset_settings_button`, `ShutterAmber`) into a clean flat `StudioSectionGroup` at the bottom instead of separate full-width outlined buttons.
7. **Strings (`res/values/strings.xml`)**:
   - Add `settings_text_preview_sample_format` (`Sample note · %1$dsp`) and any new eyebrow label needed (e.g., `settings_section_reset` if used). Verify `UnusedResources` Android Lint stays 100% clean.
8. **Tests**:
   - Ensure `SettingsScreenTest.kt`, `SettingsScreenLandscapeTest.kt`, and `SettingsRobolectricTest.kt` all pass without weakening assertions.
   - Add assertions verifying `settings_text_live_preview` and `settings_sketch_live_preview` render cleanly and update when defaults change, and that the segmented `After Capture` control maintains `>= 48.dp` touch targets and `Role.RadioButton` semantics.

## Verification Gate (Mandatory Before Finishing)
```bash
./gradlew ktlintCheck lintDebug testDebugUnitTest
./gradlew lintRelease assembleDebug assembleRelease
```
Report exact commands and outcomes.
