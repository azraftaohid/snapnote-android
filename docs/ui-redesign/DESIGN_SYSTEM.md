# SnapNote Redesign — Design System Specification

Target package: `me.azraftaohid.snapnote.core.designsystem`  
Platform theme file: `app/src/main/res/values/themes.xml`

---

## 1. Color Tokens

Move from cool blue-tinted obsidian (`#0D0F14` / `#161922` / `#212634`) to a **neutral matte-carbon studio palette** so dark surfaces do not cast a blue tint against user photographs.

### Neutral Surfaces & Chrome
| Token Name | Hex | Role |
| :--- | :--- | :--- |
| `ObsidianBackground` | `#0B0C0E` | App canvas, window background (`themes.xml`), viewfinder letterbox |
| `ObsidianSurface` | `#14161A` | Unified grouped cards, bottom tool dock, top bars, grid cards |
| `ObsidianSurfaceVariant` | `#1C1F26` | Segmented control tracks, subtle elevated pills, chips (unselected) |
| `ObsidianElevated` | `#242832` | Menus (`DropdownMenu`), dialogs (`AlertDialog`), snackbars |
| `SurfaceScrim` | `#C714161A` (`ObsidianSurface` @ 78%) | Floating translucent HUD pills over viewfinder / canvas |
| `HairlineBorder` | `#14FFFFFF` (`Color.White` @ 8%) | Default 1dp hairline border on cards, frosted pills, and icon circles |
| `HairlineDivider` | `#0FFFFFFF` (`Color.White` @ 6%) | 1dp horizontal dividers inside unified grouped cards |

### Text & Ink
| Token Name | Hex | Role |
| :--- | :--- | :--- |
| `TextPrimaryDark` | `#F4F5F7` | Primary titles, labels, active icons |
| `TextSecondaryDark` | `#9CA3AF` | Subtitles, timestamps, inactive tab labels |
| `TextMutedDark` | `#6B7280` | Section eyebrows (`AFTER CAPTURE`), disabled labels, helper hints |

### Accents & Semantics (Disciplined Dual-Accent)
| Token Name | Hex | Role |
| :--- | :--- | :--- |
| `ShutterAmber` | `#FF9233` | **Primary accent**: Shutter core, Save CTA pill, Text tool active state, primary toggles, active filter pills |
| `ShutterAmberBright` | `#FFB066` | Primary container content / subtle radial highlight |
| `ShutterAmberContainer` | `#36200B` | Tinted subtle active pill fill (e.g., active Style/Brush subtle container) |
| `OnShutterAmber` | `#140B00` | High-contrast ink on `ShutterAmber` (`> 8.5:1` contrast ratio) |
| `StudioCyan` | `#38BDF8` | **Secondary accent**: Freehand Sketch mode active state, active brush selection, brush stroke edge slider, camera permission action |
| `StudioCyanContainer` | `#0B2C3E` | Tinted subtle active container for Sketch-mode controls |
| `OnStudioCyan` | `#001B29` | High-contrast ink on `StudioCyan` (`> 8.5:1` contrast ratio) |
| `CoralAlert` | `#FF5A5F` | Destructive actions only (Discard, Clear All, Delete hover zone, Replace All) |
| `MintSuccess` | `#2DD4BF` | Save confirmation banner only |

### Annotation Palette (`AnnotationPalette` — Unchanged 8-Color Contract)
Preserve the exact 8 `Int` ARGB entries in `AnnotationPalette` so saved snaps, DataStore defaults, `ColorSwatchRow` indices (`0..7`), and `AnnotationRendererTest` remain 100% compatible:
1. `0xFFFFFFFF` (White)
2. `0xFFFF8A2B` (Amber)
3. `0xFFFFE600` (Yellow)
4. `0xFF38BDF8` (Cyan)
5. `0xFF2DD4BF` (Mint)
6. `0xFFFF4D6D` (Crimson)
7. `0xFFA855F7` (Violet)
8. `0xFF111318` (Black)

---

## 2. Typography Scale

