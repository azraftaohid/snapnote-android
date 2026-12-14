# SnapNote Camera — UI Redesign Specification

This directory contains the complete design specification, visual mockups, and phased implementation prompts for modernizing the SnapNote Camera UI.

## Design Goals
1. **Photo-first simplicity**: Quiet matte-carbon chrome and hairline borders (`rgba(255,255,255,0.08)`) replace heavy neon-bordered circles and nested cards so the viewfinder and annotated photos remain the hero.
2. **One-handed ergonomics**: High-frequency actions (post-capture mode selector, zoom, shutter, recent snaps, flip) live in the natural thumb zone; Studio size/stroke adjustment moves to a floating vertical edge slider on the canvas edge.
3. **Functional clarity**: Clear visual hierarchy (`Save` pill CTA vs. utility icons, visual brush buttons instead of raw text chips, visual 2-column Captures gallery with instant filters, and live default previews in Settings).
4. **Zero regression on SnapNote red lines**: Strictly offline (`CAMERA` permission only), always-dark edge-to-edge, `≥ 48×48dp` touch targets, TalkBack semantics, portrait + landscape parity, `w320dp` top-bar safety, and full Robolectric + Lint + ktlint gate compliance.

## Confirmed Design Decisions
- **Accent Palette**: Primary **Warm Amber** (`#FF9233`) for camera shutter, Save CTA, Text tool, and active controls, paired with a disciplined secondary **Studio Cyan** (`#38BDF8`) reserved specifically for Freehand Sketch mode / brush accents and secondary info states (never competing borders across every widget).
- **Studio Size & Stroke Control**: Floating translucent **vertical edge slider** anchored to the left edge of the photo canvas stage (accessible, touch-friendly `48dp` hit width, live value badge), keeping the bottom dock ultra-compact.
- **Recent Captures Gallery**: **2-column visual card grid** as the default view (3–4 columns on wide/landscape viewports), with a **Grid / List toggle** in the header and client-side **`All` / `Text` / `Sketch` filter pills**.

## Documents in This Package
| Document | Purpose |
| :--- | :--- |
| [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md) | Color tokens, matte-carbon surfaces, typography scale, radii, hairlines, shared Compose primitives, accessibility & `w320dp` rules |
| [SCREEN_SPECS.md](SCREEN_SPECS.md) | Screen-by-screen functional, visual, landscape, `UiState`, `strings.xml`, and `testTag` specifications |
| [prompts/README.md](prompts/README.md) | Execution guide & 5 phased implementation prompts tailored for **Claude Opus 5.5** |

## Visual Mockups
| Camera | Studio (Text & Sketch) |
| :---: | :---: |
| ![Camera Redesign](mockups/mockup_camera.jpg) | ![Studio Redesign](mockups/mockup_studio.jpg) |

| Recent Captures | Settings |
| :---: | :---: |
| ![Recent Captures Redesign](mockups/mockup_captures.jpg) | ![Settings Redesign](mockups/mockup_settings.jpg) |

> **Note on secondary accent**: The Studio mockup illustrates the unified amber baseline; per confirmed decision #1, Sketch mode active accents (Sketch segment highlight, active brush accent, brush width edge slider fill) may use the refined **Studio Cyan** (`#38BDF8`) defined in [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md) while keeping the exact same calm matte-carbon chrome and hairline geometry.

## Phased Rollout Order
1. **Phase 1 — Design System & Tokens** ([prompts/01_design_system.md](prompts/01_design_system.md))
2. **Phase 2 — Camera Screen** ([prompts/02_camera_screen.md](prompts/02_camera_screen.md))
3. **Phase 3 — Studio Annotation Editor** ([prompts/03_studio_editor.md](prompts/03_studio_editor.md))
4. **Phase 4 — Recent Captures Gallery** ([prompts/04_captures_gallery.md](prompts/04_captures_gallery.md))
5. **Phase 5 — Settings Screen** ([prompts/05_settings_screen.md](prompts/05_settings_screen.md))
