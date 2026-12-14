# SnapNote Redesign — Screen-by-Screen Specifications

This document specifies exact layout geometry, state deltas, landscape adaptations, string resources, and `testTag` / test contracts for all four SnapNote screens.

---

## Screen 1: Camera (`feature.camera`)

**Reference Mockup**: [mockups/mockup_camera.jpg](mockups/mockup_camera.jpg)

### 1.1 ViewModel & UiState Delta
- `CameraUiState` (`CameraUiState.kt`):
  - Add `val latestSnapRenderFile: File? = null` (resolved via `snapFileStore.snapFile(snaps.first().renderFile)` inside `CameraViewModel` when collecting `snapRepository.snaps` — remember `snaps` is ordered `createdAtMillis DESC`).
  - Add `fun onSelectPostCaptureMode(behavior: PostCaptureBehavior)` to `CameraViewModel` (direct selection for the 3-way thumb-zone mode rail), while keeping `onCyclePostCaptureMode()` intact for backward compatibility if needed.

### 1.2 Portrait Layout (`CameraPortraitLayout.kt`)
1. **Viewfinder Frame (`ViewfinderFrame`)**:
   - Centered WYSIWYG framed viewfinder on `#0B0C0E` backdrop.
   - **Composition Grid (`CompositionGridOverlay`)**: Subtle `1.dp` rule-of-thirds hairlines (`Color.White.copy(alpha = 0.14f)`). Remove the persistent bright amber center cross reticle — show the clean minimal corner-bracket focus indicator only on tap-to-focus (`focus_reticle_ring`).
2. **Minimal Top HUD (`CameraTopHudBar.kt`)**:
   - Single uncluttered row within `statusBars.union(displayCutout).only(Top + Horizontal)`:
     - **Left**: Frosted pill button (`SurfaceScrim`, `1.dp` `HairlineBorder`, `heightIn(min = 48.dp)`) with `PhotoLibrary` icon + `"Import"` label (`testTag = "import_photo_button"`). When viewport width `< 360.dp`, gracefully fall back to icon-only `48.dp` circle so top HUD never crowds.
     - **Right**: Row (`spacedBy(8.dp)`) of three frosted `48.dp` circular buttons (`40.dp` visual circle, `SurfaceScrim`, `1.dp` `HairlineBorder`):
       1. Aspect Ratio (`4:3` / `16:9` / `1:1` / `FULL`, `testTag = "toggle_aspect_ratio_button"`). Subtle amber text when non-default (`!= 4:3`).
       2. Flash toggle (`FlashOff` / `FlashOn` / `FlashAuto`, `testTag = "toggle_flash_button"`). Warm Amber icon tint (or subtle `ShutterAmberContainer` fill) when active.
       3. Settings gear (`testTag = "open_settings_button"`).
   - Keep transient animated status pills (`flash_status_pill`, `aspect_ratio_status_pill`) directly below the top bar.
3. **Floating Zoom Pill (`ZoomTogglePill`)**:
   - Remains positioned **inside** `viewfinder_frame_container` near its lower edge, strictly clear of all lower controls (preserving the core invariant of `CameraPortraitZoomPlacementTest`).
   - Frosted dark capsule (`SurfaceScrim`, `1.dp` `HairlineBorder`). Active zoom option gets a subtle elevated pill (`ObsidianSurfaceVariant` or `ShutterAmberContainer`) with `ShutterAmber` bold monospace text (`0.5×`, `1×`, `2×`).
4. **Thumb-Zone Post-Capture Mode Rail (above Shutter)**:
   - Compact horizontal 3-option selector (`selectableGroup()`, `testTag = "post_capture_mode_rail"`):
     - `Text` (`testTag = "post_capture_mode_instant_text"`)
     - `Sketch` (`testTag = "post_capture_mode_freehand_sketch"`)
     - `Ask` (`testTag = "post_capture_mode_ask_every_time"`)
   - Each option is `>= 48.dp` touch height & width (`Role.RadioButton`). Active item shows crisp `TextPrimaryDark` bold text + `4.dp` accent dot beneath (`ShutterAmber` for Text/Ask, `StudioCyan` for Sketch); inactive items use `TextMutedDark`.
   - Also keep `camera_workflow_hint_pill` cleanly placed above the mode rail (below `zoom_toggle_pill`) when `settings.showWorkflowHints` is enabled.
