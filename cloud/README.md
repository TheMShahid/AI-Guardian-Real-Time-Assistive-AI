# AI Guardian Cloud Perception API

This is the first cloud-service implementation for AI Guardian. It keeps heavy vision models off the Realme phone.

## Services

- `POST /v1/depth/estimate`: Depth Anything V2 Metric Small; separate Hypersim indoor and Virtual KITTI outdoor checkpoints. Accepts the multipart fields already used by Android: `image`, normalized `left/top/right/bottom`, and `scene_type`.
- `POST /v1/scene/analyze`: OpenAI vision-capable model describes scene hazards and relative directions. It is explicitly instructed not to invent metric distances.
- `POST /v1/guidance`: language model converts a perception report into concise spoken guidance. It must not invent distance or clear-path claims.
- `GET /health`: basic service status.

## Distance semantics and safety

Depth Anything V2 Metric is a monocular learned estimator, not a physical range sensor. Its output is an estimate in metres and is not guaranteed to be exact for every camera, scene, object, lighting condition, or domain. Indoor and outdoor checkpoints are trained on different synthetic datasets and have different supported ranges (20m and 80m).

The API takes the median depth within the inner 60% of the detected object box. `p10_m` and `p90_m` are spatial percentiles of depth pixels in that region, not statistically calibrated confidence intervals. The `confidence` label is a region-consistency heuristic, not a validated probability. Do not present this as exact or safety-certified ranging. Validate against measured distances on the target Realme RMX3834 before enabling spoken metres/steps.

## Run locally

The Docker image downloads both official Small metric checkpoints and is intended for a CUDA-capable cloud host.

```bash
cp .env.example .env
# Set GUARDIAN_API_KEY and OPENAI_API_KEY in .env
docker build -t ai-guardian-cloud .
docker run --gpus all --env-file .env -p 8000:8000 ai-guardian-cloud
```

For a CPU host set `DEPTH_DEVICE=cpu`; inference will be slower. Do not expose the service without HTTPS, authentication, request limits, and a production deployment policy.

## Android integration status

The existing Android `MetricDepthClient` already posts to `/v1/depth/estimate` and expects this response contract. Configure `DEPTH_API_URL`, `DEPTH_API_KEY`, and `DEPTH_API_SCENE_TYPE` (currently named `DEPTH_SCENE_TYPE` in Gradle) only after the cloud service is deployed behind HTTPS. A static bearer key compiled into an APK can be extracted; replace this temporary shared-secret scheme with per-install/user short-lived tokens before public release.

The scene and guidance endpoints are cloud-side groundwork. Android streaming/cadence, privacy consent, API token issuance, and voice integration are separate follow-up work and are not claimed as complete here.

## Model references

- Official implementation and metric checkpoints: https://github.com/DepthAnything/Depth-Anything-V2/tree/main/metric_depth
- Indoor metric checkpoint: https://huggingface.co/depth-anything/Depth-Anything-V2-Metric-Hypersim-Small
- Outdoor metric checkpoint: https://huggingface.co/depth-anything/Depth-Anything-V2-Metric-VKITTI-Small
