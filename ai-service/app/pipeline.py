import base64
import struct
import logging
import numpy as np
from typing import Optional

from .models.vad import get_vad
from .models.anti_spoof import get_anti_spoof
from .models.speaker_verify import get_speaker_verifier, ModelUnavailableError
from .prosody import extract_prosody

logger = logging.getLogger("voiceshield.ai.pipeline")


def decode_audio_b64(audio_b64: str) -> np.ndarray:
    """Decode base64 audio data to a float32 numpy array.

    Supports raw PCM 16-bit mono and WAV format.
    """
    raw = base64.b64decode(audio_b64)

    # Check for WAV header (RIFF)
    if raw[:4] == b"RIFF":
        # Parse WAV: skip 44-byte header (standard PCM)
        if raw[8:12] == b"WAVE" and raw[12:16] == b"fmt ":
            # Find data chunk
            offset = 12
            while offset < len(raw) - 8:
                chunk_id = raw[offset : offset + 4]
                chunk_size = struct.unpack("<I", raw[offset + 4 : offset + 8])[0]
                if chunk_id == b"data":
                    data = raw[offset + 8 : offset + 8 + chunk_size]
                    # Assume 16-bit PCM
                    samples = np.frombuffer(data, dtype=np.int16).astype(np.float32) / 32768.0
                    return samples
                offset += 8 + chunk_size
        # Fallback: skip first 44 bytes
        raw = raw[44:]

    # Try as raw 16-bit PCM
    if len(raw) % 2 == 0:
        samples = np.frombuffer(raw, dtype=np.int16).astype(np.float32) / 32768.0
        if len(samples) > 0:
            return samples

    # Last resort: treat as raw bytes, normalize
    return np.frombuffer(raw, dtype=np.uint8).astype(np.float32) / 255.0


def compute_replay_probability(anti_spoof_prob: float, audio: np.ndarray, sample_rate: int = 16000) -> float:
    """Compute replay attack probability by combining:
    1. The PA sub-score from the anti-spoof model
    2. A spectral-envelope / energy-consistency heuristic
    """
    pa_score = anti_spoof_prob * 0.6  # PA sub-score weighted contribution

    # Spectral heuristic: check energy consistency across the chunk
    try:
        import librosa

        rms = librosa.feature.rms(y=audio, frame_length=2048, hop_length=512)[0]
        energy_std = float(np.std(rms) / (np.mean(rms) + 1e-8))
        # High energy variance suggests live speech; low variance suggests playback
        spectral_score = max(0.0, min(1.0, 1.0 - energy_std))
    except Exception:
        spectral_score = 0.3

    replay_prob = pa_score * 0.6 + spectral_score * 0.4
    return float(max(0.0, min(1.0, replay_prob)))


def analyze_chunk(
    audio_b64: str,
    enrolled_embedding: Optional[list[float]] = None,
) -> dict:
    """Run the full per-chunk analysis pipeline.

    Returns a dict matching the AnalyzeResponse schema.
    """
    audio = decode_audio_b64(audio_b64)
    sample_rate = 16000
    degraded = False

    # 1. VAD
    vad = get_vad()
    is_speech = vad.is_speech(audio, sample_rate)

    if not is_speech:
        return {
            "synthetic_probability": 0.0,
            "speaker_similarity": None,
            "replay_probability": 0.0,
            "prosody_features": {
                "f0_mean": 0.0,
                "f0_std": 0.0,
                "speaking_rate": 0.0,
                "pause_ratio": 1.0,
                "jitter": 0.0,
                "shimmer": 0.0,
            },
            "confidence": 0.3,
            "model_version": "placeholder-v0.1",
            "is_silence": True,
            "degraded": True,
        }

    # 2. Anti-spoof
    anti_spoof = get_anti_spoof()
    try:
        synthetic_prob, confidence = anti_spoof.predict(audio)
    except RuntimeError:
        synthetic_prob, confidence = 0.0, 0.3
        degraded = True
    if anti_spoof.degraded:
        degraded = True

    # 3. Speaker verification
    speaker = get_speaker_verifier()
    try:
        speaker_sim = speaker.compute_similarity(audio, enrolled_embedding)
    except ModelUnavailableError:
        speaker_sim = None
        degraded = True
        logger.warning("Speaker verification unavailable, returning null similarity")
    if speaker.degraded:
        degraded = True

    # 4. Replay heuristic
    replay_prob = compute_replay_probability(synthetic_prob, audio, sample_rate)

    # 5. Prosody features
    prosody = extract_prosody(audio, sample_rate)

    return {
        "synthetic_probability": round(synthetic_prob, 4),
        "speaker_similarity": round(speaker_sim, 4) if speaker_sim is not None else None,
        "replay_probability": round(replay_prob, 4),
        "prosody_features": prosody,
        "confidence": round(confidence, 4),
        "model_version": anti_spoof.model_version,
        "is_silence": False,
        "degraded": degraded,
    }


def extract_embedding(audio_b64: str) -> dict:
    """Extract a speaker embedding from an enrollment audio clip.

    Returns a dict matching the EmbedResponse schema.
    Raises ModelUnavailableError if the speaker model is not loaded.
    """
    audio = decode_audio_b64(audio_b64)
    speaker = get_speaker_verifier()

    if not speaker.is_model_available():
        raise ModelUnavailableError("ECAPA-TDNN model not available for enrollment")

    embedding = speaker.extract_embedding(audio)
    confidence = 0.85  # Placeholder confidence for enrollment

    return {
        "embedding": embedding.tolist(),
        "confidence": confidence,
        "degraded": False,
    }