5. **Symmetrical 3-Slot Bottom Shutter Deck (`camera_portrait_bottom_controls`)**:
   - No tiny text captions beneath icons (`Import`, `Flip`, `Snaps` labels removed; TalkBack `contentDescription` preserved).
   - **Left — Recent Snaps Thumbnail (`open_recent_snaps_button`)**:
     - `52.dp` visual rounded-square (`RoundedCornerShape(14.dp)`, `1.dp` `HairlineBorder`) inside `>= 48.dp` touch target.
     - If `uiState.latestSnapRenderFile != null`, renders bounded Coil `AsyncImage` (`size(thumbPx)`, `ContentScale.Crop`); otherwise renders subtle `ObsidianSurfaceVariant` with `Collections` icon.
     - Top-right `Badge` (`ShutterAmber` container, `OnShutterAmber` bold count) when `savedSnapCount > 0`.
   - **Center — Tactile Shutter (`capture_shutter_button`)**:
     - `78.dp`–`82.dp` outer diameter: crisp `2.5.dp` `TextPrimaryDark` outer ring, `4.dp` dark breathing gap, solid inner circle (`ShutterAmber` for Text/Ask, `StudioCyan` for Sketch; dimmed when disabled/capturing) with a single centered dark glyph (`TextFields` / `Brush` / `PhotoCamera`, `24.dp`) — **no `8sp` text inside the shutter**.
     - Shows `CircularProgressIndicator` while `isCapturing` and keeps `stateDescription = capturing_photo_state`.
   - **Right — Flip Lens (`switch_camera_lens_button`)**:
     - Clean `52.dp` frosted dark circular button (`ObsidianSurfaceVariant`, `1.dp` `HairlineBorder`, `Cameraswitch` icon).

### 1.3 Landscape Layout (`CameraLandscapeLayout.kt`)
- Top bar uses the same redesigned `CameraTopHudBar(compactVertical = true)` (Import left, Ratio/Flash/Settings right).
- Right control deck stays compact & non-overlapping: vertical column of **Snaps Thumbnail** + **Mode Cycle / Compact Mode Pill** + **Flip Lens**, paired beside the redesigned **Tactile Shutter** (with HUD icon rotation preserved via `hudContentRotation`).

