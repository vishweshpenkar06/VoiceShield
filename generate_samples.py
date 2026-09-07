"""Generate sample WAV files for the 5 VoiceShield scenarios."""
import struct
import math
import os

SAMPLE_RATE = 16000
DURATION = 3.0  # seconds
OUTPUT_DIR = os.path.join(os.path.dirname(__file__), "public", "samples")

SCENARIOS = [
    {"id": "genuine", "freq": 180, "amp": 8000},
    {"id": "urgent", "freq": 220, "amp": 12000},
    {"id": "cloned", "freq": 160, "amp": 14000},
    {"id": "casual", "freq": 200, "amp": 10000},
    {"id": "outage", "freq": 250, "amp": 15000},
]


def generate_wav(filename: str, freq: float, amplitude: int, duration: float, sample_rate: int):
    """Generate a simple sine-wave WAV file."""
    num_samples = int(sample_rate * duration)
    num_channels = 1
    bits_per_sample = 16
    byte_rate = sample_rate * num_channels * bits_per_sample // 8
    block_align = num_channels * bits_per_sample // 8
    data_size = num_samples * block_align

    with open(filename, "wb") as f:
        # RIFF header
        f.write(b"RIFF")
        f.write(struct.pack("<I", 36 + data_size))
        f.write(b"WAVE")
        # fmt chunk
        f.write(b"fmt ")
        f.write(struct.pack("<I", 16))
        f.write(struct.pack("<H", 1))  # PCM
        f.write(struct.pack("<H", num_channels))
        f.write(struct.pack("<I", sample_rate))
        f.write(struct.pack("<I", byte_rate))
        f.write(struct.pack("<H", block_align))
        f.write(struct.pack("<H", bits_per_sample))
        # data chunk
        f.write(b"data")
        f.write(struct.pack("<I", data_size))
        for i in range(num_samples):
            t = i / sample_rate
            sample = int(amplitude * math.sin(2 * math.pi * freq * t))
            sample = max(-32768, min(32767, sample))
            f.write(struct.pack("<h", sample))


if __name__ == "__main__":
    os.makedirs(OUTPUT_DIR, exist_ok=True)
    for scenario in SCENARIOS:
        path = os.path.join(OUTPUT_DIR, f"{scenario['id']}.wav")
        generate_wav(path, scenario["freq"], scenario["amp"], DURATION, SAMPLE_RATE)
        print(f"Generated: {path}")
