import logging

from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware

from .schemas import AnalyzeRequest, AnalyzeResponse, EmbedRequest, EmbedResponse, ProsodyFeatures
from .schemas import TranscribeRequest, TranscribeResponse, TranscribeSegment
from .pipeline import analyze_chunk, extract_embedding
from .models.speaker_verify import get_speaker_verifier, ModelUnavailableError
from .models.anti_spoof import get_anti_spoof
from .models import stt

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger("voiceshield.ai")

app = FastAPI(title="VoiceShield AI Service", version="0.2.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.get("/health")
async def health():
    """Dynamic health check that reports actual model loading state."""
    speaker = get_speaker_verifier()
    anti_spoof = get_anti_spoof()

    # Force load attempt on first health check
    speaker.load()
    anti_spoof.load()

    speaker_ok = speaker.is_model_available()
    anti_spoof_ok = anti_spoof.is_model_available()

    overall_status = "ok" if (speaker_ok and anti_spoof_ok) else "degraded"

    return {
        "status": overall_status,
        "models": {
            "anti_spoof": anti_spoof_ok,
            "speaker_verify": speaker_ok,
        },
        "model_version": anti_spoof.model_version,
    }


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
        degraded=result["degraded"],
    )


@app.post("/embed", response_model=EmbedResponse)
async def embed(req: EmbedRequest):
    """Extract a speaker embedding from an enrollment audio clip."""
    if not req.audio_base64:
        raise HTTPException(status_code=400, detail="audio_base64 is required")

    try:
        result = extract_embedding(audio_b64=req.audio_base64)
    except ModelUnavailableError as e:
        logger.error("Embedding extraction failed: model unavailable")
        raise HTTPException(
            status_code=503,
            detail={
                "error": {
                    "code": "MODEL_UNAVAILABLE",
                    "message": str(e),
                }
            },
        )
    except Exception as e:
        logger.exception("Embedding extraction failed")
        raise HTTPException(status_code=500, detail=f"Embedding failed: {str(e)}")

    return EmbedResponse(
        embedding=result["embedding"],
        confidence=result["confidence"],
        degraded=result["degraded"],
    )


@app.post("/transcribe", response_model=TranscribeResponse)
async def transcribe(req: TranscribeRequest):
    """Transcribe an audio chunk using faster-whisper STT."""
    if not req.audio_base64:
        raise HTTPException(status_code=400, detail="audio_base64 is required")

    try:
        from .pipeline import decode_audio_b64
        audio = decode_audio_b64(req.audio_base64)
        result = stt.transcribe(audio)
    except Exception as e:
        logger.exception("Transcription failed for session %s", req.session_id)
        raise HTTPException(status_code=500, detail=f"Transcription failed: {str(e)}")

    degraded = not stt.is_model_available()

    return TranscribeResponse(
        text=result.text,
        language=result.language,
        confidence=result.confidence,
        segments=[TranscribeSegment(**s) for s in result.segments],
        degraded=degraded,
    )
