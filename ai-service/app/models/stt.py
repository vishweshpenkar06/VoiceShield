import logging
import numpy as np
from typing import Optional

logger = logging.getLogger("voiceshield.ai.stt")

_translator = None
_model_loaded = False


class TranscriptionResult:
    def __init__(self, text: str, language: str, confidence: float, segments: list[dict]):
        self.text = text
        self.language = language
        self.confidence = confidence
        self.segments = segments


def get_translator():
    global _translator, _model_loaded
    if _translator is None and not _model_loaded:
        try:
            from faster_whisper import WhisperModel
            logger.info("Loading faster-whisper model (base)...")
            _translator = WhisperModel("base", device="cpu", compute_type="int8")
            _model_loaded = True
            logger.info("faster-whisper model loaded successfully")
        except Exception as e:
            logger.warning("Failed to load faster-whisper: %s", e)
            _model_loaded = True
            _translator = None
    return _translator


def is_model_available() -> bool:
    return get_translator() is not None


def transcribe(audio: np.ndarray, sample_rate: int = 16000) -> TranscriptionResult:
    """Transcribe audio using faster-whisper.

    Returns TranscriptionResult with text, language, confidence, and segments.
    Falls back to empty result if model unavailable.
    """
    model = get_translator()

    if model is None:
        logger.warning("Whisper model unavailable, returning empty transcription")
        return TranscriptionResult(
            text="",
            language="en",
            confidence=0.0,
            segments=[]
        )

    try:
        # Ensure float32 mono
        if audio.ndim > 1:
            audio = audio.mean(axis=0)
        audio = audio.astype(np.float32)

        # Normalize if needed
        if np.max(np.abs(audio)) > 1.0:
            audio = audio / 32768.0

        segments_gen, info = model.transcribe(
            audio,
            beam_size=3,
            language=None,
            vad_filter=True,
        )

        segments = []
        full_text_parts = []
        total_confidence = 0.0
        segment_count = 0

        for seg in segments_gen:
            segments.append({
                "start": round(seg.start, 3),
                "end": round(seg.end, 3),
                "text": seg.text.strip(),
                "avg_logprob": round(seg.avg_logprob, 4),
                "no_speech_prob": round(seg.no_speech_prob, 4),
            })
            full_text_parts.append(seg.text.strip())
            # avg_logprob is log-probability; convert to confidence
            confidence = min(1.0, max(0.0, np.exp(seg.avg_logprob)))
            total_confidence += confidence
            segment_count += 1

        full_text = " ".join(full_text_parts)
        avg_confidence = total_confidence / segment_count if segment_count > 0 else 0.0

        return TranscriptionResult(
            text=full_text,
            language=info.language if info else "en",
            confidence=round(avg_confidence, 4),
            segments=segments,
        )
    except Exception as e:
        logger.error("Transcription failed: %s", e)
        return TranscriptionResult(
            text="",
            language="en",
            confidence=0.0,
            segments=[]
        )
