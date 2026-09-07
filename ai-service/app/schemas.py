from pydantic import BaseModel, Field
from typing import Optional


class AnalyzeRequest(BaseModel):
    audio_base64: str = Field(..., description="Base64-encoded audio chunk (PCM 16kHz mono)")
    enrolled_embedding: list[float] | None = Field(
        None, description="192-dim ECAPA-TDNN embedding of the enrolled voice profile"
    )
    session_id: str = Field(..., description="Call session identifier")


class ProsodyFeatures(BaseModel):
    f0_mean: float = Field(..., description="Mean fundamental frequency (Hz)")
    f0_std: float = Field(..., description="Standard deviation of F0")
    speaking_rate: float = Field(..., description="Syllables per second")
    pause_ratio: float = Field(..., description="Fraction of time in pauses")
    jitter: float = Field(..., description="Cycle-to-cycle F0 perturbation")
    shimmer: float = Field(..., description="Cycle-to-cycle amplitude perturbation")


class AnalyzeResponse(BaseModel):
    synthetic_probability: float = Field(
        ..., ge=0.0, le=1.0, description="Probability that the audio is synthetic/cloned"
    )
    speaker_similarity: Optional[float] = Field(
        None, description="Cosine similarity to enrolled embedding (null if model unavailable)"
    )
    replay_probability: float = Field(
        ..., ge=0.0, le=1.0, description="Probability that the audio is a replay attack"
    )
    prosody_features: ProsodyFeatures
    confidence: float = Field(
        ..., ge=0.0, le=1.0, description="Overall confidence in the analysis"
    )
    model_version: str = Field(..., description="Version tag of the models used")
    is_silence: bool = Field(False, description="True if VAD detected no speech")
    degraded: bool = Field(False, description="True if any model is running in fallback/placeholder mode")


class EmbedRequest(BaseModel):
    audio_base64: str = Field(..., description="Base64-encoded enrollment audio clip (10-20s, PCM 16kHz mono)")


class EmbedResponse(BaseModel):
    embedding: list[float] = Field(..., description="192-dim ECAPA-TDNN speaker embedding")
    confidence: float = Field(..., ge=0.0, le=1.0, description="Confidence in the embedding quality")
    degraded: bool = Field(False, description="True if the embedding was produced by a fallback model")


class TranscribeRequest(BaseModel):
    audio_base64: str = Field(..., description="Base64-encoded audio chunk (PCM 16kHz mono or WAV)")
    session_id: str = Field(..., description="Call session identifier")
    chunk_seq: int = Field(0, description="Sequence number of this audio chunk")


class TranscribeSegment(BaseModel):
    start: float = Field(..., description="Segment start time in seconds")
    end: float = Field(..., description="Segment end time in seconds")
    text: str = Field(..., description="Transcribed text for this segment")
    avg_logprob: float = Field(0.0, description="Average log probability")
    no_speech_prob: float = Field(0.0, description="No-speech probability")


class TranscribeResponse(BaseModel):
    text: str = Field("", description="Full transcribed text")
    language: str = Field("en", description="Detected language")
    confidence: float = Field(0.0, ge=0.0, le=1.0, description="Transcription confidence")
    segments: list[TranscribeSegment] = Field(default_factory=list, description="Individual segments")
    degraded: bool = Field(False, description="True if STT model unavailable")
