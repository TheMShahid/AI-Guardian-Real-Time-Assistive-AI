import base64
import io
import os
import threading
import time
from functools import lru_cache
from pathlib import Path
from typing import Literal

import cv2
import numpy as np
import torch
from fastapi import FastAPI, File, Form, Header, HTTPException, UploadFile
from openai import AsyncOpenAI
from PIL import Image
from pydantic import BaseModel, Field

DEPTH_ROOT = Path(os.getenv("DEPTH_ANYTHING_ROOT", "/opt/Depth-Anything-V2/metric_depth"))
DEVICE = os.getenv("DEPTH_DEVICE", "cuda" if torch.cuda.is_available() else "cpu")
API_KEY = os.getenv("GUARDIAN_API_KEY", "")
OPENAI_API_KEY = os.getenv("OPENAI_API_KEY", "")
VISION_MODEL = os.getenv("OPENAI_VISION_MODEL", "gpt-4.1-mini")
TEXT_MODEL = os.getenv("OPENAI_TEXT_MODEL", "gpt-4.1-mini")
MAX_IMAGE_BYTES = 8 * 1024 * 1024

app = FastAPI(title="AI Guardian Cloud Perception", version="0.1.0")
_model_lock = threading.Lock()
_models: dict[str, torch.nn.Module] = {}
_openai = AsyncOpenAI(api_key=OPENAI_API_KEY) if OPENAI_API_KEY else None


class SceneRequest(BaseModel):
    language: str = Field(default="Urdu (Pakistan)", max_length=40)


class GuidanceRequest(BaseModel):
    scene_summary: str = Field(min_length=1, max_length=4000)
    language: str = Field(default="Urdu (Pakistan)", max_length=40)


class GuidanceResponse(BaseModel):
    guidance: str


def require_auth(authorization: str | None) -> None:
    if not API_KEY:
        raise HTTPException(status_code=503, detail="Cloud API is not configured")
    if authorization != f"Bearer {API_KEY}":
        raise HTTPException(status_code=401, detail="Invalid API credentials")


async def read_image(upload: UploadFile) -> bytes:
    data = await upload.read(MAX_IMAGE_BYTES + 1)
    if not data or len(data) > MAX_IMAGE_BYTES:
        raise HTTPException(status_code=413, detail="Image must be between 1 byte and 8 MB")
    try:
        with Image.open(io.BytesIO(data)) as image:
            image.verify()
    except Exception as exc:
        raise HTTPException(status_code=400, detail="Invalid image file") from exc
    return data


@lru_cache(maxsize=2)
def load_depth_model(scene_type: Literal["indoor", "outdoor"]):
    import sys

    sys.path.insert(0, str(DEPTH_ROOT))
    from depth_anything_v2.dpt import DepthAnythingV2

    encoder = "vits"
    configs = {
        "vits": {
            "encoder": "vits",
            "features": 64,
            "out_channels": [48, 96, 192, 384],
        }
    }
    dataset = "hypersim" if scene_type == "indoor" else "vkitti"
    max_depth = 20 if scene_type == "indoor" else 80
    checkpoint = DEPTH_ROOT / "checkpoints" / f"depth_anything_v2_metric_{dataset}_{encoder}.pth"
    if not checkpoint.is_file():
        raise RuntimeError(f"Missing metric-depth checkpoint: {checkpoint.name}")

    model = DepthAnythingV2(**{**configs[encoder], "max_depth": max_depth})
    state = torch.load(checkpoint, map_location="cpu", weights_only=True)
    model.load_state_dict(state)
    model = model.to(DEVICE).eval()
    return model


