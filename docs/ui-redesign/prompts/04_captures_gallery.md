# Prompt 04 — Phase 4: Recent Captures Gallery Redesign

> Copy and send everything below the divider to **Claude Opus 5.5** (after Phase 1 is complete). Attach `docs/ui-redesign/mockups/mockup_captures.jpg` if your client supports image input.

---

You are implementing **Phase 4 (Recent Captures Gallery Redesign)** of the SnapNote Camera UI redesign in `/home/coder/project/snapnote-android`.

## Required Reading (Read First)
1. `AGENTS.md`, `.agents/rules/architecture.md`, `.agents/rules/camera-and-media.md`, `.agents/rules/security-and-platform.md`, `.agents/rules/testing-and-build.md`
2. `docs/ui-redesign/DESIGN_SYSTEM.md` and `docs/ui-redesign/SCREEN_SPECS.md` (Section 3: Recent Captures)
3. Visual reference: `docs/ui-redesign/mockups/mockup_captures.jpg`
4. Current files:
   - `app/src/main/java/me/azraftaohid/snapnote/feature/captures/CapturesUiState.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/captures/CapturesViewModel.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/captures/CapturesScreen.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/feature/captures/CapturesComponents.kt`
   - `app/src/main/java/me/azraftaohid/snapnote/navigation/SnapNoteNavHost.kt`
5. Existing tests:
   - `app/src/test/java/me/azraftaohid/snapnote/feature/captures/CapturesScreenTest.kt`
   - `app/src/test/java/me/azraftaohid/snapnote/feature/captures/CapturesScreenLandscapeTest.kt`
   - `app/src/test/java/me/azraftaohid/snapnote/feature/captures/CapturesViewModelTest.kt`
   - `app/src/test/java/me/azraftaohid/snapnote/navigation/NavigationRecreateTest.kt`

## Scope (Phase 4 Only)
Upgrade `feature.captures` from a small-thumbnail list to a **visual-first 2-column photo card grid (default)** with a **Grid/List view toggle** and **`All` / `Text` / `Sketch` filter pills**, preserving scroll-to-top, undo-delete snackbar isolation, rotation/process-death persistence, and Coil thumbnail loading.

### Tasks
1. **State & ViewModel (`CapturesUiState.kt`, `CapturesViewModel.kt`)**:
   - Add `enum class CapturesFilter { ALL, TEXT, SKETCH }` and `enum class CapturesViewMode { GRID, LIST }`.
   - Add `selectedFilter: CapturesFilter = CapturesFilter.ALL` and `viewMode: CapturesViewMode = CapturesViewMode.GRID` to `CapturesUiState`.
   - Add `val totalVisibleCount: Int` (excluding `pendingDelete?.snapId`, before filter) and update `visibleSnaps` to filter by `selectedFilter`:
     - `ALL`: all non-deleted snaps
     - `TEXT`: `it.textLayerCount > 0`
     - `SKETCH`: `it.strokeCount > 0`
   - Persist `selectedFilter` and `viewMode` in `SavedStateHandle` inside `CapturesViewModel` (small enum names only — survives rotation & process death).
   - Expose `onSelectFilter(filter: CapturesFilter)` and `onToggleViewMode()`.
2. **NavHost Scroll-to-Top (`SnapNoteNavHost.kt`, `CapturesScreen.kt`)**:
   - Add `recentCapturesGridState = rememberLazyGridState()` alongside `recentCapturesListState` in `SnapNoteNavHost`.
   - When `pendingGalleryScrollToTop` fires on `CapturesKey`, scroll both `recentCapturesGridState.scrollToItem(0, 0)` and `recentCapturesListState.scrollToItem(0, 0)`.
   - Keep `CapturesRoute` signature backward-compatible by giving `gridState: LazyGridState = rememberLazyGridState()` a default value so existing tests calling `CapturesRoute(listState = ...)` continue compiling cleanly.
