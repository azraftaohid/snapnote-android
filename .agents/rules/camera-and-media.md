---
trigger: model_decision
description: "Load when touching CameraX binding/capture, camera permission, photo import, bitmap decoding/scaling/EXIF, annotation rendering or timestamp stamping, thumbnails, MediaStore export, FileProvider sharing, or files under filesDir/snaps, filesDir/drafts, or cacheDir/shared."
---
# Camera & Media Rules

## Bitmap Budget & Bounded Persistence (C-1, C-2, H-10, M-6)
- Every decode goes through `core.media.BoundedBitmapDecoder` on `@IoDispatcher`: bounds pass → power-of-2
  `inSampleSize` → EXIF transform (never re-mirroring front lens) → active aspect crop (`4:3`, `16:9`, `1:1`, `FULL`)
  for camera captures (gallery imports preserve native aspect ratio via `FULL` / no aspect crop)
  → exact downscale to longest side ≤ `MAX_EDIT_DIMENSION_PX` (2048, one constant) → recycle intermediates `!==` result.
- After capture or import, save *that* bounded JPEG as the draft/base file in `filesDir/drafts/<uuid>.jpg` and delete
  any raw temp capture file. Never persist raw 12–50 MP sensor files.
- OOM prevention is the contract (bounded decode + single active editing Bitmap, released when Studio leaves the back
  stack; `Retake` pops back to `CameraKey`), not catching `OutOfMemoryError` as guaranteed recovery.
- DO NOT call `ImageProxy.toBitmap()`, `BitmapFactory.decodeResource()`, or unbounded `decodeFile/decodeStream`
  (forbidden tokens enforced in `ArchitectureBoundaryTest` from P4).
- No bundled demo/stock image may exist. Capture or import failure ⇒ error UiState + snackbar, nothing else (C-8).

## EXIF Orientation (H-10) — `androidx.exifinterface` only
| Orientation | Matrix | Orientation | Matrix |
| :--- | :--- | :--- | :--- |
| `FLIP_HORIZONTAL` | `setScale(-1f, 1f)` | `TRANSPOSE` | `setRotate(90f); postScale(-1f, 1f)` |
| `ROTATE_180` | `setRotate(180f)` | `ROTATE_90` | `setRotate(90f)` |
| `FLIP_VERTICAL` | `setRotate(180f); postScale(-1f, 1f)` | `TRANSVERSE` | `setRotate(-90f); postScale(-1f, 1f)` |
| `NORMAL`/unknown | identity (no copy) | `ROTATE_270` | `setRotate(-90f)` |
- `ExifOrientationTest` asserts corner-pixel placement for all 8 orientations.

## CameraX (C-1, C-6, H-5, M-7)
- Capture via `takePicture(OutputFileOptions` with `Metadata.isReversedHorizontal = (lensFacing == FRONT)`, executor,
  `OnImageSavedCallback`) into a temp file, then run `BoundedBitmapDecoder` (aspect crop + ≤ 2048 downscale) to persist
  `filesDir/drafts/<uuid>.jpg`. Never mirror again in `BoundedBitmapDecoder`.
- Enforce mutual exclusion/cancellation between Shutter capture and Gallery import (never run both concurrently).
- `Preview` uses an aspect-matched `ResolutionSelector` (`AspectRatioStrategy` only, decoupled from the 2048 px
  capture budget), while `ImageCapture` uses a separate `ResolutionSelector` combining `AspectRatioStrategy` +
  `ResolutionStrategy` near the 2048 px budget.
- `PreviewView.ImplementationMode.PERFORMANCE`; never read `previewView.bitmap`.
- Bind in one effect keyed on (previewView, lensFacing, aspect bucket, lifecycleOwner): `ProcessCameraProvider.awaitInstance()`,
  set `surfaceProvider`, then `bindToLifecycle`. Never bind before `PreviewView` exists. Gate Flip with `hasCamera(selector)`.
