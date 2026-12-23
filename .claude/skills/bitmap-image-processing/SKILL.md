---
name: bitmap-image-processing
description: Bitmap ownership/recycling, decode/crop/rotate/mirror, collage composition, pixel warps, RGBA/YUV buffer conversion and file export in Photobooth Studio (CameraUtils, PhotoFaceEffectProcessor, FaceLandmarkerCameraAnalyzer converters, EditorActivity export). Use whenever creating, transforming, recycling or saving Bitmaps or reading ImageProxy planes.
---

# Bitmap & Image Processing

## Ownership contract (write it in the Javadoc of every Bitmap-returning method)
- State whether the method **consumes** its input (`cropAndOrientBitmap`, `rotateBitmap`, `flipHorizontally` recycle the input when they return a new one) or **never touches** it (`centerCrop`, `composeCollage`, `PhotoFaceEffectProcessor.applyEffect`).
- Only the owner recycles. Never recycle a Bitmap still set on an `ImageView` or being read by another thread.

## Same-instance traps (real Android behaviour)
- `Bitmap.createScaledBitmap(src, w, h, f)` and `Bitmap.createBitmap(src, x, y, w, h[, m, f])` **return `src` itself** when `src` is immutable and the result would be identical. Mutable sources always get a copy.
- So `if (result != scaled) scaled.recycle()` can recycle the caller's bitmap when `scaled == src`. Guard: `scaled != source`.
- Effects create mutable bitmaps (`createBitmap(w,h,ARGB_8888)` + `setPixels`) — behaviour differs from immutable decoded shots. Test both.

## Capture pipeline (CameraActivity → Editor → Result)
1. JPEG bytes → `CameraUtils.processCapturedJpeg` (decode ARGB_8888 → cropRect in buffer coords → rotate by ImageProxy rotation (no EXIF) → center-crop/scale to cell 900×900 → mirror once if front && mirror-selfie).
2. `PhotoFaceEffectProcessor.applyEffect(shot, effect)` → original on NONE / no face / not ready / error / OOM.
3. `composeCollage(shots, layout)` per `LayoutGeometry` (1x1 948², 2x2 1896², strip3 948×2796; cells 900²) → throws on recycled shot.
4. `saveBitmapToCachePng` → path in Intent `EditorActivity.EXTRA_IMAGE_PATH` (+ `EXTRA_LAYOUT_CONFIG`).
5. Editor `exportImage()` decodes full-res, draws filter/frame/stickers (scaled from view size) → `saveBitmapToCacheJpeg` (checks `compress` result) → `ResultActivity.EXTRA_IMAGE_PATH` → gallery via MediaStore (API 29+) / legacy path.

## Buffer conversion rules
- Read planes by **absolute index from 0**; don't depend on or mutate `buffer.position()` (use `duplicate()`).
- Validate: width/height > 0, plane present, `pixelStride >= 4` and `rowStride >= width*pixelStride` (RGBA), required bytes `(h-1)*rowStride + w*pixelStride <= limit()`. Throw `IllegalArgumentException` (RGBA) / return null (YUV) instead of producing garbage.
- YUV→RGB: each plane uses its own row/pixel stride; chroma at `(y/2, x/2)`.

## Performance / memory
- No per-pixel object allocation; precompute region arrays; restrict warps to the region bounding box.
- Catch `OutOfMemoryError` around optional processing and keep the original.
- Prefer `inSampleSize` for previews (`decodeFile(path, maxSize)`), full-res only for export.

## Test checklist (`CameraUtilsCollageTest`, `FaceFrameConverterEdgeCaseTest`)
- [ ] Shots alive after `composeCollage` for 1x1/2x2/strip3; order = cell index
- [ ] `centerCrop` with immutable source at scale 1 doesn't recycle it
- [ ] Rotation 90 + mirror applied once
- [ ] RGBA tightly packed / padded rows / position≠0 / short buffer / bad strides
- [ ] Exported JPEG exists, non-zero length, opens in gallery (device)
