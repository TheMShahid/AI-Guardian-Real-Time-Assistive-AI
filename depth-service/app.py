import io
import os
import secrets
import time
from functools import lru_cache
from typing import Literal

import numpy as np
import torch
from fastapi import FastAPI, File, Form, Header, HTTPException, UploadFile
from fastapi.responses import JSONResponse
from PIL import Image, UnidentifiedImageError
from starlette.concurrency import run_in_threadpool
from transformers import AutoImageProcessor, AutoModelForDepthEstimation

app = FastAPI(
    title="AI Guardian Metric Depth API",
    version="0.1.0",
    description="Object-region metric depth estimates using Depth Anything V2 metric checkpoints.",
)

MODEL_IDS = {
    "indoor": "depth-anything/Depth-Anything-V2-Metric-Indoor-Small-hf",
    "outdoor": "depth-anything/Depth-Anything-V2-Metric-Outdoor-Small-hf",
}
MAX_IMAGE_BYTES = 8 * 1024 * 1024
MAX_IMAGE_SIDE = 1280


@lru_cache(maxsize=2)
def load_model(scene_type: str):
    model_id = MODEL_IDS[scene_type]
    processor = AutoImageProcessor.from_pretrained(model_id)
    model = AutoModelForDepthEstimation.from_pretrained(model_id)
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    model.to(device).eval()
    return processor, model, device


def authorize(authorization: str | None) -> None:
    expected = os.getenv("DEPTH_API_KEY", "").strip()
    if not expected:
        if os.getenv("ALLOW_UNAUTHENTICATED", "false").lower() == "true":
            return
        raise HTTPException(status_code=503, detail="DEPTH_API_KEY is not configured")
    supplied = (authorization or "").removeprefix("Bearer ").strip()
    if not supplied or not secrets.compare_digest(supplied, expected):
        raise HTTPException(status_code=401, detail="Invalid API key")


def predict_depth(source: Image.Image, scene_type: str) -> np.ndarray:
    processor, model, device = load_model(scene_type)
    inputs = processor(images=source, return_tensors="pt")
    inputs = {key: value.to(device) for key, value in inputs.items()}
    with torch.inference_mode():
        outputs = model(**inputs)
        predicted = torch.nn.functional.interpolate(
            outputs.predicted_depth.unsqueeze(1),
            size=(source.height, source.width),
            mode="bicubic",
            align_corners=False,
        ).squeeze().float().cpu().numpy()
    return predicted


@app.get("/health")
def health():
    return {"status": "ok", "service": "ai-guardian-metric-depth"}


@app.post("/v1/depth/estimate")
async def estimate_depth(
    image: UploadFile = File(...),
    left: float = Form(...),
    top: float = Form(...),
    right: float = Form(...),
    bottom: float = Form(...),
    scene_type: Literal["indoor", "outdoor"] = Form("indoor"),
    authorization: str | None = Header(default=None),
):
    authorize(authorization)
    started = time.perf_counter()

    if not image.content_type or not image.content_type.startswith("image/"):
        raise HTTPException(status_code=415, detail="Upload must be an image")
    raw = await image.read()
    if not raw or len(raw) > MAX_IMAGE_BYTES:
        raise HTTPException(status_code=413, detail="Image is empty or exceeds 8 MB")

    if not all(np.isfinite(v) for v in (left, top, right, bottom)):
        raise HTTPException(status_code=422, detail="Bounding box must be finite")
    if not (0 <= left < right <= 1 and 0 <= top < bottom <= 1):
        raise HTTPException(status_code=422, detail="Bounding box coordinates must be normalized to 0..1")

    try:
        source = Image.open(io.BytesIO(raw)).convert("RGB")
    except (UnidentifiedImageError, OSError):
        raise HTTPException(status_code=400, detail="Image could not be decoded")

    original_width, original_height = source.size
    if original_width * original_height > 20_000_000:
        raise HTTPException(status_code=413, detail="Image exceeds the 20 megapixel limit")
    scale = min(1.0, MAX_IMAGE_SIDE / max(original_width, original_height))
    if scale < 1.0:
        source = source.resize(
            (max(1, round(original_width * scale)), max(1, round(original_height * scale))),
            Image.Resampling.LANCZOS,
        )

    try:
        predicted = await run_in_threadpool(predict_depth, source, scene_type)
    except Exception as error:
        raise HTTPException(status_code=503, detail=f"Depth inference failed: {type(error).__name__}")

    height, width = predicted.shape
    x1 = max(0, min(width - 1, int(left * width)))
    y1 = max(0, min(height - 1, int(top * height)))
    x2 = max(x1 + 1, min(width, int(right * width)))
    y2 = max(y1 + 1, min(height, int(bottom * height)))

    # Ignore box borders, which often contain background pixels.
    inset_x = int((x2 - x1) * 0.15)
    inset_y = int((y2 - y1) * 0.15)
    roi = predicted[y1 + inset_y:y2 - inset_y or y2, x1 + inset_x:x2 - inset_x or x2]
    values = roi[np.isfinite(roi) & (roi > 0.05)]
    if values.size < 9:
        raise HTTPException(status_code=422, detail="Insufficient valid depth pixels inside object region")

    p10, median, p90 = (float(v) for v in np.percentile(values, [10, 50, 90]))
    spread = (p90 - p10) / max(median, 1e-6)
    confidence = "higher" if spread <= 0.20 else "moderate" if spread <= 0.45 else "low"

    return JSONResponse({
        "distance_m": round(median, 3),
        "p10_m": round(p10, 3),
        "p90_m": round(p90, 3),
        "confidence": confidence,
        "scene_type": scene_type,
        "model_id": MODEL_IDS[scene_type],
        "latency_ms": round((time.perf_counter() - started) * 1000),
        "warning": "Metric monocular model estimate; not a certified range measurement.",
    })
