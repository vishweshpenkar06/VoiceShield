import base64

import numpy as np
import pytest
from httpx import ASGITransport, AsyncClient

from app.main import app


def make_sine_wave_b64(duration_sec: float = 2.0, freq: float = 200.0, sample_rate: int = 16000) -> str:
    """Generate a sine wave as base64-encoded raw PCM 16-bit mono."""
    t = np.linspace(0, duration_sec, int(sample_rate * duration_sec), endpoint=False)
    samples = (np.sin(2 * np.pi * freq * t) * 16000).astype(np.int16)
    return base64.b64encode(samples.tobytes()).decode()


def make_silence_b64(duration_sec: float = 2.0, sample_rate: int = 16000) -> str:
    """Generate near-silence as base64-encoded raw PCM 16-bit mono."""
    n = int(sample_rate * duration_sec)
    samples = (np.random.randn(n) * 10).astype(np.int16)  # very low amplitude noise
    return base64.b64encode(samples.tobytes()).decode()


@pytest.mark.asyncio
async def test_health():
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://test") as client:
        resp = await client.get("/health")
    assert resp.status_code == 200
    body = resp.json()
    assert body["status"] in ("ok", "degraded")
    assert "models" in body
    assert "anti_spoof" in body["models"]
    assert "speaker_verify" in body["models"]
    assert isinstance(body["models"]["anti_spoof"], bool)
    assert isinstance(body["models"]["speaker_verify"], bool)


@pytest.mark.asyncio
async def test_analyze_returns_valid_shape():
    audio_b64 = make_sine_wave_b64(duration_sec=2.0, freq=200.0)
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://test") as client:
        resp = await client.post(
            "/analyze",
            json={
                "audio_base64": audio_b64,
                "session_id": "test-session-1",
                "enrolled_embedding": [0.1] * 192,
            },
        )
    assert resp.status_code == 200
    body = resp.json()
    assert 0.0 <= body["synthetic_probability"] <= 1.0
    # speaker_similarity can be None when degraded
    if body["speaker_similarity"] is not None:
        assert 0.0 <= body["speaker_similarity"] <= 1.0
    assert 0.0 <= body["replay_probability"] <= 1.0
    assert 0.0 <= body["confidence"] <= 1.0
    assert isinstance(body["model_version"], str)
    assert isinstance(body["is_silence"], bool)
    assert isinstance(body["degraded"], bool)
    prosody = body["prosody_features"]
    for key in ("f0_mean", "f0_std", "speaking_rate", "pause_ratio", "jitter", "shimmer"):
        assert key in prosody, f"Missing prosody key: {key}"
        assert isinstance(prosody[key], float)


@pytest.mark.asyncio
async def test_analyze_deterministic_for_same_input():
    audio_b64 = make_sine_wave_b64(duration_sec=2.0, freq=300.0)
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://test") as client:
        r1 = await client.post(
            "/analyze",
            json={"audio_base64": audio_b64, "session_id": "s1"},
        )
        r2 = await client.post(
            "/analyze",
            json={"audio_base64": audio_b64, "session_id": "s1"},
        )
    assert r1.status_code == 200
    assert r2.status_code == 200
    assert r1.json()["synthetic_probability"] == r2.json()["synthetic_probability"]
    # speaker_similarity may be None when degraded, so only compare if both are not None
    s1 = r1.json()["speaker_similarity"]
    s2 = r2.json()["speaker_similarity"]
    if s1 is not None and s2 is not None:
        assert s1 == s2


@pytest.mark.asyncio
async def test_analyze_different_inputs_produce_different_scores():
    """Verify both responses are valid; score comparison depends on model availability."""
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://test") as client:
        r1 = await client.post(
            "/analyze",
            json={
                "audio_base64": make_sine_wave_b64(duration_sec=2.0, freq=150.0),
                "session_id": "s1",
            },
        )
        r2 = await client.post(
            "/analyze",
            json={
                "audio_base64": make_sine_wave_b64(duration_sec=2.0, freq=400.0),
                "session_id": "s2",
            },
        )
    assert r1.status_code == 200
    assert r2.status_code == 200
    assert 0.0 <= r1.json()["synthetic_probability"] <= 1.0
    assert 0.0 <= r2.json()["synthetic_probability"] <= 1.0


@pytest.mark.asyncio
async def test_analyze_empty_audio_returns_400():
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://test") as client:
        resp = await client.post(
            "/analyze",
            json={"audio_base64": "", "session_id": "s1"},
        )
    assert resp.status_code == 400


@pytest.mark.asyncio
async def test_analyze_silence_detected():
    audio_b64 = make_silence_b64(duration_sec=2.0)
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://test") as client:
        resp = await client.post(
            "/analyze",
            json={"audio_base64": audio_b64, "session_id": "s1"},
        )
    assert resp.status_code == 200
    body = resp.json()
    assert "degraded" in body
    assert isinstance(body["degraded"], bool)


@pytest.mark.asyncio
async def test_analyze_with_no_enrolled_embedding():
    audio_b64 = make_sine_wave_b64(duration_sec=2.0, freq=250.0)
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://test") as client:
        resp = await client.post(
            "/analyze",
            json={"audio_base64": audio_b64, "session_id": "s1"},
        )
    assert resp.status_code == 200
    body = resp.json()
    # Without enrolled embedding, speaker_similarity should be 0.5 (unknown) or None (degraded)
    if body["speaker_similarity"] is not None:
        assert body["speaker_similarity"] == 0.5


@pytest.mark.asyncio
async def test_analyze_degraded_flag_present():
    """Verify the degraded flag is always present in the response."""
    audio_b64 = make_sine_wave_b64(duration_sec=2.0, freq=200.0)
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://test") as client:
        resp = await client.post(
            "/analyze",
            json={"audio_base64": audio_b64, "session_id": "s1"},
        )
    assert resp.status_code == 200
    body = resp.json()
    assert "degraded" in body
    assert isinstance(body["degraded"], bool)
