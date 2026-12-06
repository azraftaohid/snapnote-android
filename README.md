# SnapNote Camera

Offline Android camera that opens text or sketch annotation tools right after capture and saves editable snaps on-device—great for recording measurements, marking details, and sharing quick visual notes.

## Screenshots

| Camera | Annotate | Recent Captures | Settings |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/camera.png" width="200" alt="Camera screen" /> | <img src="docs/screenshots/annotation.png" width="200" alt="Annotation screen" /> | <img src="docs/screenshots/recent_captures.png" width="200" alt="Recent Captures screen" /> | <img src="docs/screenshots/settings.png" width="200" alt="Settings screen" /> |

## Features

- **Instant Notes & Sketching**: Opens text input with keyboard, freehand drawing, or a tool chooser immediately after capture.
- **Flexible Text & Brushes**: Drag, pinch-to-resize, and style text labels (`Glass Pill`, `Solid Tag`, `Clean Shadow`, `Stamp Box` across 4 bundled fonts), or draw with `Ink Pen`, `Highlighter`, `Arrow`, and `Neon Glow` brushes with undo/redo.
- **Camera & Gallery Import**: Switch aspect ratios (`4:3`, `16:9`, `1:1`, `Full`), toggle flash (`Off`, `On`, `Auto`), flip lenses, zoom (`1x`/`2x` and pinch), tap to focus, or import existing photos from the system photo picker while preserving their native aspect ratio.
- **Editable On-Device Snaps**: Reopen saved snaps from **Recent Captures** to edit annotations later, export rendered JPEGs to `Pictures/SnapNote`, or share via Android's share sheet.
- **Customizable Defaults**: Configure post-capture behavior, default text/brush styles, aspect ratio, composition grid, haptics, and optional date/time stamps in **Settings**.
- **100% Offline**: No network permissions, analytics, or cloud uploads—all snaps and drafts stay on-device.

## Requirements & Permissions

- **Android**: `minSdk 29` (Android 10) or higher (`targetSdk 36`).
- **Camera (`android.permission.CAMERA`)**: The app's sole permission, used to capture photos. You can still import and annotate existing photos without granting camera access.

## Build & Verify

Requires **JDK 21** and the Gradle wrapper (`./gradlew`).

```bash
# Run formatting, lint checks, and all JVM unit/Robolectric tests
./gradlew ktlintCheck lintDebug lintRelease testDebugUnitTest

# Build debug and release APKs
./gradlew assembleDebug assembleRelease
```

To install from source via Android Studio, open the repository, connect an Android 10+ device or emulator, and click **Run**.