- Bind failure ⇒ `CameraUiState.Error` + Retry. Clear error on Retry, lens change, and `ON_RESUME`; never latch it.
- Observe `cameraInfo.zoomState` reactively (handle `null` initial value); offer/clamp only `minZoomRatio..maxZoomRatio`.
- Update `imageCapture.targetRotation` from `DisplayManager.DisplayListener` (180° flips don't recreate).
- Camera controller owns the capture executor; shut it down only after unbind and in-flight callbacks.
- Flash via `imageCapture.flashMode` only when `cameraInfo.hasFlashUnit()`; torch stays off.

## Permission & Import (H-6)
- Re-check `CAMERA` on every `ON_RESUME` (`LifecycleEventEffect`). Denied with `shouldShowRequestPermissionRationale == false`
  after a request ⇒ CTA opens `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`.
- Import uses `PickVisualMedia.ImageOnly`, works without camera permission, shares the capture/import mutex, and runs
  through `BoundedBitmapDecoder` with `CameraAspectRatio.FULL` (preserving native aspect ratio, no crop) to persist
  the bounded draft JPEG first.

## WYSIWYG Rendering & Timestamp (H-7, M-5, M-11)
- `core.rendering.AnnotationRenderer.draw(canvas: android.graphics.Canvas, doc, widthPx, heightPx, stamp)` is the
  ONLY stroke/text/stamp renderer. Export draws on a bitmap canvas; Studio preview calls it inside
  `drawIntoCanvas { renderer.draw(it.nativeCanvas, …) }`.
- All geometry/alpha/colors/contrast come from `AnnotationRenderSpec` (scale = `min(w, h) / 390f`); no copies in features.
- Avoid hardware-vs-software `BlurMaskFilter` divergence on Neon Glow: render glow via layered alpha strokes or a
  software-backed layer consistently across preview and export.
- Inject one `FontProvider` (`res/font/*.ttf`) into both `AnnotationRenderer` and Studio's live text field
  (`FontFamily(fontProvider.typeface(option))`). No duplicate mappers; banned: `isFakeBoldText` (enforced from P5).
- Sketch: tap draws a dot; arrows shorter than `spec.minArrowLengthPx` are dropped; badges ignore pointer input while
  tool == SKETCH. Drag handlers end in `try/finally` so drag state always clears.
- Timestamp = snap/draft `createdAtMillis` (never `Date()` at save); pattern from `DateFormat.getBestDateTimePattern`
  honoring `DateFormat.is24HourFormat(context)`; drawn live in preview.

## Thumbnails (H-4)
- Coil 3 `AsyncImage` (`coil-compose` only; never `coil-network-*`) with the render `File` as model and explicit size.
  Each re-save writes a new UUID render file so caches bust. No hand-rolled `LruCache`/`produceState` loaders.

## MediaStore Export (C-7, M-6)
- Export only on explicit Save via injectable `MediaStoreClient`:
  - New row: insert into `Pictures/SnapNote` with `IS_PENDING=1` → write → `IS_PENDING=0`; any failure ⇒
    `resolver.delete(uri)` + failure result.
  - Existing `galleryUri`: atomic swap — insert a new `IS_PENDING=1` row → write JPEG → clear `IS_PENDING=0` →
    return the new URI so Room updates `galleryUri` → best-effort `delete(oldUri)` (catching `SecurityException`).
    Never open an existing row with `"wt"` truncation; a mid-write failure must leave the user's prior photo intact
    and never delete it.
- "Saved to gallery" copy only on exporter success; in-app-only success uses distinct copy.

## Share (M-3)
- Share never writes MediaStore or Room. Share stored render file; dirty Studio renders to `cacheDir/shared/<uuid>.jpg`
  on `@IoDispatcher`. Purge `cacheDir/shared` files > 24 h at startup.
- Intent: `ACTION_SEND`, `image/jpeg`, `EXTRA_STREAM` + `ClipData.newRawUri`, `FLAG_GRANT_READ_URI_PERMISSION`,
  `createChooser`; `ActivityNotFoundException` ⇒ snackbar. FileProvider paths: `snaps/`, `shared/` only.
