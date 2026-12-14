# Implementation Prompts for Claude Opus 5.5

This folder contains five sequential, self-contained implementation prompts engineered for **Claude Opus 5.5** to implement the SnapNote UI redesign cleanly, one vertical slice at a time.

## Recommended Execution Workflow
1. Run one prompt per fresh session (or compact context between phases) so each phase stays tightly scoped.
2. Execute in numerical order (`01` → `05`), committing a green verification gate after each phase:
   - **Phase 1**: [01_design_system.md](01_design_system.md) — Matte-carbon palette, typography refinements, `themes.xml`, shared `core.designsystem` primitives
   - **Phase 2**: [02_camera_screen.md](02_camera_screen.md) — Minimal top HUD, thumb-zone mode rail, symmetrical 3-slot shutter deck with latest snap thumbnail, landscape parity
   - **Phase 3**: [03_studio_editor.md](03_studio_editor.md) — Responsive top bar (`Save` pill CTA + grouped `Undo/Redo`), floating vertical edge size/stroke slider, modular bottom dock, landscape parity
   - **Phase 4**: [04_captures_gallery.md](04_captures_gallery.md) — 2-column visual card grid (default) + Grid/List toggle + `All / Text / Sketch` filter pills + `SnapNoteNavHost` scroll-to-top
   - **Phase 5**: [05_settings_screen.md](05_settings_screen.md) — Flat grouped sections, 3-way segmented `After Capture`, live Text & Sketch default preview banners, calm Backup & Reset sections
3. Every prompt instructs Claude Opus 5.5 to read `AGENTS.md`, `.agents/rules/*`, and `docs/ui-redesign/*` first, preserve offline/accessibility/architecture red lines, update tests cleanly alongside intentional UI changes, and pass the full Gradle verification gate before finishing.

> **Tip**: If your Claude Opus 5.5 client supports image attachments, attach the corresponding mockup from `docs/ui-redesign/mockups/` alongside the prompt (or let it inspect the local image file directly in the workspace).
