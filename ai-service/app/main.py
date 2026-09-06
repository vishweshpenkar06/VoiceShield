import base64
import hashlib
import time

from fastapi import FastAPI, HTTPException
from fastapi.responses import JSONResponse

from .schemas import AnalyzeRequest, AnalyzeResponse, ProsodyFeatures

app = FastAPI(title="VoiceShield AI Service", version="0.1.0")

MODEL_VERSION = "placeholder-v0.1"


@app.get("/health")
async def health():
    return {"status": "ok", "model_version": MODEL_VERSION}


@app.post("/analyze", response_model=AnalyzeResponse)
async def analyze(req: AnalyzeRequest):
    if not req.audio_base64:
        raise HTTPException(status_code=400, detail="audio_base64 is required")

    try:
        audio_bytes = base64.b64decode(req.audio_base64)
    except Exception:
        raise HTTPException(status_code=400, detail="Invalid base64 audio data")

    # Placeholder: deterministic fake scores derived from audio hash
    h = int(hashlib.sha256(audio_bytes).hexdigest()[:8], 16)
    synthetic_prob = (h % 100) / 100.0
    replay_prob = ((h >> 8) % 100) / 100.0

    # Placeholder: if enrolled embedding provided, fake a similarity score
    speaker_sim = 0.5
    if req.enrolled_embedding and len(req.enrolled_embedding) == 192:
        speaker_sim = 0.3 + (h % 70) / 100.0

    prosody = ProsodyFeatures(
        f0_mean=120.0 + (h % 80),
        f0_std=15.0 + (h % 20),
        speaking_rate=3.5 + (h % 30) / 10.0,
        pause_ratio=0.15 + (h % 20) / 100.0,
        jitter=0.02 + (h % 10) / 1000.0,
        shimmer=0.05 + (h % 15) / 1000.0,
    )

    confidence = max(0.6, min(0.99, 1.0 - abs(synthetic_prob - 0.5) * 0.5))

    return AnalyzeResponse(
        synthetic_probability=round(synthetic_prob, 4),
        speaker_similarity=round(speaker_sim, 4),
        replay_probability=round(replay_prob, 4),
        prosody_features=prosody,
        confidence=round(confidence, 4),
        model_version=MODEL_VERSION,
        is_silence=False,
    )
