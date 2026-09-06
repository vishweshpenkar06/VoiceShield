import torch
import numpy as np
from typing import Optional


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
        """Return True if speech is detected in the audio chunk."""
        self.load()
        if len(audio) == 0:
            return False
        # Convert to float32 tensor
        tensor = torch.from_numpy(audio).float()
        if tensor.dim() == 1:
            tensor = tensor.unsqueeze(0)
        # Silero VAD expects 16kHz
        self.model.reset_states()
        score = self.model(tensor, sample_rate).item()
        return score > 0.5


_vad_instance: Optional[SileroVAD] = None


def get_vad() -> SileroVAD:
    global _vad_instance
    if _vad_instance is None:
        _vad_instance = SileroVAD()
    return _vad_instance
