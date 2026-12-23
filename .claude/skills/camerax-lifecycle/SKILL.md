---
name: camerax-lifecycle
description: CameraX 1.4.2 usage in Photobooth Studio — binding Preview/ImageCapture/ImageAnalysis with UseCaseGroup+ViewPort, ImageAnalysis formats/rotation/ImageProxy closing, takePicture callbacks, CameraEffect/SurfaceProcessor (GPU warp), coordinate transforms, lens switching. Use when touching CameraActivity, analyzers, GpuFaceWarp*, or FaceCoordinateMapper.
---

# CameraX & Camera Lifecycle (project version: **CameraX 1.4.2**)

Official docs (developer.android.com/media/camera/camerax) now show CameraX **1.5+/1.7** APIs.
Do NOT use them here: `SessionConfig`, `OUTPUT_IMAGE_FORMAT_NV21` (1.5), `OUTPUT_IMAGE_FORMAT_PRIVATE`/`getHardwareBuffer` (1.7), Kotlin `awaitInstance`. Use the 1.4.2 equivalents below.

## Binding (main thread)
```java
ListenableFuture<ProcessCameraProvider> f = ProcessCameraProvider.getInstance(ctx);
f.addListener(() -> { provider = f.get(); bind(); }, ContextCompat.getMainExecutor(ctx));
// bind():
provider.unbindAll();
UseCaseGroup.Builder g = new UseCaseGroup.Builder().setViewPort(previewView.getViewPort())
        .addUseCase(preview).addUseCase(imageCapture).addUseCase(imageAnalysis);
if (gpu) g.addEffect(gpuFaceWarpEffect);          // CameraEffect.PREVIEW only
provider.bindToLifecycle(this, selector, g.build());
```
- `previewView.getViewPort()` is null until laid out → `previewView.post(this::bind)`.
- Wrap a GPU-effect bind in try/catch and **retry without the effect** — the normal camera must never depend on GPU.
- Never rebind while a capture sequence runs (it replaces `ImageCapture` → `takePicture` fails). Defer.
- Lens switch: check `provider.hasCamera(selector)` first.
- Resolution: use `ResolutionSelector` (1.3+). `setTargetResolution`/`setTargetAspectRatio` are deprecated.

## ImageAnalysis
- Project config: `STRATEGY_KEEP_ONLY_LATEST`, `OUTPUT_IMAGE_FORMAT_RGBA_8888`, `setOutputImageRotationEnabled(true)` (buffer delivered upright, `rotationDegrees == 0`; required because MediaPipe gets the raw buffer).
- RGBA: single plane, bytes R,G,B,A; `rowStride` may be > `width*4`; last row may be only `width*pixelStride` bytes.
- YUV_420_888: 3 planes; U/V `pixelStride` 1 or 2; respect each plane's own strides.
- **Always `imageProxy.close()`** exactly once (finally, or ownership handed to an async consumer that closes it). Never close `imageProxy.getImage()` directly.
- ML Kit `InputImage.fromMediaImage` supports only YUV_420_888/JPEG → for RGBA use `InputImage.fromBitmap`.
- `ImageProxy.toBitmap()` exists in 1.4 (allocates; fine for occasional use).

## ImageCapture
- `takePicture(executor, OnImageCapturedCallback)`: copy JPEG bytes, read `getCropRect()` + `getImageInfo().getRotationDegrees()`, then **close immediately**; decode on another executor.
- cropRect is in un-rotated buffer coordinates → crop, then rotate, then (front + mirror setting) flip once.
- `onError` may arrive after the user left → check the capture session id.

## Coordinate transforms (landmarks → screen)
- `ImageProxyTransformFactory` (`setUsingCropRect(true)`, `setUsingRotationDegrees(true)`) + `previewView.getOutputTransform()` → `new CoordinateTransform(src, dst).mapPoints(pts)`. Needs `@OptIn(markerClass = TransformExperimental.class)`.
- `OutputTransform.getMatrix()` and its constructor are `@RestrictTo` (lint **error**). For other spaces use public sensor matrices: `PreviewView.getSensorToViewTransform()`, `SurfaceOutput.getSensorToBufferTransform()`, `ImageInfo.getSensorToBufferTransformMatrix()`.

## CameraEffect / SurfaceProcessor (GpuFaceWarp*)
- Output surface exists only **after** binding with the effect — don't require it before binding.
- Per frame: `surfaceTexture.updateTexImage(); getTransformMatrix(st); surfaceOutput.updateTransformMatrix(out, st);` then sample with `out` and standard texcoords `{0,0, 1,0, 0,1, 1,1}` (CameraX `GLUtils.TEX_COORDS`). `out` already contains GL flip, rotation, mirroring and crop.
- All EGL/GL on one HandlerThread; catch exceptions there (uncaught = app crash) and report via error listener.
- Close `SurfaceOutput` on `EVENT_REQUEST_CLOSE`; call `request.willNotProvideSurface()` when you cannot.

## Pitfalls seen in this repo
- Requiring "output surface ready" before binding the GPU effect → effect never bound.
- `updateTransformMatrix(stMatrix, identity)` (arguments swapped).
- Rebinding from async init callbacks during countdown/capture.

## Test checklist
- [ ] Back & front camera, portrait; switch during idle; switch disabled while capturing
- [ ] Face boxes/effects align on both lenses (front is mirrored)
- [ ] Effect NONE vs BIG_EYES: preview orientation identical (GPU path)
- [ ] Home button mid-countdown → no crash, capture cancelled; return → camera restarts
- [ ] Analyzer never stalls (preview hint keeps updating after 1 min)
