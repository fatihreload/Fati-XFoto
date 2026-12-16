# Stage 8 — AI Photo Editor

## Implemented

- AI Lab tab in the editor, retaining the existing Stage 1–7 editor and document history.
- Offline human-subject cutout using ML Kit Selfie Segmentation (single-image mode). The output is a PNG with a confidence-derived alpha channel.
- Configurable online provider for background removal, object removal, generative fill, portrait enhancement, upscaling, background replacement, and restoration.
- Provider endpoint and bearer token are stored in AndroidX Security Crypto encrypted preferences backed by Android Keystore.
- Successful output can be added as a new editable image layer. The base photo is not overwritten.
- Busy indicator, encrypted-settings failure handling, HTTP error reporting, response validation, and bounded error text.

## Online provider contract

Configure a complete endpoint URL in **AI Lab → API SETTINGS**. Use HTTPS in production. The app sends one `POST` request with `Content-Type: application/json` and optional `Authorization: Bearer <token>`.

Request JSON:

```json
{
  "operation": "background_remove",
  "prompt": "optional instruction",
  "image": "base64-encoded JPEG",
  "image_mime_type": "image/jpeg"
}
```

The provider must return either an image response (`image/png` or `image/jpeg`) or JSON with an `image_base64` (preferred) or `image` string containing base64 image data. The endpoint is deliberately user-configurable; no vendor endpoint or secret is embedded in the APK. A server-side proxy is recommended so provider secrets are not distributed to clients.

Operation identifiers sent in the `operation` field:

| AI Lab tool | Identifier |
|---|---|
| AI Background Removal | `background_remove` |
| AI Object Removal | `object_remove` |
| Generative Fill | `generative_fill` |
| AI Portrait Enhancement | `portrait` |
| AI Image Upscaling | `upscale` |
| Background Replacement | `background_replace` |
| AI Image Restoration | `restore` |


## Limits and safety

- Only **Offline Background Removal** is processed locally in this stage. ML Kit selfie segmentation targets visible human subjects; it is not a general-purpose object/background segmentation model and may perform poorly on groups, pets, complex occlusions, or small subjects.
- The seven other AI operations require a compatible remote provider implementing the contract above. They are not available offline and are not bundled as fake local effects.
- Online requests transmit the selected image to the endpoint configured by the user. Review that provider's privacy and retention policy before use.
- Images are encoded as JPEG for upload (alpha is not retained in the request). Generated output is decoded as a bitmap and added as a normal layer. AI receives the editor preview bitmap (not a separate full-resolution decode), so output resolution is bounded by the preview size in this stage. Existing base photo and edit history remain intact.
- A provider may impose request-size limits, latency, billing, or content restrictions. Network timeouts and non-2xx responses are shown in the panel.

## Build / test

```bash
./gradlew testDebugUnitTest assembleDebug
```

The Stage 8 operation catalog has a JVM unit test. Device-level segmentation quality and encrypted-preference behavior should additionally be exercised on Android 8+ devices before release.
