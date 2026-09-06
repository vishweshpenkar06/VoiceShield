import logging

from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware

from .schemas import AnalyzeRequest, AnalyzeResponse, ProsodyFeatures
from .pipeline import analyze_chunk

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger("voiceshield.ai")

app = FastAPI(title="VoiceShield AI Service", version="0.1.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.get("/health")
async def health():
    return {"status": "ok", "model_version": "rawnet2-v1.0"}


@app.post("/analyze", response_model=AnalyzeResponse)
async def analyze(req: AnalyzeRequest):
    if not req.audio_base64:
        raise HTTPException(status_code=400, detail="audio_base64 is required")

    try:
        result = analyze_chunk(
            audio_b64=req.audio_base64,
            enrolled_embedding=req.enrolled_embedding,
        )
    except Exception as e:
        logger.exception("Analysis failed for session %s", req.session_id)
        raise HTTPException(status_code=500, detail=f"Analysis failed: {str(e)}")

    return AnalyzeResponse(
        synthetic_probability=result["synthetic_probability"],
        speaker_similarity=result["speaker_similarity"],
        replay_probability=result["replay_probability"],
        prosody_features=ProsodyFeatures(**result["prosody_features"]),
        confidence=result["confidence"],
        model_version=result["model_version"],
        is_silence=result["is_silence"],
    )
