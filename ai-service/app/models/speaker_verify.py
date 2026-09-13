import os
import logging
import numpy as np
from typing import Optional

logger = logging.getLogger("voiceshield.ai.speaker_verify")


class ModelUnavailableError(Exception):
    """Raised when the speaker verification model is not loaded."""
    pass


class SpeakerVerifier:
    """Speaker verification using SpeechBrain ECAPA-TDNN embeddings.

    Uses the pretrained 'speechbrain/spkrec-ecapa-voxceleb' model which produces
    192-dimensional speaker embeddings. Cosine similarity is computed between the
    input embedding and an enrolled reference embedding.
    """

    def __init__(self):
        self.model = None
        self._loaded = False
        self.degraded = False
        self.model_version = "ecapa-voxceleb-v1"
        self.embedding_dim = 192

    def load(self):
        if self._loaded:
            return
        try:
            from speechbrain.pretrained import EncoderClassifier

            self.model = EncoderClassifier.from_hparams(
                source="speechbrain/spkrec-ecapa-voxceleb",
                savedir="/app/checkpoints/ecapa-voxceleb",
                run_opts={"device": "cpu"},
            )
            self._loaded = True
            self.degraded = False
            logger.info(
                "checkpoint loaded: ECAPA-TDNN from speechbrain/spkrec-ecapa-voxceleb (192-dim embeddings)"
            )
        except Exception as e:
            self._loaded = True
            self.degraded = True
            logger.warning(
                "ECAPA-TDNN model unavailable, speaker verification will be degraded: %s", e
            )

    def is_model_available(self) -> bool:
        """Return True if the real model is loaded and ready for inference."""
        self.load()
        return self.model is not None

    def extract_embedding(self, audio: np.ndarray, sample_rate: int = 16000) -> np.ndarray:
        """Extract a 192-dim speaker embedding from audio.

        Raises ModelUnavailableError if the real model is not loaded.
        """
        self.load()
        if self.model is None:
            raise ModelUnavailableError(
                "ECAPA-TDNN model not available. Cannot extract real speaker embedding."
            )
        import torch

        tensor = torch.from_numpy(audio).float().unsqueeze(0)
        embedding = self.model.encode_batch(tensor).squeeze().numpy()
        # Normalize to unit vector
        norm = np.linalg.norm(embedding)
        if norm > 0:
            embedding = embedding / norm
        return embedding[: self.embedding_dim]

    def compute_similarity(self, audio: np.ndarray, enrolled_embedding: Optional[list[float]]) -> Optional[float]:
        """Compute cosine similarity between audio and enrolled embedding.

        Returns a value between 0 (no match) and 1 (exact match).
        Returns None if the model is not available or no enrolled embedding is provided.
        """
        if enrolled_embedding is None or len(enrolled_embedding) != self.embedding_dim:
            return None
        if not self.is_model_available():
            return None
        input_emb = self.extract_embedding(audio)
        enrolled = np.array(enrolled_embedding, dtype=np.float32)
        enrolled = enrolled / (np.linalg.norm(enrolled) + 1e-8)
        similarity = float(np.dot(input_emb, enrolled))
        return max(0.0, min(1.0, (similarity + 1.0) / 2.0))  # map [-1,1] to [0,1]


_speaker_instance: Optional[SpeakerVerifier] = None


def get_speaker_verifier() -> SpeakerVerifier:
    global _speaker_instance
    if _speaker_instance is None:
        _speaker_instance = SpeakerVerifier()
    return _speaker_instance
