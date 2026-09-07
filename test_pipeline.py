import httpx, json, base64, struct, wave, io

# Create a 3-second test audio
sr = 16000
dur = 3
samples = [int(16000 * (0.5 if i % 200 < 100 else -0.5)) for i in range(sr * dur)]
buf = io.BytesIO()
with wave.open(buf, "wb") as wf:
    wf.setnchannels(1)
    wf.setsampwidth(2)
    wf.setframerate(sr)
    wf.writeframes(struct.pack("<" + "h" * len(samples), *samples))
audio_b64 = base64.b64encode(buf.getvalue()).decode()

# Test /analyze
resp1 = httpx.post("http://localhost:8001/analyze", json={"audio_base64": audio_b64, "session_id": "test-1"})
print("=== /analyze ===")
print("status:", resp1.status_code)
r1 = resp1.json()
print("degraded:", r1.get("degraded"))
print("synthetic_probability:", r1.get("synthetic_probability"))

# Test /transcribe
resp2 = httpx.post("http://localhost:8001/transcribe", json={"audio_base64": audio_b64, "session_id": "test-1", "chunk_seq": 1})
print("\n=== /transcribe ===")
print("status:", resp2.status_code)
r2 = resp2.json()
print("text:", repr(r2.get("text")))
print("language:", r2.get("language"))
print("degraded:", r2.get("degraded"))
print("segments:", len(r2.get("segments", [])))
