# Stage 9 — Advanced Export and Optimization

## Implemented

- Export formats: JPEG, PNG, and WebP. JPEG and WebP expose quality 50–100; PNG remains lossless.
- Resolution presets: Original, 4096 px long edge, 2048 px long edge, and Custom dimensions.
- Preset sizes preserve the rendered image aspect ratio and never upscale. Custom dimensions are exact and may intentionally change the aspect ratio.
- Custom dimensions are validated: each edge 256–12000 px and at most 80 megapixels.
- Resizing happens after the same non-destructive render pipeline used by the existing editor. The source image and edit session are not modified.
- Export still writes a new MediaStore item and removes incomplete output on failure.
- Existing memory-budget sampling and bounded out-of-memory retries remain active. A memory-limited export clearly reports that the output was reduced.
- WebP uses `WEBP_LOSSY` on Android 11+ and the backwards-compatible `WEBP` encoder on Android 8–10.

## Usage

Open **Export** in the editor:

1. Select JPEG, PNG, or WebP.
2. Set quality for JPEG/WebP.
3. Choose Original, 4096 px, 2048 px, or Custom.
4. For Custom, enter width and height in pixels.
5. Save to `Pictures/Fati-X-Foto`.

The saved file is always a new image. The original photo and its editing parameters remain intact.

## Validation and limits

- Domain tests cover format metadata, resolution calculations, aspect-ratio preservation, no-upscale behavior, custom dimensions, and input bounds.
- Export still renders at the largest size allowed by the current device memory planner. If the device cannot hold the requested original-size render, the existing downsampling/retry policy takes precedence; therefore a memory-constrained device may produce a smaller result than the requested target.
- PNG ignores the quality slider because it is lossless.
- WebP encoder output may vary slightly by Android OS/device implementation.
- Device-level visual comparison and full Gradle build must be confirmed by GitHub Actions on the target project.
