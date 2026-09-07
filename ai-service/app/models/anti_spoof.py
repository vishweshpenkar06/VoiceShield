import os
import logging
import torch
import torch.nn as nn
import numpy as np
from typing import Optional

logger = logging.getLogger("voiceshield.ai.anti_spoof")


class RawNet2Classifier(nn.Module):
    """Simplified RawNet2-style classifier for anti-spoofing.

    Architecture: 1D convolutions over raw waveform → global average pooling → FC → sigmoid.
    When a pretrained checkpoint is available, it is loaded; otherwise random weights
    are used (placeholder behavior until checkpoint is downloaded at Docker build time).
    """

    def __init__(self, num_classes: int = 1):
        super().__init__()
        self.conv1 = nn.Conv1d(1, 64, kernel_size=7, stride=2, padding=3)
        self.bn1 = nn.BatchNorm1d(64)
        self.conv2 = nn.Conv1d(64, 128, kernel_size=5, stride=2, padding=2)
        self.bn2 = nn.BatchNorm1d(128)
        self.conv3 = nn.Conv1d(128, 256, kernel_size=3, stride=2, padding=1)
        self.bn3 = nn.BatchNorm1d(256)
        self.conv4 = nn.Conv1d(256, 512, kernel_size=3, stride=2, padding=1)
        self.bn4 = nn.BatchNorm1d(512)
        self.pool = nn.AdaptiveAvgPool1d(1)
        self.fc = nn.Linear(512, num_classes)
        self.sigmoid = nn.Sigmoid()

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        x = torch.relu(self.bn1(self.conv1(x)))
        x = torch.relu(self.bn2(self.conv2(x)))
        x = torch.relu(self.bn3(self.conv3(x)))
        x = torch.relu(self.bn4(self.conv4(x)))
        x = self.pool(x).squeeze(-1)
        x = self.sigmoid(self.fc(x))
        return x


class AntiSpoofModel:
    """Wrapper for RawNet2 anti-spoof inference."""

    def __init__(self):
        self.model: Optional[RawNet2Classifier] = None
        self._loaded = False
        self.degraded = False
        self.model_version = "rawnet2-v1.0"

    def load(self, checkpoint_dir: str = "/app/checkpoints"):
        if self._loaded:
            return
        self.model = RawNet2Classifier(num_classes=1)
        ckpt_path = os.path.join(checkpoint_dir, "rawnet2_asvspoof2019.pt")
        if os.path.exists(ckpt_path):
            try:
                state_dict = torch.load(ckpt_path, map_location="cpu", weights_only=True)
                self.model.load_state_dict(state_dict)
                self.degraded = False
                logger.info("RawNet2 anti-spoof model loaded from checkpoint")
            except Exception as e:
                self.degraded = True
                logger.warning("Failed to load RawNet2 checkpoint, using random weights: %s", e)
        else:
            self.degraded = True
            logger.warning("RawNet2 checkpoint not found at %s, using random weights", ckpt_path)
        self.model.eval()
        self._loaded = True

    def is_model_available(self) -> bool:
        """Return True if a real checkpoint was loaded (not random weights)."""
        self.load()
        return not self.degraded

    def predict(self, audio: np.ndarray) -> tuple[float, float]:
        """Return (synthetic_probability, confidence) for a 1-D float32 audio array."""
        self.load()
        tensor = torch.from_numpy(audio).float().unsqueeze(0).unsqueeze(0)  # (1, 1, N)
        with torch.no_grad():
            prob = self.model(tensor).item()
        confidence = 1.0 - abs(prob - 0.5) * 2  # higher confidence when far from 0.5
        return float(prob), float(max(0.6, min(0.99, confidence)))

    @property
    def pa_sub_score(self) -> float:
        """Placeholder for physical-access sub-score from ASVspoof-trained models."""
        return 0.3


_anti_spoof_instance: Optional[AntiSpoofModel] = None


def get_anti_spoof() -> AntiSpoofModel:
    global _anti_spoof_instance
    if _anti_spoof_instance is None:
        _anti_spoof_instance = AntiSpoofModel()
    return _anti_spoof_instance
