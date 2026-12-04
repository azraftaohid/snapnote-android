---
trigger: model_decision
description: "Load when touching CameraX binding/capture, camera permission, photo import, bitmap decoding/scaling/EXIF, annotation rendering or timestamp stamping, thumbnails, MediaStore export, FileProvider sharing, or files under filesDir/snaps, filesDir/drafts, or cacheDir/shared."
---
# Camera & Media Rules

## Bitmap Budget (C-1, C-2, H-10)
- Every decode goes through `core.media.BoundedBitmapDecoder` on `@IoDispatcher`: bounds pass → power-of-2
  `inSampleSize` → exact downscale to longest side ≤ `MAX_EDIT_DIMENSION_PX` (2048, one constant) → EXIF transform →
  recycle every intermediate that `!==` the result.
- DO NOT call `ImageProxy.toBitmap()`, `BitmapFactory.decodeResource()`, or unbounded `decodeFile/decodeStream`
  (forbidden tokens in `ArchitectureBoundaryTest`).
- No bundled demo/stock image may exist. Capture or import failure ⇒ error UiState + snackbar, nothing else (C-8).
- Studio holds exactly one editing Bitmap, released when the Studio entry leaves the back stack.

## EXIF Orientation (H-10) — `androidx.exifinterface` only
| Orientation | Matrix | Orientation | Matrix |
| :--- | :--- | :--- | :--- |
| `FLIP_HORIZONTAL` | `setScale(-1f, 1f)` | `TRANSPOSE` | `setRotate(90f); postScale(-1f, 1f)` |
| `ROTATE_180` | `setRotate(180f)` | `ROTATE_90` | `setRotate(90f)` |
| `FLIP_VERTICAL` | `setRotate(180f); postScale(-1f, 1f)` | `TRANSVERSE` | `setRotate(-90f); postScale(-1f, 1f)` |
| `NORMAL`/unknown | identity (no copy) | `ROTATE_270` | `setRotate(-90f)` |
- `ExifOrientationTest` asserts corner-pixel placement for all 8 orientations.

## CameraX (C-1, C-6, H-5, M-7)
- Capture with `takePicture(OutputFileOptions(draftFile), executor, OnImageSavedCallback)` into
  `filesDir/drafts/<uuid>.jpg`; decode via `BoundedBitmapDecoder` (honors CameraX EXIF). Front lens mirroring is
  applied in the decoder step, not by re-rotating raw frames.
- `Preview` and `ImageCapture` share one `ResolutionSelector` (`AspectRatioStrategy` + `ResolutionStrategy` near the edit budget).
- `PreviewView.ImplementationMode.PERFORMANCE`; never read `previewView.bitmap`.
- Bind in one effect keyed on (previewView, lensFacing, aspect bucket, lifecycleOwner): `ProcessCameraProvider.awaitInstance()`,
  set `surfaceProvider`, then `bindToLifecycle`. Never bind before the `PreviewView` exists.
- Gate Flip with `cameraProvider.hasCamera(selector)`.
- Bind failure ⇒ `CameraUiState.Error` + Retry. Clear the error on Retry, lens change, and `ON_RESUME`; never latch it.
- Zoom: offer/clamp only values in `zoomState.value.minZoomRatio..maxZoomRatio`.
- Update `imageCapture.targetRotation` from a `DisplayManager.DisplayListener` (180° flips don't recreate).
- The camera controller owns the capture executor; shut it down only after unbind and in-flight callbacks.
- Flash via `imageCapture.flashMode` only when `cameraInfo.hasFlashUnit()`; torch stays off.

## Permission & Import (H-6)
- Re-check `CAMERA` on every `ON_RESUME` (`LifecycleEventEffect`).
- Denied with `shouldShowRequestPermissionRationale == false` after a request ⇒ CTA opens
  `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`.
- Import uses `PickVisualMedia.ImageOnly` and works without camera permission; it copies into a draft file first.

## WYSIWYG Rendering & Timestamp (H-7, M-5, M-11)
- `core.rendering.AnnotationRenderer.draw(canvas: android.graphics.Canvas, doc, widthPx, heightPx, stamp)` is the
  ONLY stroke/text/stamp renderer. Export draws on a bitmap canvas; Studio preview calls it inside
  `drawIntoCanvas { renderer.draw(it.nativeCanvas, …) }`.
- All geometry/alpha/colors/contrast come from `AnnotationRenderSpec` (scale = `min(w, h) / 390f`); no copies in features.
- The live text field uses `FontFamily(spec.typeface(option))` and spec-derived size/padding/radius.
  Banned: `isFakeBoldText`; one static TTF registered under multiple weights.
- Sketch: single tap draws a dot; arrows shorter than `spec.minArrowLengthPx` are dropped; badges ignore pointer
  input while tool == SKETCH. Drag handlers end in `try/finally` so drag state always clears.
- Timestamp value = snap/draft `createdAtMillis` (never `Date()` at save); pattern from
  `DateFormat.getBestDateTimePattern(locale, …)` honoring `DateFormat.is24HourFormat(context)`; drawn live in preview.

## Thumbnails (H-4)
- Coil 3 `AsyncImage` with the render `File` as model and explicit size. Each re-save writes a new UUID render file,
  so the model changes and caches bust. No hand-rolled `LruCache`/`produceState` loaders. Never add `coil-network-*`.

## MediaStore Export (C-7, M-6)
- Export only on explicit Save: insert into `Pictures/SnapNote` with `IS_PENDING=1` → write → `IS_PENDING=0`;
  any exception ⇒ `resolver.delete(uri)` + failure result. Access goes through an injectable `MediaStoreClient`.
- Re-save overwrites the recorded `galleryUri` (mode `"wt"`, same pending cycle) when writable; otherwise insert new
  and record it. "Saved to gallery" copy only on exporter success; in-app-only success uses distinct copy.

## Share (M-3)
- Share never writes MediaStore or Room. Share the stored render file; a dirty Studio renders to
  `cacheDir/shared/<uuid>.jpg` on `@IoDispatcher`. Purge `cacheDir/shared` files older than 24 h at startup.
- Intent: `ACTION_SEND`, `image/jpeg`, `EXTRA_STREAM` + `ClipData.newRawUri`, `FLAG_GRANT_READ_URI_PERMISSION`,
  wrapped in `createChooser`; `ActivityNotFoundException` ⇒ snackbar. FileProvider paths: `snaps/`, `shared/` only.
