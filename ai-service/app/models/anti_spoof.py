"""
AASIST-L anti-spoofing model for VoiceShield.
Architecture from: https://github.com/clovaai/aasist (MIT license)
Checkpoint: SpeechAntiSpoofingBenchmarks/AASIST-L on HuggingFace
EER: 0.83% on ASVspoof 2019 LA eval
"""

import os
import logging
import random
import numpy as np
import torch
import torch.nn as nn
import torch.nn.functional as F
from typing import Optional

logger = logging.getLogger("voiceshield.ai.anti_spoof")

# ---------------------------------------------------------------------------
# AASIST-L architecture (inline from clovaai/aasist, MIT license)
# ---------------------------------------------------------------------------

class GraphAttentionLayer(nn.Module):
    def __init__(self, in_dim, out_dim, temperature=1.0):
        super().__init__()
        self.att_proj = nn.Linear(in_dim, out_dim)
        self.att_weight = nn.Parameter(torch.FloatTensor(out_dim, 1))
        nn.init.xavier_normal_(self.att_weight)
        self.proj_with_att = nn.Linear(in_dim, out_dim)
        self.proj_without_att = nn.Linear(in_dim, out_dim)
        self.bn = nn.BatchNorm1d(out_dim)
        self.input_drop = nn.Dropout(p=0.2)
        self.act = nn.SELU(inplace=True)
        self.temp = temperature

    def forward(self, x):
        x = self.input_drop(x)
        nb_nodes = x.size(1)
        x_exp = x.unsqueeze(2).expand(-1, -1, nb_nodes, -1)
        x_mirror = x_exp.transpose(1, 2)
        att_map = x_exp * x_mirror
        att_map = torch.tanh(self.att_proj(att_map))
        att_map = torch.matmul(att_map, self.att_weight)
        att_map = att_map / self.temp
        att_map = F.softmax(att_map, dim=-2)
        x1 = self.proj_with_att(torch.matmul(att_map.squeeze(-1), x))
        x2 = self.proj_without_att(x)
        x = x1 + x2
        org_size = x.size()
        x = x.view(-1, org_size[-1])
        x = self.bn(x)
        x = x.view(org_size)
        return self.act(x)


