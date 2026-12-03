# AI Guardian Metric Depth API

This service runs the **metric** (meters) Depth Anything V2 Small checkpoints on a server/GPU. It receives a camera frame plus one normalized YOLO bounding box and returns robust object-region depth percentiles.

- Indoor checkpoint: `depth-anything/Depth-Anything-V2-Metric-Indoor-Small-hf`
- Outdoor checkpoint: `depth-anything/Depth-Anything-V2-Metric-Outdoor-Small-hf`
- API: `POST /v1/depth/estimate`
- Health: `GET /health`

The official Hugging Face metric checkpoints are fine-tuned for indoor Hypersim and outdoor Virtual KITTI 2. Select the scene type deliberately; neither model is a certified ranging instrument.

## Run locally

Python 3.10+ and a CUDA-capable PyTorch environment are recommended.

```bash
cd depth-service
python -m venv .venv
# Activate the environment, then install a PyTorch build matching your machine.
pip install -r requirements.txt
export DEPTH_API_KEY="$(python -c 'import secrets; print(secrets.token_urlsafe(32))')"
uvicorn app:app --host 0.0.0.0 --port 8000
```

On Windows PowerShell, set the key with `$env:DEPTH_API_KEY = "..."`.

The first request downloads the selected model from Hugging Face. Model weights are cached under `HF_HOME`.

## Configure the Android client

After deploying this service with HTTPS, add these properties to your user-level Gradle properties file (`~/.gradle/gradle.properties` on Linux/macOS or `%USERPROFILE%\\.gradle\\gradle.properties` on Windows):

```properties
DEPTH_API_URL=https://your-depth-host.example
DEPTH_API_KEY=your-service-key
DEPTH_SCENE_TYPE=indoor
```

The Android build reads these properties into `BuildConfig`. **The API key is compiled into the APK and can be extracted. This is prototype-only authentication, not suitable for a public production release.** Before publishing, replace it with short-lived user/device authorization or an authenticated backend proxy with rate limits and app attestation. Do not commit secrets to the repository.

Set `DEPTH_SCENE_TYPE=outdoor` for outdoor-focused testing. The indoor and outdoor checkpoints are trained on different synthetic domains; the app does not yet auto-classify scene type.

## Request

Send multipart form data:
- `image`: JPEG/PNG camera frame
- `left`, `top`, `right`, `bottom`: normalized YOLO box coordinates in [0, 1]
- `scene_type`: `indoor` or `outdoor`

Header: `Authorization: Bearer <DEPTH_API_KEY>`.

Example:

```bash
curl -X POST http://localhost:8000/v1/depth/estimate \
  -H "Authorization: Bearer $DEPTH_API_KEY" \
  -F "image=@frame.jpg" \
  -F "left=0.25" -F "top=0.20" -F "right=0.70" -F "bottom=0.90" \
  -F "scene_type=indoor"
```

Response contains median, 10th and 90th percentile depths in meters. The ROI excludes a 15% border to reduce background contamination. The confidence label is a within-box consistency heuristic, not a calibrated probability.

## Production requirements

- Deploy behind HTTPS on a GPU-backed host.
- Set `DEPTH_API_KEY` in the host's secret manager; never put it in the Android APK or source control.
- Restrict request size and rate at the reverse proxy.
- Do not log uploaded image bytes; frames may contain sensitive personal information.
- Keep local YOLO obstacle alerts independent of this API. Network inference is supplementary and can be delayed or unavailable.

## Accuracy and safety

Depth Anything V2 metric models output estimated metric depth, but their training domains and monocular ambiguity limit reliability in arbitrary scenes. Test with tape-measured distances across the actual phone, camera, lighting, indoor/outdoor scenes and object classes. Report measured MAE/RMSE before relying on any spoken distance. This API must not be the only obstacle-safety mechanism.