Reuse the existing bundled `res/font/*.ttf` files through the single `FontProvider` (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`, `Permanent Marker`) — **no new fonts**.

| Style | Font | Weight | Size / LineHeight | Tracking | Usage |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `headlineMedium` | Space Grotesk | Bold | `24sp / 30sp` | `-0.3sp` | Screen titles (`Recent Captures`, `Settings`) |
| `titleLarge` | Space Grotesk | Bold | `20sp / 26sp` | `-0.2sp` | Compact screen headers, dialog titles |
| `titleMedium` | Plus Jakarta Sans | SemiBold | `15sp / 20sp` | `0sp` | Row titles, card captions |
| `titleSmall` | Plus Jakarta Sans | Medium | `13sp / 18sp` | `0.1sp` | Control row labels (`Style`, `Font`, `Size`) |
| `bodyMedium` | Plus Jakarta Sans | Normal | `13sp / 18sp` | `0sp` | Helper descriptions, subtitles |
| `labelLarge` | Space Grotesk | SemiBold | `14sp / 18sp` | `0.2sp` | Pill CTAs (`Save`), primary segmented tabs |
| `labelMedium` | JetBrains Mono | Medium | `12sp / 16sp` | `0.4sp` | Numeric readouts (`24 sp`, `6 dp`, `4:3`, `1×`) |
| `labelSmall` | JetBrains Mono | Medium | `11sp / 14sp` | `0.8sp` | Section eyebrow headers (`AFTER CAPTURE`, `TEXT DEFAULTS`), timestamps |

---

## 3. Shape, Spacing & Border Rules

- **Outer Screen Margins**: `16.dp` horizontal (portrait), `maxWidth = 640.dp` centered cap on tablets/landscape.
- **Section Container Radius**: `20.dp` (`RoundedCornerShape(20.dp)`) with `1.dp` `HairlineBorder` and `#14161A` fill. **Never nest full cards inside cards**; separate sibling rows inside a section with `HorizontalDivider(thickness = 1.dp, color = HairlineDivider)`.
- **Grid Photo Cards**: `18.dp` outer card radius, `14.dp` inner photo preview radius (with `4.dp`–`6.dp` inset or full-bleed top corners).
- **Bottom Sheet / Studio Dock**: `RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)` with top `1.dp` `HairlineBorder` stroke.
- **Pills & Capsules**: `RoundedCornerShape(50)` for mode rails, segmented bars, zoom toggle, Save CTA, and filter chips.
- **Icon Circles**: `48.dp` accessible outer hit area with `40.dp`–`42.dp` visual circle (`SurfaceScrim` or `ObsidianSurfaceVariant`, `1.dp` `HairlineBorder`). Remove default `highlightBorder = true` amber rings from Back and Retake buttons — reserve accent color for active selections and primary CTAs only.

---

## 4. Shared Design System Primitives (`core.designsystem`)

Add or update these reusable composables in `core.designsystem` (keeping files modular and ≤ 500 lines):

1. **`StudioCircleIconButton`** (`StudioHeaderComponents.kt`)
   - Keep `48.dp` outer touch box + `40.dp` visual circle.
   - Default styling: `ObsidianSurfaceVariant` (or translucent `SurfaceScrim` when `translucent = true`), `1.dp` `HairlineBorder`, `TextPrimaryDark` icon (`19.dp`).
   - Do **not** draw an amber border on back buttons by default (`highlightBorder` defaults to `false`).
2. **`StudioScreenHeader`** (`StudioHeaderComponents.kt`)
   - Clean, flat top bar with `statusBars.union(displayCutout).only(Top + Horizontal)` insets.
   - Left: `StudioCircleIconButton` (Back arrow, no amber border).
   - Middle: Bold `title` (`headlineMedium` or `titleLarge`), optional compact muted count pill or subtitle (e.g. `12 snaps` or existing plural subtitle — see `SCREEN_SPECS.md` for test contract).
   - Right: Optional `trailingContent: @Composable () -> Unit = {}` slot (used by Captures for the Grid/List view toggle).
3. **`ColorSwatchRow`** (`ColorSwatchRow.kt`)
   - Keep `48.dp` touch target per swatch, `Role.RadioButton`, `selectableGroup()`, and `${tagPrefix}_$index` testTags.
   - Refined visual swatch: `30.dp` color circle; when selected, crisp `2.dp` white outer ring separated by a `2.dp` dark gap (`#0B0C0E`) — or `activeRingColor` parameter defaulting to `TextPrimaryDark` — plus high-contrast check icon (`14.dp`).
4. **`StudioSegmentedControl<T>`** (new file `StudioSegmentedControl.kt`)
   - Unified dark pill track (`ObsidianSurfaceVariant`, `RoundedCornerShape(50)`, `1.dp` `HairlineBorder`, `4.dp` internal padding).
   - Each segment has `heightIn(min = 48.dp)` (or `minimumInteractiveComponentSize()`), `Role.RadioButton` or `Role.Tab`, animated pill highlight (`ShutterAmber` or `StudioCyan` via `activeContainerColor`), and crisp dark active content (`OnShutterAmber` / `OnStudioCyan`).
5. **`StudioSectionGroup`** (new file `StudioSectionGroup.kt`)
   - Renders uppercase monospace eyebrow header (`labelSmall`, `TextMutedDark`, `padding(start = 4.dp, bottom = 8.dp)`) above a single `Surface(shape = RoundedCornerShape(20.dp), color = ObsidianSurface, border = BorderStroke(1.dp, HairlineBorder))`.
6. **`StudioVerticalEdgeSlider`** (new file in `feature.studio` or `core.designsystem`, e.g., `feature/studio/StudioEdgeSlider.kt`)
   - Translucent frosted vertical capsule (`SurfaceScrim`, `1.dp` `HairlineBorder`, `RoundedCornerShape(50)`) positioned on the left edge of the Studio canvas stage.
   - Outer hit width `>= 48.dp`, visual track width `28.dp`, height `168.dp`–`200.dp` (clamped gracefully on short viewports / when IME is open).
   - Supports **vertical drag gesture**, **tap-to-jump**, and **TalkBack `progressBarRangeInfo` + `setProgress` semantics action** so automated tests and screen readers can adjust the value identically to `Slider`.
   - Displays a crisp live numeric pill badge (`24` or `6dp`) on the thumb/track, tinted with `ShutterAmber` (Text) or `StudioCyan` (Sketch).

---

## 5. Platform & Accessibility Non-Negotiables

- **`themes.xml`**: Update `android:windowBackground` from `#0D0F14` to `#0B0C0E` to match `ObsidianBackground` with zero cold-start flash.
- **Edge-to-edge**: Keep `enableEdgeToEdge(SystemBarStyle.dark(TRANSPARENT), SystemBarStyle.dark(TRANSPARENT))` in `MainActivity.kt`. Never double-apply `statusBars` + `displayCutout` insets.
- **Touch targets**: Every clickable/selectable/toggleable control MUST pass `assertTouchWidthIsAtLeast(48.dp)` and `assertTouchHeightIsAtLeast(48.dp)`.
- **`w320dp` safety**: Top bars must fit all visible actions with zero clipping or overlap at `w320dp-h640dp`.
- **No new dependencies**: Use only existing Compose Material 3, Foundation, Animation, Icons, and Coil 3 dependencies already in `gradle/libs.versions.toml`.