3. **Header & Filter Pill Bar (`CapturesScreen.kt`, `CapturesComponents.kt`)**:
   - Use redesigned `StudioScreenHeader` (clean back button without amber ring, bold `"Recent Captures"`, existing plural subtitle `captures_count_subtitle` / `captures_count_empty` based on `totalVisibleCount`, and trailing `StudioCircleIconButton` with `testTag = "captures_view_mode_toggle"` toggling Grid ↔ List).
   - Render a lightweight horizontal filter bar (`selectableGroup()`) whenever `totalVisibleCount > 0`:
     - `All` (`captures_filter_all`), `Text` (`captures_filter_text`), `Sketch` (`captures_filter_sketch`).
     - Each pill has `>= 48.dp` touch target (`Role.RadioButton`). Active fill: `ShutterAmber` (`All`/`Text`), `StudioCyan` (`Sketch`); inactive: `ObsidianSurfaceVariant` + `HairlineBorder`.
4. **2-Column Visual Grid & Refined List Cards (`CapturesComponents.kt`, `CapturesScreen.kt`)**:
   - **Grid Mode (`CapturesViewMode.GRID` — default)**:
     - `LazyVerticalGrid(columns = GridCells.Adaptive(minSize = 156.dp), state = gridState, ...)` with `testTag("recent_captures_list")`, `12.dp` horizontal & vertical spacing, proper `navigationBars` + `displayCutout` padding.
     - `CaptureGridCard`:
       - `Card(shape = RoundedCornerShape(18.dp), containerColor = ObsidianSurface, border = BorderStroke(1.dp, HairlineBorder))` with `testTag("saved_snap_card_${item.id}")`, `Role.Button`, `onClickLabel = captures_edit_snap_action`.
       - Photo container (`aspectRatio(4f / 4.4f)`, `RoundedCornerShape(14.dp)`, `6.dp` top/horizontal padding): bounded Coil `AsyncImage` (`size(gridThumbPx)`, `ContentScale.Crop`, `testTag("snap_card_image_${item.id}")`, sets `CapturesSemantics.LoadedRenderFileKey`) + `isOpening` dim/spinner overlay + error fallback icon.
       - Top-right frosted micro-badge (`SurfaceScrim`) showing compact `TextFields` and/or `Brush` icons when annotations exist.
       - Card footer:
         - Bold 1-line caption (`TextOverflow.Ellipsis`),
         - Muted timestamp (`labelSmall`),
         - Annotation summary text (`1 text • 1 sketch` via existing plurals, compact `labelSmall`),
         - Bottom action row with `48.dp` `Share` (`share_snap_card_${item.id}`) and `Delete` (`delete_snap_card_${item.id}`) `IconButton`s (zero clipping even at `156.dp` card width).
   - **List Mode (`CapturesViewMode.LIST`)**:
     - Keep `LazyColumn(state = listState, ...)` with `testTag("recent_captures_list")` and an updated matte-carbon `CaptureSnapCard` (`72.dp` rounded preview, `ObsidianSurface`, `HairlineBorder`, all existing tags & semantics).
   - **Empty Filter State**:
     - If `totalVisibleCount > 0 && visibleSnaps.isEmpty()`, show a clean centered empty-filter view with `"No matching snaps"` and a `>= 48.dp` `"Show All"` pill button (`testTag = "captures_filter_reset_button"`).
   - **Keep dual-SnackbarHost isolation intact** (transient error snackbar must never preempt the Undo-Delete snackbar).
5. **Strings (`res/values/strings.xml`)**:
   - Add `captures_view_grid_cd`, `captures_view_list_cd`, `captures_filter_all`, `captures_filter_text`, `captures_filter_sketch`, `captures_filter_empty`, `captures_filter_show_all`.
6. **Tests**:
   - Keep all existing assertions in `CapturesScreenTest.kt` and `CapturesScreenLandscapeTest.kt` green (Coil decode, plural text, 48dp targets, recreate, share intent, undo-delete snackbar isolation).
   - Add tests for:
     - Switching between `All`, `Text`, and `Sketch` filter pills (including empty-filter reset button),
     - Toggling between Grid and List view modes (`captures_view_mode_toggle`),
     - Preserving filter and view mode across `scenario.recreate()`,
     - `CapturesViewModelTest` coverage for `onSelectFilter` and `onToggleViewMode`.

## Verification Gate (Mandatory Before Finishing)
```bash
./gradlew ktlintCheck lintDebug testDebugUnitTest
./gradlew lintRelease assembleDebug assembleRelease
```
Report exact commands and outcomes.
