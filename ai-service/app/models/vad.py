import torch
import numpy as np
from typing import Optional

# Silero VAD requires exactly 512 samples for 16kHz audio.
SILERO_CHUNK_SIZE = 512


class SileroVAD:
    """Voice Activity Detection using Silero VAD via torch.hub."""

    def __init__(self):
        self.model = None
        self._loaded = False

    def load(self):
        if self._loaded:
            return
        self.model, _ = torch.hub.load(
            repo_or_dir="snakers4/silero-vad",
            model="silero_vad",
            force_reload=False,
            trust_repo=True,
        )
        self._loaded = True

    def is_speech(self, audio: np.ndarray, sample_rate: int = 16000) -> bool:
        """Return True if speech is detected in the audio chunk.

        Silero VAD requires exactly 512 samples at 16kHz.
        Longer audio is chunked and speech is detected if ANY chunk
        has a speech probability > threshold.
        """
        self.load()
        if len(audio) == 0:
            return False

        # Pad to at least one chunk if needed
        if len(audio) < SILERO_CHUNK_SIZE:
            audio = np.pad(audio, (0, SILERO_CHUNK_SIZE - len(audio)))

        tensor = torch.from_numpy(audio).float()
        if tensor.dim() == 1:
            tensor = tensor.unsqueeze(0)

        self.model.reset_states()

        # Process in 512-sample windows
        num_chunks = tensor.shape[1] // SILERO_CHUNK_SIZE
        for i in range(num_chunks):
            start = i * SILERO_CHUNK_SIZE
            chunk = tensor[:, start : start + SILERO_CHUNK_SIZE]
            try:
                score = self.model(chunk, sample_rate).item()
                if score > 0.5:
                    return True
            except Exception:
                # If a chunk fails, try the next one
                continue

        # If no chunk passed the threshold, treat as silence
        return False


_vad_instance: Optional[SileroVAD] = None


def get_vad() -> SileroVAD:
    global _vad_instance
    if _vad_instance is None:
        _vad_instance = SileroVAD()
    return _vad_instance