### 1.4 Test & Contract Impacts (`feature.camera`)
- **`CameraPortraitZoomPlacementTest.kt`**:
  - Update `lowerControlTags`: remove `"import_photo_button"` (now in the top HUD — instead assert `importBounds.bottom <= pillBounds.top` or verify it doesn't overlap `zoom_toggle_pill`), and add `"post_capture_mode_rail"` to `lowerControlTags` so zoom stays strictly above the new mode rail in both `w411dp-h891dp` and `w360dp-h640dp`!
- **`CameraScreenTest.kt` / `CameraScreenLandscapeTest.kt`**:
  - Verify `post_capture_mode_pill` usage in existing tests: either keep `"post_capture_mode_pill"` on the compact landscape mode button / mode rail container OR update tests referencing `"post_capture_mode_pill"` to test direct mode selection via `"post_capture_mode_instant_text"` / `"post_capture_mode_freehand_sketch"` / `"post_capture_mode_ask_every_time"` in the same change (per `AGENTS.md`: *"Existing Compose `testTag`s are a contract: renaming one requires updating its tests in the same change."*).
  - Add unit test in `CameraViewModelTest` covering `onSelectPostCaptureMode(...)` and `latestSnapRenderFile` emission.

---

## Screen 2: Studio Annotation Editor (`feature.studio`)

**Reference Mockup**: [mockups/mockup_studio.jpg](mockups/mockup_studio.jpg)

### 2.1 Top Action Bar (`StudioTopBar.kt`)
- Clean single row inside `statusBars.union(displayCutout).only(Top + Horizontal)`:
  - **Left**: `Retake` button (`retake_photo_button`, `48.dp` touch / `40.dp` visual frosted circle, `HairlineBorder` — no harsh orange border).
  - **Center**: Compact grouped dark capsule (`ObsidianSurfaceVariant`, `RoundedCornerShape(50)`, `1.dp` `HairlineBorder`) holding `Undo` (`undo_button`) and `Redo` (`redo_button`) with a subtle `1.dp` vertical hairline divider between them. Each maintains `48.dp` touch width & height.
  - **Right**:
    - `Share` icon button (`share_snap_button`, `48.dp` touch / `40.dp` visual).
    - **Primary Save CTA (`save_snap_button`)**:
      - **Responsive rule for `w320dp` (`StudioCompactTopBarTest`)**:
        - When `maxWidth >= 360.dp`: Warm Amber pill (`ShutterAmber`, `RoundedCornerShape(50)`, `height = 38.dp` inside `48.dp` min touch box) with Check/Download icon + `"Save"` (`OnShutterAmber`, `labelLarge`).
        - When `maxWidth < 360.dp`: Compact `40.dp` Warm Amber circle/pill icon button inside `48.dp` touch target (guarantees `6 × 48dp = 288dp <= 320dp` with zero clipping or overlap!).
      - Preserves `contentDescription = save_annotated_photo` and `stateDescription = studio_saving_state` when `isSaving`.
    - `Overflow` (`studio_overflow_button`, `MoreVert`) opening dark `ObsidianElevated` dropdown (`clear_annotations_button`, `editor_settings_button`).

### 2.2 Photo Canvas Stage & Floating Vertical Edge Slider (`StudioCanvasStage.kt` + `StudioEdgeSlider.kt`)
- Canvas container uses matte `#0B0C0E` surround and `RoundedCornerShape(16.dp)` photo corners with subtle `1.dp` `HairlineBorder` (no thick box outline).
- **Floating Vertical Edge Slider**:
  - Anchored at `Alignment.CenterStart` inside `StudioCanvasStage` (`padding(start = 6.dp)`), visible when `activeTool == TEXT || activeTool == SKETCH` and `!isLoading` and `draggingTextId == null`.
  - When `activeTool == TEXT`:
    - Controls `pendingTextSizeSp` (`TEXT_MIN_FONT_SIZE_SP..TEXT_MAX_FONT_SIZE_SP`), calls `onChangeTextSize` during drag and `onTextSizeChangeFinished` on drag end/cancel.
    - Accent fill & thumb badge: `ShutterAmber` + live integer label (`"24"`).
    - `testTag = "editor_text_size_slider"`, `contentDescription = studio_text_size_slider_cd`.
  - When `activeTool == SKETCH`:
    - Controls `brushWidthDp` (`BRUSH_MIN_WIDTH_DP..BRUSH_MAX_WIDTH_DP`), calls `onChangeBrushWidth`.
    - Accent fill & thumb badge: `StudioCyan` + live dp label (`"6dp"`).
    - `testTag = "editor_brush_width_slider"`, `contentDescription = studio_brush_width_slider_cd`.
  - **Accessibility & Touch Safety**:
    - Outer touch hit column `width = 48.dp`, `height = 176.dp` (or dynamically clamped to `(stageHeightDp - 48.dp).coerceIn(112.dp, 184.dp)` so it stays clean even when IME keyboard is open or in compact height).
    - Uses `Modifier.pointerInput` vertical drag (`consume()` so drags on the slider never accidentally draw sketch strokes on the canvas underneath!) AND `Modifier.semantics { progressBarRangeInfo = ...; setProgress { ... } }` so TalkBack and Compose UI tests can set exact values reliably.

### 2.3 Modular Bottom Tool Dock (`StudioComponents.kt`, `StudioToolPanels.kt`)
Surface: `ObsidianSurface` (`#14161A`), `RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)`, top `1.dp` `HairlineBorder`, `navigationBars.union(ime).union(displayCutout.only(Horizontal))` insets.

- **Text Mode (`TextToolControlPanel`)**:
  - **Row 1 (Structured Single Strip — no endless mixed scroll)**:
    - Compact `+ Text` pill button (`add_another_text_button`, `ObsidianSurfaceVariant`, `1.dp` `HairlineBorder`, `ShutterAmber` icon & text).
    - Compact **Style Segmented Pill** (`Glass` | `Solid` | `Shadow` | `Stamp` — `editor_text_bg_*` tags preserved; active pill highlighted with `ShutterAmberContainer` + `1.dp` `ShutterAmber` border + crisp text).
    - Compact **Font Selector Pill** (`Aa Grotesk ▾` or inline scrollable mini-row / toggleable drawer chip row):
      - **Important test compatibility**: keep all 4 `editor_text_font_*` nodes accessible! Option A (recommended for simplicity & 1-tap speed): keep Style pills and Font pills cleanly visually separated by a vertical hairline divider inside a tidy horizontal row with subtle section pills, OR provide a compact 2-tab sub-strip (`Style` | `Font`) — wait: Option A (visually grouped `[+ Text]` | `[Glass · Solid · Shadow · Stamp]` | `[Aa Grotesk · Jakarta · Marker · Mono]` in sleek compact hairline-framed pill groups, much cleaner than heavy M3 `FilterChip`s) keeps **every `editor_text_bg_*` and `editor_text_font_*` 1-tap and immediately present in the Compose tree** without hiding font chips behind a popup! Even cleaner: use a subtle segmented capsule for Style and a subtle segmented capsule for Font side-by-side inside the horizontal rail (matching the mockup's `[+ Text] [Glass | Solid | Shadow | Stamp] [Aa Grotesk ...]`).
  - **Row 2 (Full-Width Color Rail)**:
    - `ColorSwatchRow` (`editor_text_color_0..7`) gets the full dock width now that the size slider lives on the canvas edge!
- **Sketch Mode (`SketchToolControlPanel`)**:
  - **Row 1 (Visual Brush Dock)**:
    - 4 equal-width (or clean horizontally scrollable on narrow widths) tactile brush pills with distinct icons + short labels (`Pen` / `Edit`, `Marker` / `BorderColor`, `Arrow` / `NorthEast`, `Glow` / `AutoAwesome`):
      - Active brush uses `StudioCyanContainer` fill + `1.dp` `StudioCyan` border + `StudioCyan` icon/text (secondary accent!).
      - Preserves `editor_brush_type_*` testTags and `>= 48.dp` touch height.
  - **Row 2 (Full-Width Color Rail)**:
    - `ColorSwatchRow` (`editor_brush_color_0..7`) across the full dock width.
- **Row 3 — Unified Mode Switcher (`StudioModeTabBar`)**:
  - Centered compact capsule (`widthIn(max = 260.dp)` in portrait, `ObsidianSurfaceVariant`, `RoundedCornerShape(50)`, `1.dp` `HairlineBorder`, `4.dp` padding):
    - `Text` (`mode_tab_text`): Active fill `ShutterAmber`, text/icon `OnShutterAmber`.
    - `Sketch` (`mode_tab_sketch`): Active fill `StudioCyan`, text/icon `OnStudioCyan`.
  - Concise labels (`"Text"`, `"Sketch"`) keep the tab bar sleek and readable at every width including `w320dp` and landscape side dock!

### 2.4 Landscape Layout (`StudioSideToolDock`)
- Side dock (`248.dp` wide, `ObsidianSurface`, `HairlineBorder`) holds the redesigned compact `Text | Sketch` capsule, brush/style controls, and color rail; the floating vertical edge slider stays cleanly on the left edge of `StudioCanvasStage`.

---

## Screen 3: Recent Captures Gallery (`feature.captures`)

**Reference Mockup**: [mockups/mockup_captures.jpg](mockups/mockup_captures.jpg)

### 3.1 ViewModel & UiState Delta (`CapturesUiState.kt`, `CapturesViewModel.kt`)
- Add enums in `feature.captures`:
  ```kotlin
  enum class CapturesFilter { ALL, TEXT, SKETCH }
  enum class CapturesViewMode { GRID, LIST }
  ```
- Extend `CapturesUiState`:
  - `val selectedFilter: CapturesFilter = CapturesFilter.ALL`
  - `val viewMode: CapturesViewMode = CapturesViewMode.GRID`
  - Update `visibleSnaps` computed property:
    1. Exclude `pendingDelete?.snapId`.
    2. Filter by `selectedFilter`:
       - `ALL` -> all remaining snaps
       - `TEXT` -> `it.textLayerCount > 0`
       - `SKETCH` -> `it.strokeCount > 0`
  - Add `val totalVisibleCount: Int` (count before filter, excluding `pendingDelete`) so the header count reflects total saved snaps accurately even when a filter is active!
- Add `SavedStateHandle`-backed persistence in `CapturesViewModel` for `selectedFilter` and `viewMode` so both survive rotation and process death (`activity.recreate()`).
- Add ViewModel intents: `onSelectFilter(filter: CapturesFilter)` and `onToggleViewMode()`.

### 3.2 Navigation Host Delta (`SnapNoteNavHost.kt`)
- Keep `recentCapturesListState = rememberLazyListState()` and add `recentCapturesGridState = rememberLazyGridState()`.
- When `pendingGalleryScrollToTop` triggers on returning to `CapturesKey`, scroll both `recentCapturesGridState.scrollToItem(0, 0)` and `recentCapturesListState.scrollToItem(0, 0)`.
- Give `CapturesRoute` a default parameter `gridState: LazyGridState = rememberLazyGridState()` so all existing unit/Robolectric tests constructing `CapturesRoute(listState = ...)` keep compiling cleanly!

### 3.3 Visual Layout (`CapturesScreen.kt`, `CapturesComponents.kt`)
1. **Header (`StudioScreenHeader`)**:
   - Back arrow (clean frosted circle, no amber border, `recent_captures_back_button`).
   - Bold `"Recent Captures"` title + subtle count pill/subtitle (keep plural string `captures_count_subtitle` / `captures_count_empty` so existing localization & `CapturesScreenTest` assertions stay green!).
   - Trailing `StudioCircleIconButton` (`testTag = "captures_view_mode_toggle"`) switching between Grid (`GridView` icon) and List (`ViewAgenda` / `FormatListBulleted` icon), `contentDescription` localized (`Switch to list view` / `Switch to grid view`).
2. **Filter Pill Bar** (visible when `totalVisibleCount > 0`):
   - Single horizontal row (`padding(horizontal = 16.dp, vertical = 6.dp)`, `selectableGroup()`):
     - `All` (`testTag = "captures_filter_all"`)
     - `Text` (`testTag = "captures_filter_text"`)
     - `Sketch` (`testTag = "captures_filter_sketch"`)
   - Active pill: `ShutterAmber` fill, `OnShutterAmber` bold label (or `StudioCyan` when `Sketch` is active). Inactive: `ObsidianSurfaceVariant`, `1.dp` `HairlineBorder`, `TextSecondaryDark`. Each `heightIn(min = 48.dp)` touch target (`36.dp` visual pill inside `48.dp` touch box).
3. **2-Column Visual Grid (Default — `CapturesViewMode.GRID`)**:
   - `LazyVerticalGrid(columns = GridCells.Adaptive(minSize = 156.dp), state = gridState)` -> yields 2 columns on phones (`360dp–440dp`), 3–4 columns in landscape/tablets!
   - Uses `testTag("recent_captures_list")` on the active grid/list container so existing scroll/display assertions work seamlessly.
   - **Grid Card (`CaptureGridCard`)**:
     - `Card(shape = RoundedCornerShape(18.dp), color = ObsidianSurface, border = BorderStroke(1.dp, HairlineBorder))`, `testTag("saved_snap_card_${item.id}")`, `Role.Button`, `onClickLabel = captures_edit_snap_action`.
     - **Top Photo Preview**: `aspectRatio(4f / 4.4f)` (tall visual card), `RoundedCornerShape(14.dp)` clipped with `6.dp` inset padding, bounded Coil `AsyncImage` (`size(gridThumbPx)`, `ContentScale.Crop`, `testTag("snap_card_image_${item.id}")`, sets `CapturesSemantics.LoadedRenderFileKey`).
     - **Top-Right Annotation Micro-Badge** inside the photo corner: frosted dark pill (`SurfaceScrim`) showing a subtle `TextFields` icon if `textLayerCount > 0`, `Brush` icon if `strokeCount > 0` (or both).
     - **Card Footer**:
       - Line 1: Bold caption (`titleMedium`, `maxLines = 1`, `TextOverflow.Ellipsis`).
       - Line 2: Muted timestamp (`labelSmall`, `TextSecondaryDark`) + compact annotation summary text (`1 text • 1 sketch` in `TextMutedDark` / `ShutterAmber`, keeping the plural summary visible for clarity and `CapturesScreenTest` compatibility!).
       - Line 3 (Action Row): Clean right-aligned (or spaced) `Share` (`share_snap_card_${item.id}`) and `Delete` (`delete_snap_card_${item.id}`) `48.dp` `IconButton`s with `18.dp` crisp icons — guaranteed zero overlap even on `156.dp`-wide grid cards!
4. **Compact List View (`CapturesViewMode.LIST`)**:
   - Upgraded version of the current row card using the new matte-carbon `ObsidianSurface` + `HairlineBorder` palette, slightly larger `72.dp` rounded thumbnail, and clean typography.
5. **Empty States**:
   - When total snaps == 0: refined centered `CapturesEmptyState` (clean matte-carbon icon circle, body copy, Warm Amber `Back to Camera` pill CTA).
   - When total snaps > 0 but active filter returns 0 items: lightweight `"No matching snaps"` empty-filter state with a 1-tap `"Show All"` button (`captures_filter_reset_button`).

---

## Screen 4: Settings (`feature.settings`)

**Reference Mockup**: [mockups/mockup_settings.jpg](mockups/mockup_settings.jpg)

### 4.1 Visual Restructuring (`SettingsScreen.kt`, `SettingsSections.kt`, `SettingsComponents.kt`, `BackupSection.kt`)
Replace nested `ObsidianElevated`-inside-`ObsidianSurface` cards with flat **`StudioSectionGroup`** containers (`#14161A`, `RoundedCornerShape(20.dp)`, `1.dp` `HairlineBorder`) separated by `1.dp` `HairlineDivider`s inside each group and uppercase monospace eyebrows (`labelSmall`, `TextMutedDark`) above each group.

1. **Section 1 — `AFTER CAPTURE`**:
   - **3-Way Segmented Control** (`StudioSegmentedControl`) across full width:
     - `Text` (`setting_behavior_instant_text`) — `ShutterAmber` when selected
     - `Sketch` (`setting_behavior_freehand_sketch`) — `StudioCyan` when selected
     - `Ask` (`setting_behavior_ask_every_time`) — `ShutterAmber` when selected
   - Single dynamic helper description line below (`behavior.descriptionRes()`) explaining the currently selected mode.
   - `HairlineDivider`
   - Flat toggle row: `Auto-Open Keyboard` (`setting_auto_keyboard_switch`), merged `toggleable(role = Role.Switch)` on the row, `onCheckedChange = null` on the `Switch`.
2. **Section 2 — `TEXT DEFAULTS`**:
   - **Live Text Preview Banner** (`testTag = "settings_text_live_preview"`):
     - Sleek `76.dp`–`84.dp` rounded (`14.dp`) subtle dark ambient backdrop inside the top of the card.
     - Renders an actual live Compose preview of the user's current `defaultTextBgStyle`, `defaultTextFont` (via `FontProvider`), `defaultTextColorArgb`, and `defaultTextSizeSp` (scaled safely so `48sp` never overflows) using a localized sample string (e.g., `"Sample note · 24sp"`).
   - `HairlineDivider`
   - Compact inline rows:
     - **Style**: label + horizontal scrollable compact pills (`setting_text_bg_*`)
     - **Font**: label + horizontal scrollable compact pills (`setting_text_font_*` rendered in their real font family)
     - **Size**: label + amber monospace readout (`24 sp`) + slim `Slider` (`setting_text_size_slider`, persists on `onValueChangeFinished`)
     - **Color**: label + refined `ColorSwatchRow` (`setting_text_color_0..7`)
3. **Section 3 — `SKETCH DEFAULTS`**:
   - **Live Brush Preview Banner** (`testTag = "settings_sketch_live_preview"`):
     - Sleek `64.dp`–`72.dp` rounded (`14.dp`) subtle dark canvas strip inside the top of the card.
     - Uses Compose `Canvas` (or `AnnotationRenderer.drawPreview` with a fixed sample normalized stroke) to render a real-time preview of `defaultBrushType` (`Ink Pen`, `Highlighter`, `Arrow`, `Neon Glow`), `defaultBrushColorArgb`, and `defaultBrushWidthDp`!
   - `HairlineDivider`
   - Compact inline rows:
     - **Brush**: label + compact pills (`setting_brush_type_*`, `StudioCyan` active tint)
     - **Width**: label + `StudioCyan` monospace readout (`6 dp`) + slim `Slider` (`setting_brush_width_slider`, persists on `onValueChangeFinished`)
     - **Color**: label + refined `ColorSwatchRow` (`setting_brush_color_0..7`)
4. **Section 4 — `CAMERA & EXPORT`**:
   - **Aspect Ratio** row: compact 4-segment pill selector (`4:3`, `16:9`, `1:1`, `Full`, preserving `setting_aspect_ratio_*` tags).
   - `HairlineDivider` + clean flat toggle rows separated by hairlines:
     - `Timestamp Stamp` (`setting_timestamp_switch`)
     - `Composition Grid` (`setting_grid_switch`)
     - `Haptic Feedback` (`setting_haptics_switch`)
     - `Workflow Hints` (`setting_workflow_hints_switch`)
5. **Section 5 — `BACKUP & DATA`**:
   - Unified `StudioSectionGroup` combining Backup actions and destructive utilities as clean list rows (`minHeight = 52.dp`, leading icon + title/subtitle + subtle chevron/action, separated by `HairlineDivider`):
     - `Export settings` (`export_settings_button`)
     - `Export everything` (`export_all_button`)
     - `Import backup` (`import_backup_button`)
     - Subtle unencrypted notice footer text (`backup_unencrypted_notice`)
   - Separate quiet `DANGER ZONE` / `RESET` unified group below:
     - `Clear All Snaps` (`clear_all_snaps_button`, `CoralAlert` icon & title)
     - `HairlineDivider`
     - `Reset to Defaults` (`reset_settings_button`, `ShutterAmber` icon, primary text)
   - Keep all confirmation dialogs (`SettingsConfirmDialog`, `BackupImportDialogs`) styled with `ObsidianElevated` surface, `20.dp` radius, and `1.dp` `HairlineBorder`.

---

## New Localized Strings Summary (`res/values/strings.xml`)

Add only strings actually rendered (keep `UnusedResources` Android Lint 100% clean; remove any obsolete strings if no longer referenced after updating screens):
- Camera mode rail short labels: `camera_mode_text` (`Text`), `camera_mode_sketch` (`Sketch`), `camera_mode_ask` (`Ask`)
- Studio Save short CTA: `studio_save_short` (`Save`)
- Studio short mode tabs: `studio_mode_text_short` (`Text`), `studio_mode_sketch_short` (`Sketch`)
- Captures view & filter controls: `captures_view_grid_cd`, `captures_view_list_cd`, `captures_filter_all`, `captures_filter_text`, `captures_filter_sketch`, `captures_filter_empty`, `captures_filter_show_all`
- Settings live preview sample: `settings_text_preview_sample_format` (`Sample note · %1$dsp`)
