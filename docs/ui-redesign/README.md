# SnapNote Camera — UI Redesign Specification

This directory contains the design specification for the SnapNote Camera UI redesign.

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