class HtrgGraphAttentionLayer(nn.Module):
    def __init__(self, in_dim, out_dim, temperature=1.0):
        super().__init__()
        self.proj_type1 = nn.Linear(in_dim, in_dim)
        self.proj_type2 = nn.Linear(in_dim, in_dim)
        self.att_proj = nn.Linear(in_dim, out_dim)
        self.att_projM = nn.Linear(in_dim, out_dim)
        self.att_weight11 = nn.Parameter(torch.FloatTensor(out_dim, 1))
        self.att_weight22 = nn.Parameter(torch.FloatTensor(out_dim, 1))
        self.att_weight12 = nn.Parameter(torch.FloatTensor(out_dim, 1))
        self.att_weightM = nn.Parameter(torch.FloatTensor(out_dim, 1))
        for p in [self.att_weight11, self.att_weight22, self.att_weight12, self.att_weightM]:
            nn.init.xavier_normal_(p)
        self.proj_with_att = nn.Linear(in_dim, out_dim)
        self.proj_without_att = nn.Linear(in_dim, out_dim)
        self.proj_with_attM = nn.Linear(in_dim, out_dim)
        self.proj_without_attM = nn.Linear(in_dim, out_dim)
        self.bn = nn.BatchNorm1d(out_dim)
        self.input_drop = nn.Dropout(p=0.2)
        self.act = nn.SELU(inplace=True)
        self.temp = temperature

    def forward(self, x1, x2, master=None):
        num_type1 = x1.size(1)
        num_type2 = x2.size(1)
        x1 = self.proj_type1(x1)
        x2 = self.proj_type2(x2)
        x = torch.cat([x1, x2], dim=1)
        if master is None:
            master = torch.mean(x, dim=1, keepdim=True)
        x = self.input_drop(x)
        # attention map (before projection, x is in_dim)
        nb = x.size(1)
        x_exp = x.unsqueeze(2).expand(-1, -1, nb, -1)
        x_mirror = x_exp.transpose(1, 2)
        att_map = x_exp * x_mirror
        att_map = torch.tanh(self.att_proj(att_map))
        att_board = torch.zeros_like(att_map[:, :, :, 0]).unsqueeze(-1)
        att_board[:, :num_type1, :num_type1, :] = torch.matmul(att_map[:, :num_type1, :num_type1, :], self.att_weight11)
        att_board[:, num_type1:, num_type1:, :] = torch.matmul(att_map[:, num_type1:, num_type1:, :], self.att_weight22)
        att_board[:, :num_type1, num_type1:, :] = torch.matmul(att_map[:, :num_type1, num_type1:, :], self.att_weight12)
        att_board[:, num_type1:, :num_type1, :] = torch.matmul(att_map[:, num_type1:, :num_type1, :], self.att_weight12)
        att_map = att_board / self.temp
        att_map = F.softmax(att_map, dim=-2)
        # master update BEFORE projection (x is still in_dim here)
        att_map_m = x * master
        att_map_m = torch.tanh(self.att_projM(att_map_m))
        att_map_m = torch.matmul(att_map_m, self.att_weightM)
        att_map_m = att_map_m / self.temp
        att_map_m = F.softmax(att_map_m, dim=-2)
        m1 = self.proj_with_attM(torch.matmul(att_map_m.squeeze(-1).unsqueeze(1), x))
        m2 = self.proj_without_attM(master)
        master = m1 + m2
        # project (x becomes out_dim here)
        x1_out = self.proj_with_att(torch.matmul(att_map.squeeze(-1), x))
        x2_out = self.proj_without_att(x)
        x = x1_out + x2_out
        org_size = x.size()
        x = x.view(-1, org_size[-1])
        x = self.bn(x)
        x = x.view(org_size)
        x = self.act(x)
        out1 = x.narrow(1, 0, num_type1)
        out2 = x.narrow(1, num_type1, num_type2)
        return out1, out2, master


class GraphPool(nn.Module):
    def __init__(self, k, in_dim, p=0.3):
        super().__init__()
        self.k = k
        self.sigmoid = nn.Sigmoid()
        self.proj = nn.Linear(in_dim, 1)
        self.drop = nn.Dropout(p=p) if p > 0 else nn.Identity()

    def forward(self, h):
        Z = self.drop(h)
        weights = self.proj(Z)
        scores = self.sigmoid(weights)
        _, n_nodes, n_feat = h.size()
        n_keep = max(int(n_nodes * self.k), 1)
        _, idx = torch.topk(scores, n_keep, dim=1)
        idx = idx.expand(-1, -1, n_feat)
        h = h * scores
        return torch.gather(h, 1, idx)


