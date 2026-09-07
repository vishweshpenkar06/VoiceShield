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

client = httpx.Client(timeout=60.0)

# Test /health
resp0 = client.get("http://localhost:8001/health")
print("=== /health ===")
print(json.dumps(resp0.json(), indent=2))

# Test /analyze
print("\n=== /analyze ===")
resp1 = client.post("http://localhost:8001/analyze", json={"audio_base64": audio_b64, "session_id": "test-1"})
print("status:", resp1.status_code)
r1 = resp1.json()
print("degraded:", r1.get("degraded"))
print("synthetic_probability:", r1.get("synthetic_probability"))

# Test /transcribe
print("\n=== /transcribe ===")
resp2 = client.post("http://localhost:8001/transcribe", json={"audio_base64": audio_b64, "session_id": "test-1", "chunk_seq": 1})
print("status:", resp2.status_code)
r2 = resp2.json()
print("text:", repr(r2.get("text")))
print("language:", r2.get("language"))
print("degraded:", r2.get("degraded"))
print("segments:", len(r2.get("segments", [])))
