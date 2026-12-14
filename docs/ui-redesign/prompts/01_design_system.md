# Prompt 01 — Phase 1: Design System & Shared Primitives

> Copy and send everything below the divider to **Claude Opus 5.5**.

---

You are implementing **Phase 1 (Design System & Shared Primitives)** of the SnapNote Camera UI redesign in `/home/coder/project/snapnote-android`.

## Required Reading (Read First)
1. `AGENTS.md`
2. `.agents/rules/architecture.md`, `.agents/rules/security-and-platform.md`, `.agents/rules/testing-and-build.md`
3. `docs/ui-redesign/README.md`
4. `docs/ui-redesign/DESIGN_SYSTEM.md`
5. Existing files in `app/src/main/java/me/azraftaohid/snapnote/core/designsystem/` and `app/src/main/res/values/themes.xml`

## Scope (Phase 1 Only)
Stay strictly scoped to `core.designsystem` and `res/values/themes.xml`. Do **not** redesign individual feature screens yet (those are Phases 2–5), except any tiny call-site compatibility adjustment required to keep existing screens compiling and passing tests.

### Tasks
1. **Update color tokens (`core/designsystem/Color.kt` & `Theme.kt`)**:
   - Update neutral surfaces to the matte-carbon studio palette defined in `docs/ui-redesign/DESIGN_SYSTEM.md`:
     - `ObsidianBackground = Color(0xFF0B0C0E)`
     - `ObsidianSurface = Color(0xFF14161A)`
     - `ObsidianSurfaceVariant = Color(0xFF1C1F26)`
     - `ObsidianElevated = Color(0xFF242832)`
     - Add `SurfaceScrim = Color(0xC714161A)`, `HairlineBorder = Color(0x14FFFFFF)`, `HairlineDivider = Color(0x0FFFFFFF)`.
   - Update text tokens (`TextPrimaryDark = 0xFFF4F5F7`, `TextSecondaryDark = 0xFF9CA3AF`, `TextMutedDark = 0xFF6B7280`).
   - Update primary accent (`ShutterAmber = 0xFFFF9233`, `ShutterAmberBright = 0xFFFFB066`, `ShutterAmberContainer = 0xFF36200B`, `OnShutterAmber = 0xFF140B00`) and keep secondary accent (`StudioCyan = 0xFF38BDF8`, `StudioCyanContainer = 0xFF0B2C3E`, `OnStudioCyan = 0xFF001B29`) plus `CoralAlert` and `MintSuccess`.
   - **Keep `AnnotationPalette` completely unchanged** (all 8 ARGB ints in exact order).
   - Wire `outline = HairlineBorder` and `outlineVariant = HairlineDivider` in `SnapNoteDarkColorScheme`.
2. **Update cold-start window background (`res/values/themes.xml`)**:
   - Change window background from `#0D0F14` to `#0B0C0E` so cold start matches `ObsidianBackground` with zero flash.
3. **Refine typography (`core/designsystem/Type.kt`)**:
   - Align `headlineMedium`, `titleLarge`, `titleMedium`, `titleSmall`, `bodyMedium`, `labelLarge`, `labelMedium`, `labelSmall` with `docs/ui-redesign/DESIGN_SYSTEM.md` using the existing `FontProvider` families only (no new font resources).
4. **Upgrade existing shared primitives**:
   - `StudioHeaderComponents.kt`:
     - Update `StudioCircleIconButton` to default to `ObsidianSurfaceVariant` (or `SurfaceScrim` when `translucent = true`), `1.dp` `HairlineBorder`, and `highlightBorder = false` by default (remove amber rings from back buttons). Preserve `48.dp` touch target and `40.dp`–`42.dp` visual circle.
     - Update `StudioScreenHeader` to accept an optional `trailingContent: @Composable () -> Unit = {}` slot and use refined matte-carbon chrome while preserving all existing parameters, insets (`statusBars.union(displayCutout).only(Top + Horizontal)`), and `testTag`s.
   - `ColorSwatchRow.kt`:
     - Refine active swatch ring: `30.dp` color dot with a crisp `2.dp` active outer ring (`activeRingColor: Color = TextPrimaryDark`) separated by a `2.dp` dark gap, keeping `48.dp` touch target, `Role.RadioButton`, `selectableGroup()`, and `${tagPrefix}_$index` testTags.
5. **Add new reusable primitives in `core.designsystem`**:
   - `StudioSegmentedControl.kt`: Reusable `StudioSegmentedControl<T>` pill container (`ObsidianSurfaceVariant`, `RoundedCornerShape(50)`, `1.dp` `HairlineBorder`) with `>= 48.dp` accessible segment touch targets, `selectableGroup()`, `Role.RadioButton` / `Role.Tab`, per-item optional icon, and configurable active container/content colors (supporting `ShutterAmber` and `StudioCyan`).
   - `StudioSectionGroup.kt`: Reusable `StudioSectionGroup(eyebrow: String, ...)` rendering the uppercase monospace eyebrow above a unified `ObsidianSurface` `RoundedCornerShape(20.dp)` card with `1.dp` `HairlineBorder`, plus a `StudioHairlineDivider()` helper.
6. **Tests**:
   - Add targeted Compose/Robolectric unit tests for `StudioSegmentedControl` (48dp touch targets, selection semantics, callbacks) and verify `ArchitectureBoundaryTest`, `ManifestPolicyTest`, and all existing UI tests remain green.

## Guardrails
- No new dependencies, no new permissions, no Compose imports in non-UI `core.*` packages.
- Keep `res/` free of unused resources (`UnusedResources` Lint clean).
- Keep files modular (≤ 500 lines).

## Verification Gate (Mandatory Before Finishing)
Run both commands (because `res/values/themes.xml` changed) and report exact commands and outcomes:
```bash
./gradlew ktlintCheck lintDebug testDebugUnitTest
./gradlew lintRelease assembleDebug assembleRelease
```
