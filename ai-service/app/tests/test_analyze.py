import base64

import pytest
from httpx import ASGITransport, AsyncClient

from app.main import app


@pytest.mark.asyncio
async def test_health():
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://test") as client:
        resp = await client.get("/health")
    assert resp.status_code == 200
    body = resp.json()
    assert body["status"] == "ok"
    assert "model_version" in body


@pytest.mark.asyncio
async def test_analyze_returns_valid_shape():
    fake_audio = base64.b64encode(b"fake-audio-bytes-for-testing").decode()
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://test") as client:
        resp = await client.post(
            "/analyze",
            json={
                "audio_base64": fake_audio,
                "session_id": "test-session-1",
                "enrolled_embedding": [0.1] * 192,
            },
        )
    assert resp.status_code == 200
    body = resp.json()
    # Verify all required fields exist and have correct types/ranges
    assert 0.0 <= body["synthetic_probability"] <= 1.0
    assert 0.0 <= body["speaker_similarity"] <= 1.0
    assert 0.0 <= body["replay_probability"] <= 1.0
    assert 0.0 <= body["confidence"] <= 1.0
    assert isinstance(body["model_version"], str)
    assert isinstance(body["is_silence"], bool)
    # Verify prosody_features sub-object
    prosody = body["prosody_features"]
    for key in ("f0_mean", "f0_std", "speaking_rate", "pause_ratio", "jitter", "shimmer"):
        assert key in prosody, f"Missing prosody key: {key}"
        assert isinstance(prosody[key], float)


@pytest.mark.asyncio
async def test_analyze_deterministic_for_same_input():
    fake_audio = base64.b64encode(b"deterministic-test-payload").decode()
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://test") as client:
        r1 = await client.post(
            "/analyze",
            json={"audio_base64": fake_audio, "session_id": "s1"},
        )
        r2 = await client.post(
            "/analyze",
            json={"audio_base64": fake_audio, "session_id": "s1"},
        )
    assert r1.json()["synthetic_probability"] == r2.json()["synthetic_probability"]
    assert r1.json()["speaker_similarity"] == r2.json()["speaker_similarity"]


@pytest.mark.asyncio
async def test_analyze_different_inputs_produce_different_scores():
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://test") as client:
        r1 = await client.post(
            "/analyze",
            json={"audio_base64": base64.b64encode(b"audio-clip-A").decode(), "session_id": "s1"},
        )
        r2 = await client.post(
            "/analyze",
            json={"audio_base64": base64.b64encode(b"audio-clip-B").decode(), "session_id": "s2"},
        )
    # Different audio should produce different synthetic_probability
    assert r1.json()["synthetic_probability"] != r2.json()["synthetic_probability"]


@pytest.mark.asyncio
async def test_analyze_empty_audio_returns_400():
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://test") as client:
        resp = await client.post(
            "/analyze",
            json={"audio_base64": "", "session_id": "s1"},
        )
    assert resp.status_code == 400