def estimate_depth(image_bytes: bytes, scene_type: str, box: tuple[float, float, float, float]):
    encoded = np.frombuffer(image_bytes, dtype=np.uint8)
    image = cv2.imdecode(encoded, cv2.IMREAD_COLOR)
    if image is None:
        raise ValueError("Could not decode image")
    height, width = image.shape[:2]
    left, top, right, bottom = box
    x1, y1 = int(left * width), int(top * height)
    x2, y2 = int(right * width), int(bottom * height)
    if x2 <= x1 or y2 <= y1:
        raise ValueError("Invalid normalized bounding box")

    started = time.perf_counter()
    with _model_lock:
        model = load_depth_model(scene_type)
        depth_map = model.infer_image(image)

    # Ignore the outer 20% of the detector box to reduce boundary/background mixing.
    inset_x = max(0, int((x2 - x1) * 0.20))
    inset_y = max(0, int((y2 - y1) * 0.20))
    roi = depth_map[y1 + inset_y:y2 - inset_y, x1 + inset_x:x2 - inset_x]
    values = np.asarray(roi, dtype=np.float32).reshape(-1)
    values = values[np.isfinite(values) & (values > 0.05)]
    if values.size < 16:
        raise ValueError("Not enough valid depth pixels inside the object region")

    # Spatial percentiles describe depth variation within this object's image region.
    # They are NOT calibrated statistical confidence intervals.
    p10, median, p90 = np.percentile(values, [10, 50, 90]).astype(float)
    spread = (p90 - p10) / max(median, 0.1)
    confidence = "higher" if spread <= 0.30 and values.size >= 100 else (
        "moderate" if spread <= 0.60 else "low"
    )
    max_depth = 20.0 if scene_type == "indoor" else 80.0
    if not (0.1 <= p10 <= median <= p90 <= max_depth):
        raise ValueError("Depth estimate outside the supported model range")

    return {
        "distance_m": round(float(median), 3),
        "p10_m": round(float(p10), 3),
        "p90_m": round(float(p90), 3),
        "confidence": confidence,
        "scene_type": scene_type,
        "latency_ms": int((time.perf_counter() - started) * 1000),
    }


@app.get("/health")
def health():
    return {
        "status": "ok",
        "depth_model": "Depth Anything V2 Metric Small",
        "device": DEVICE,
        "vision_enabled": _openai is not None,
    }


@app.post("/v1/depth/estimate")
async def depth_estimate(
    image: UploadFile = File(...),
    left: float = Form(..., ge=0, le=1),
    top: float = Form(..., ge=0, le=1),
    right: float = Form(..., gt=0, le=1),
    bottom: float = Form(..., gt=0, le=1),
    scene_type: Literal["indoor", "outdoor"] = Form(...),
    authorization: str | None = Header(default=None),
):
    require_auth(authorization)
    if right <= left or bottom <= top:
        raise HTTPException(status_code=400, detail="Bounding box coordinates are invalid")
    image_bytes = await read_image(image)
    try:
        return await __import__("asyncio").to_thread(
            estimate_depth, image_bytes, scene_type, (left, top, right, bottom)
        )
    except Exception as exc:
        raise HTTPException(status_code=503, detail=f"Metric depth inference failed: {exc}") from exc


@app.post("/v1/scene/analyze")
async def scene_analyze(
    image: UploadFile = File(...),
    language: str = Form("Urdu (Pakistan)"),
    authorization: str | None = Header(default=None),
):
    require_auth(authorization)
    if _openai is None:
        raise HTTPException(status_code=503, detail="Vision model is not configured")
    image_bytes = await read_image(image)
    image_url = "data:image/jpeg;base64," + base64.b64encode(image_bytes).decode("ascii")
    response = await _openai.responses.create(
        model=VISION_MODEL,
        input=[{
            "role": "user",
            "content": [
                {
                    "type": "input_text",
                    "text": (
                        "Describe only visually supported facts for a blind pedestrian. "
                        "Identify nearby obstacles, their relative direction, walkable space, "
                        "text/signs if legible, and immediate hazards. Do not estimate distance "
                        "in metres or invent depth. Be concise and answer in " + language + "."
                    ),
                },
                {"type": "input_image", "image_url": image_url, "detail": "high"},
            ],
        }],
    )
    return {"description": response.output_text, "model": VISION_MODEL}


@app.post("/v1/guidance", response_model=GuidanceResponse)
async def generate_guidance(
    request: GuidanceRequest,
    authorization: str | None = Header(default=None),
):
    require_auth(authorization)
    if _openai is None:
        raise HTTPException(status_code=503, detail="Language model is not configured")
    response = await _openai.responses.create(
        model=TEXT_MODEL,
        input=(
            "Convert this perception report into one short, cautious spoken instruction "
            "for a blind pedestrian. Never invent distances, directions, or clear paths. "
            "If information is uncertain, say so. Reply in " + request.language + ".\n\n"
            + request.scene_summary
        ),
    )
    return GuidanceResponse(guidance=response.output_text)
