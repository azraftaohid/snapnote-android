---
trigger: model_decision
description: "Load when editing AndroidManifest.xml, res/xml backup/data-extraction/file_paths rules, permissions, dependencies that could add network access, ProGuard/R8 rules, signing, edge-to-edge/system bars/insets, launcher icons, touch targets, accessibility semantics, or user-visible strings."
---
# Security & Platform Rules

## Offline Manifest Boundary
- Allowed `android.permission.*`: `CAMERA` only. AndroidX's app-scoped
  `${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` is acceptable.
- Banned: `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`,
  `READ_MEDIA_*`, `MANAGE_EXTERNAL_STORAGE`. If a dependency merges one, strip it with `tools:node="remove"` plus a
  comment naming the dependency.
- `ManifestPolicyTest` (Robolectric, `PackageManager.GET_PERMISSIONS`) enforces both lists; keep it green.
- Haptics only through `View.performHapticFeedback`; never `Vibrator`.
- Only `MainActivity` is exported. `FileProvider`: `exported="false"`, `grantUriPermissions="true"`.
- Banned dependencies: OkHttp, Retrofit, Ktor, Moshi-over-network, Firebase, Play Services, `coil-network-*`.
  Check: `./gradlew :app:dependencies --configuration releaseRuntimeClasspath`.

## Secrets & Signing
- Never commit `.env`, `*.jks`, `*.keystore`, `keystore.properties`, or passwords.
- Debug uses AGP's default debug keystore. Release `signingConfig` is created only when env vars `KEYSTORE_PATH`,
  `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` are all present; otherwise an unsigned release still builds.

## Backup & Data Extraction (H-1)
- `data_extraction_rules.xml` (`<cloud-backup>` and `<device-transfer>`) and `backup_rules.xml` (API 29–30) MUST use
  an explicit **allow-list**: `<include domain="file" path="datastore/" />` only (never a denylist).
- Only DataStore settings may be backed up; photos, drafts, and Room databases are never included. `BackupRulesTest`
  parses both XMLs and asserts the strict allow-list.

## R8 / Release
- Release: `isMinifyEnabled = true`, `isShrinkResources = true`, `proguard-android-optimize.txt`.
- Rely on consumer rules from AndroidX, Hilt, Room, Navigation 3, kotlinx.serialization. Add a keep rule only with
  a comment naming the crash it fixes.
- Keep `-keepattributes SourceFile,LineNumberTable` and `-renamesourcefileattribute SourceFile`.
- `./gradlew assembleRelease` must pass for any change to deps, manifest, DI, Room, NavKeys, or reflection.

## Edge-to-Edge & Insets (H-3, M-8)
- Set a dark window background (`#0D0F14`) in `themes.xml` (P3) so system Light Mode never flashes white on cold start
  before Compose draws.
- `enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT), navigationBarStyle =
  SystemBarStyle.dark(Color.TRANSPARENT))`. The UI is always dark; never `SystemBarStyle.auto`.
- Apply each inset once per screen (in that screen's own phase): top bars `windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))`
  (never chain `.statusBarsPadding().displayCutoutPadding()`, which double-counts portrait cutouts); bottom docks
  `navigationBarsPadding()` or `windowInsetsPadding(WindowInsets.safeDrawing)`, never both; editor `imePadding()`.
- Layouts must work in portrait and landscape down to `w320dp`; no orientation lock.
- Adaptive icon `<monochrome>` is a single-color vector drawable, never a bitmap layer.

## Touch Targets & Accessibility (H-9, M-9)
- Ship each screen's strings, insets, 48dp touch targets, and TalkBack semantics in the screen's own phase (P3–P6).
- Every interactive element ≥ 48×48dp (`Modifier.minimumInteractiveComponentSize()` or explicit size); the visual
  ring may be smaller inside it. Verify with `assertTouchWidthIsAtLeast(48.dp)` / `assertTouchHeightIsAtLeast(48.dp)`.
- A top bar never holds more actions than fit at 320dp; secondary actions (Settings, Clear All) go to an overflow menu.
- Icon-only buttons get a `contentDescription` from `stringResource`; decorative icons use `null`.
- Color swatches: `Modifier.selectable(selected, role = Role.RadioButton)` + localized color name.
- Rows containing a Switch/RadioButton: `toggleable`/`selectable` on the row, `onCheckedChange = null` /
  `onClick = null` on the child (one TalkBack node).
- Busy controls keep their `contentDescription` and add `stateDescription` (e.g. shutter while capturing).
- Back buttons use "Navigate back" unless the destination is always the camera.

## Strings & Locale
- All user-visible text in `res/values/strings.xml`; counts via `<plurals>`. Enum labels map to `@StringRes` in
  `core.designsystem` immediately in P1; `core.model` holds no display strings.
- Display dates via `DateFormat.getBestDateTimePattern(Locale.getDefault(), …)`; no `Locale.US` for user-facing text.
- Delete unused resources (`purple_*`, `teal_*`, unused strings) when the owning phase touches them; Lint
  `UnusedResources` count may only shrink.