class AASISTConv(nn.Module):
    @staticmethod
    def to_mel(hz):
        return 2595 * np.log10(1 + hz / 700)

    @staticmethod
    def to_hz(mel):
        return 700 * (10 ** (mel / 2595) - 1)

    def __init__(self, out_channels, kernel_size, sample_rate=16000, in_channels=1):
        super().__init__()
        if kernel_size % 2 == 0:
            kernel_size += 1
        self.out_channels = out_channels
        self.kernel_size = kernel_size
        self.sample_rate = sample_rate
        NFFT = 512
        f = int(self.sample_rate / 2) * np.linspace(0, 1, int(NFFT / 2) + 1)
        fmel = self.to_mel(f)
        fmelmax, fmelmin = np.max(fmel), np.min(fmel)
        filbandwidthsmel = np.linspace(fmelmin, fmelmax, self.out_channels + 1)
        filbandwidthsf = self.to_hz(filbandwidthsmel)
        self.mel = filbandwidthsf
        hsupp = torch.arange(-(kernel_size - 1) / 2, (kernel_size - 1) / 2 + 1)
        band_pass = torch.zeros(out_channels, kernel_size)
        for i in range(len(self.mel) - 1):
            fmin, fmax = self.mel[i], self.mel[i + 1]
            hHigh = (2 * fmax / self.sample_rate) * np.sinc(2 * fmax * hsupp / self.sample_rate)
            hLow = (2 * fmin / self.sample_rate) * np.sinc(2 * fmin * hsupp / self.sample_rate)
            hideal = hHigh - hLow
            band_pass[i, :] = torch.from_numpy(np.hamming(kernel_size)).float() * torch.from_numpy(hideal).float()
        # Store as buffer so it moves with the model to device
        self.register_buffer('band_pass', band_pass)

    def forward(self, x, mask=False):
        # Rebuild filters from band_pass (like original code, but cached)
        filters = self.band_pass.view(self.out_channels, 1, self.kernel_size)
        if mask:
            A = int(np.random.uniform(0, 20))
            A0 = random.randint(0, self.out_channels - max(A, 1))
            f = filters.clone()
            f[A0:A0 + A, :] = 0
        else:
            f = filters
        return F.conv1d(x, f, stride=1, padding=(self.kernel_size - 1) // 2)


class ResidualBlock(nn.Module):
    def __init__(self, nb_filts, first=False):
        super().__init__()
        self.first = first
        if not first:
            self.bn1 = nn.BatchNorm2d(nb_filts[0])
        self.conv1 = nn.Conv2d(nb_filts[0], nb_filts[1], (2, 3), padding=(1, 1), stride=1)
        self.selu = nn.SELU(inplace=True)
        self.bn2 = nn.BatchNorm2d(nb_filts[1])
        self.conv2 = nn.Conv2d(nb_filts[1], nb_filts[1], (2, 3), padding=(0, 1), stride=1)
        self.downsample = nb_filts[0] != nb_filts[1]
        if self.downsample:
            self.conv_downsample = nn.Conv2d(nb_filts[0], nb_filts[1], (1, 3), padding=(0, 1), stride=1)
        self.mp = nn.MaxPool2d((1, 3))

    def forward(self, x):
        identity = x
        out = x if self.first else self.selu(self.bn1(x))
        out = self.conv1(out)
        out = self.selu(self.bn2(out))
        out = self.conv2(out)
        if self.downsample:
            identity = self.conv_downsample(identity)
        out += identity
        return self.mp(out)


class AASISTModel(nn.Module):
    """AASIST-L model for logical-access anti-spoofing."""

    def __init__(self, d_args):
        super().__init__()
        filts = d_args["filts"]
        gat_dims = d_args["gat_dims"]
        pool_ratios = d_args["pool_ratios"]
        temperatures = d_args["temperatures"]

        self.conv_time = AASISTConv(out_channels=filts[0], kernel_size=d_args["first_conv"])
        self.first_bn = nn.BatchNorm2d(1)
        self.selu = nn.SELU(inplace=True)
        self.drop = nn.Dropout(0.5, inplace=True)
        self.drop_way = nn.Dropout(0.2, inplace=True)

        self.encoder = nn.Sequential(
            nn.Sequential(ResidualBlock(filts[1], first=True)),
            nn.Sequential(ResidualBlock(filts[2])),
            nn.Sequential(ResidualBlock(filts[3])),
            nn.Sequential(ResidualBlock(filts[4])),
            nn.Sequential(ResidualBlock(filts[4])),
            nn.Sequential(ResidualBlock(filts[4])),
        )

        self.pos_S = nn.Parameter(torch.randn(1, 23, filts[-1][-1]))
        self.master1 = nn.Parameter(torch.randn(1, 1, gat_dims[0]))
        self.master2 = nn.Parameter(torch.randn(1, 1, gat_dims[0]))

        self.GAT_layer_S = GraphAttentionLayer(filts[-1][-1], gat_dims[0], temperature=temperatures[0])
        self.GAT_layer_T = GraphAttentionLayer(filts[-1][-1], gat_dims[0], temperature=temperatures[1])

        self.HtrgGAT_layer_ST11 = HtrgGraphAttentionLayer(gat_dims[0], gat_dims[1], temperature=temperatures[2])
        self.HtrgGAT_layer_ST12 = HtrgGraphAttentionLayer(gat_dims[1], gat_dims[1], temperature=temperatures[2])
        self.HtrgGAT_layer_ST21 = HtrgGraphAttentionLayer(gat_dims[0], gat_dims[1], temperature=temperatures[2])
        self.HtrgGAT_layer_ST22 = HtrgGraphAttentionLayer(gat_dims[1], gat_dims[1], temperature=temperatures[2])

        self.pool_S = GraphPool(pool_ratios[0], gat_dims[0])
        self.pool_T = GraphPool(pool_ratios[1], gat_dims[0])
        self.pool_hS1 = GraphPool(pool_ratios[2], gat_dims[1])
        self.pool_hT1 = GraphPool(pool_ratios[3], gat_dims[1])
        self.pool_hS2 = GraphPool(pool_ratios[2], gat_dims[1])
        self.pool_hT2 = GraphPool(pool_ratios[3], gat_dims[1])

        self.out_layer = nn.Linear(5 * gat_dims[1], 2)

    def forward(self, x, Freq_aug=False):
        x = x.unsqueeze(1)
        x = self.conv_time(x, mask=Freq_aug)
        x = x.unsqueeze(dim=1)
        x = F.max_pool2d(torch.abs(x), (3, 3))
        x = self.first_bn(x)
        x = self.selu(x)

        e = self.encoder(x)

        # spectral GAT
        e_S, _ = torch.max(torch.abs(e), dim=3)
        e_S = e_S.transpose(1, 2) + self.pos_S
        gat_S = self.GAT_layer_S(e_S)
        out_S = self.pool_S(gat_S)

        # temporal GAT
        e_T, _ = torch.max(torch.abs(e), dim=2)
        e_T = e_T.transpose(1, 2)
        gat_T = self.GAT_layer_T(e_T)
        out_T = self.pool_T(gat_T)

        master1 = self.master1.expand(x.size(0), -1, -1)
        master2 = self.master2.expand(x.size(0), -1, -1)

        out_T1, out_S1, master1 = self.HtrgGAT_layer_ST11(out_T, out_S, master=self.master1)
        out_S1 = self.pool_hS1(out_S1)
        out_T1 = self.pool_hT1(out_T1)
        oT, oS, oM = self.HtrgGAT_layer_ST12(out_T1, out_S1, master=master1)
        out_T1 = out_T1 + oT
        out_S1 = out_S1 + oS
        master1 = master1 + oM

        out_T2, out_S2, master2 = self.HtrgGAT_layer_ST21(out_T, out_S, master=self.master2)
        out_S2 = self.pool_hS2(out_S2)
        out_T2 = self.pool_hT2(out_T2)
        oT, oS, oM = self.HtrgGAT_layer_ST22(out_T2, out_S2, master=master2)
        out_T2 = out_T2 + oT
        out_S2 = out_S2 + oS
        master2 = master2 + oM

        out_T1 = self.drop_way(out_T1)
        out_T2 = self.drop_way(out_T2)
        out_S1 = self.drop_way(out_S1)
        out_S2 = self.drop_way(out_S2)
        master1 = self.drop_way(master1)
        master2 = self.drop_way(master2)

        out_T = torch.max(out_T1, out_T2)
        out_S = torch.max(out_S1, out_S2)
        master = torch.max(master1, master2)

        T_max, _ = torch.max(torch.abs(out_T), dim=1)
        T_avg = torch.mean(out_T, dim=1)
        S_max, _ = torch.max(torch.abs(out_S), dim=1)
        S_avg = torch.mean(out_S, dim=1)

        last_hidden = torch.cat([T_max, T_avg, S_max, S_avg, master.squeeze(1)], dim=1)
        last_hidden = self.drop(last_hidden)
        output = self.out_layer(last_hidden)
        return last_hidden, output


# ---------------------------------------------------------------------------
# AASIST-L configuration
# ---------------------------------------------------------------------------
AASIST_L_CONFIG = {
    "first_conv": 128,
    "filts": [70, [1, 32], [32, 32], [32, 24], [24, 24]],
    "gat_dims": [24, 32],
    "pool_ratios": [0.4, 0.5, 0.7, 0.5],
    "temperatures": [2.0, 2.0, 100.0, 100.0],
}

# ---------------------------------------------------------------------------
# Anti-spoof wrapper
# ---------------------------------------------------------------------------

class AntiSpoofModel:
    """Wrapper for AASIST-L anti-spoof inference."""

    CHECKPOINT_PATH = "/app/checkpoints/aasist/AASIST-L.pth"
    EXPECTED_SAMPLES = 64600  # ~4s at 16kHz

    def __init__(self):
        self.model: Optional[AASISTModel] = None
        self._loaded = False
        self.degraded = False
        self.model_version = "aasist-l-v1"

    def load(self):
        if self._loaded:
            return
        if not os.path.exists(self.CHECKPOINT_PATH):
            self.degraded = True
            logger.warning(
                "AASIST-L checkpoint not found at %s — refusing to serve real scores. "
                "Set degraded=true so callers know synthetic_probability is not real.",
                self.CHECKPOINT_PATH,
            )
            self._loaded = True
            return

        try:
            self.model = AASISTModel(AASIST_L_CONFIG)
            state_dict = torch.load(self.CHECKPOINT_PATH, map_location="cpu", weights_only=False)
            # conv_time.filters is computed dynamically in forward(), not in the checkpoint
            missing, unexpected = self.model.load_state_dict(state_dict, strict=False)
            if missing:
                logger.info("State dict missing keys (expected): %s", missing)
            if unexpected:
                logger.warning("State dict unexpected keys: %s", unexpected)
            self.model.eval()
            self.degraded = False
            self._loaded = True
            logger.info(
                "checkpoint loaded: AASIST-L (%d params) from %s",
                sum(p.numel() for p in self.model.parameters()),
                self.CHECKPOINT_PATH,
            )
        except Exception as e:
            self.degraded = True
            self._loaded = True
            logger.error(
                "Failed to load AASIST-L checkpoint: %s — degraded mode, refusing to serve real scores",
                e,
            )

    def is_model_available(self) -> bool:
        self.load()
        return not self.degraded

    def predict(self, audio: np.ndarray) -> tuple[float, float]:
        """Return (synthetic_probability, confidence).

        Requires ~4s of 16kHz mono float32 audio.
        Pads or truncates to EXPECTED_SAMPLES.
        """
        self.load()
        if self.degraded:
            raise RuntimeError("AASIST-L model not available — cannot produce real scores")

        # Pad or truncate to expected length
        if len(audio) < self.EXPECTED_SAMPLES:
            audio = np.pad(audio, (0, self.EXPECTED_SAMPLES - len(audio)))
        else:
            audio = audio[: self.EXPECTED_SAMPLES]

        tensor = torch.from_numpy(audio).float().unsqueeze(0)  # (1, N)
        with torch.no_grad():
            _, logits = self.model(tensor)
            probs = F.softmax(logits, dim=1)
            # Class 1 = spoof
            spoof_prob = probs[0, 1].item()

        # Confidence: distance from 0.5 scaled
        confidence = 1.0 - abs(spoof_prob - 0.5) * 2
        confidence = max(0.6, min(0.99, confidence))
        return float(spoof_prob), float(confidence)


_anti_spoof_instance: Optional[AntiSpoofModel] = None


def get_anti_spoof() -> AntiSpoofModel:
    global _anti_spoof_instance
    if _anti_spoof_instance is None:
        _anti_spoof_instance = AntiSpoofModel()
    return _anti_spoof_instance
