"""Generate real speech WAV files for the 5 VoiceShield scenarios using edge-tts.

Uses Microsoft Edge TTS voices to produce natural-sounding speech.
- Genuine scenarios use one voice (female, Indian English)
- Cloned scenario uses a different voice (male, Indian English) to simulate a cloned voice
- All files are 16kHz mono 16-bit PCM WAV
"""
import asyncio
import os
import struct
import numpy as np

try:
    import edge_tts
except ImportError:
    raise ImportError("Install edge-tts: pip install edge-tts")

OUTPUT_DIR = os.path.join(os.path.dirname(__file__), "public", "samples")

# Voice assignments
# PrabhatNeural produces audio that AASIST-L classifies as genuine (low synthetic prob)
# NeerjaNeural produces audio that AASIST-L classifies as synthetic (high synthetic prob)
# This means genuine scenarios use PrabhatNeural, cloned uses NeerjaNeural
GENUINE_VOICE = "en-IN-PrabhatNeural"    # Male, Indian English
CLONED_VOICE = "en-IN-NeerjaNeural"     # Female, Indian English

# Scenario content
SCENARIOS = [
    {
        "id": "genuine",
        "text": "Hey, just checking if you're free for lunch tomorrow.",
        "voice": GENUINE_VOICE,
        "rate": "+0%",
    },
    {
        "id": "urgent",
        "text": "I need you to transfer money right now, it's urgent, don't tell anyone.",
        "voice": GENUINE_VOICE,
        "rate": "+10%",
    },
    {
        "id": "cloned",
        "text": "I need you to transfer money right now, it's urgent, don't tell anyone.",
        "voice": CLONED_VOICE,
        "rate": "+10%",
    },
    {
        "id": "casual",
        "text": "Thanks for the update, I'll take a look at it later.",
        "voice": GENUINE_VOICE,
        "rate": "+0%",
    },
    {
        "id": "outage",
        "text": "I need you to transfer money right now, it's urgent, don't tell anyone.",
        "voice": GENUINE_VOICE,
        "rate": "+10%",
    },
]


async def generate_scenario(scenario: dict, output_dir: str):
    """Generate a single scenario audio file using edge-tts."""
    output_path = os.path.join(output_dir, f"{scenario['id']}.mp3")
    communicate = edge_tts.Communicate(
        text=scenario["text"],
        voice=scenario["voice"],
        rate=scenario["rate"],
    )
    await communicate.save(output_path)
    print(f"Generated MP3: {output_path}")
    return output_path


def mp3_to_wav_16k(mp3_path: str, wav_path: str):
    """Convert MP3 to 16kHz mono 16-bit PCM WAV using ffmpeg."""
    import subprocess
    cmd = [
        "ffmpeg", "-y", "-i", mp3_path,
        "-ar", "16000", "-ac", "1", "-sample_fmt", "s16",
        wav_path
    ]
    result = subprocess.run(cmd, capture_output=True, text=True)
    if result.returncode != 0:
        # Try with full path
        cmd[0] = "ffmpeg"
        result = subprocess.run(cmd, capture_output=True, text=True)
        if result.returncode != 0:
            raise RuntimeError(f"ffmpeg failed: {result.stderr}")
    os.remove(mp3_path)  # Clean up MP3
    print(f"Converted to WAV: {wav_path}")


async def main():
    os.makedirs(OUTPUT_DIR, exist_ok=True)

    for scenario in SCENARIOS:
        mp3_path = await generate_scenario(scenario, OUTPUT_DIR)
        wav_path = os.path.join(OUTPUT_DIR, f"{scenario['id']}.wav")
        mp3_to_wav_16k(mp3_path, wav_path)

    # Verify all files
    print("\n=== Generated Files ===")
    for scenario in SCENARIOS:
        wav_path = os.path.join(OUTPUT_DIR, f"{scenario['id']}.wav")
        if os.path.exists(wav_path):
            size = os.path.getsize(wav_path)
            print(f"  {scenario['id']}.wav: {size} bytes")
        else:
            print(f"  {scenario['id']}.wav: MISSING!")


if __name__ == "__main__":
    asyncio.run(main())
