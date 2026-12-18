# Stage 10 — Hybrid AI Photo Lab

## Android integration

- Default endpoint: `https://ai-photo-lab-api.alfatih120114.workers.dev/api/photo`.
- API token is entered by the app owner and stored with AndroidX Security Crypto.
- Online operations require an explicit confirmation before photo upload.
- The local ML Kit offline cutout remains available and does not call the Worker.
- For FLUX.2 Klein reference edits, the client bounds the uploaded preview to 500 px on the longest side. Bria background removal may use up to 2048 px.
- The output is decoded as a bitmap and added as a new editor layer; the original document remains intact.

## Worker integration

- `GET /api/health` checks that the Worker is deployed.
- `POST /api/photo` authenticates with `Authorization: Bearer <API_TOKEN>`.
- `analyze` uses Qwen 3.8 vision and returns text.
- Generative edit operations use FLUX.2 Klein 4B and return PNG base64.
- `background_remove` uses Bria RMBG 3.0 and is disabled by default. It requires an `AI_BUDGET` KV binding, `ENABLE_PAID_BACKGROUND_REMOVAL=true`, and a positive `PAID_IMAGE_DAILY_LIMIT`.

## Billing and limitations

Workers AI has a 10,000 Neurons/day free allocation. On Workers Paid, use beyond that allocation is billed at the published per-model rate. Bria RMBG 3.0 is listed at approximately US$0.018 per image. The KV limit is a conservative personal-use guard, not a transactional financial cap. Do not enable paid background removal for public users until proper user authentication and robust accounting are implemented.

FLUX.2 Klein image edits are generative, not guaranteed pixel-precise inpainting; the current client sends a reduced preview image. Offline background removal remains the zero-network fallback.
