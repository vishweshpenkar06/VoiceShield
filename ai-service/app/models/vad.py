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
        """Return True if speech is detected in the audio chunk.

        Silero VAD requires at least 512 samples (~32ms at 16kHz).
        Short audio is padded with zeros before analysis.
        """
        self.load()
        if len(audio) == 0:
            return False

        # Pad to minimum length if needed (512 samples for 16kHz)
        min_samples = 512
        if len(audio) < min_samples:
            audio = np.pad(audio, (0, min_samples - len(audio)), mode="constant")

        tensor = torch.from_numpy(audio).float()
        if tensor.dim() == 1:
            tensor = tensor.unsqueeze(0)

        self.model.reset_states()
        try:
            score = self.model(tensor, sample_rate).item()
            return score > 0.5
        except Exception:
            # If VAD fails on unusual input, assume speech
            return True


_vad_instance: Optional[SileroVAD] = None


def get_vad() -> SileroVAD:
    global _vad_instance
    if _vad_instance is None:
        _vad_instance = SileroVAD()
    return _vad_instance
