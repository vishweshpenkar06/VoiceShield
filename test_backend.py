import httpx, json, base64, struct, wave, io

client = httpx.Client(timeout=60.0)

# Login
print("=== Login ===")
resp = client.post("http://localhost:8080/api/auth/login", json={"email": "admin@voiceshield.local", "password": "admin123"})
print("status:", resp.status_code)
data = resp.json()
token = data.get("token")
print("token:", token[:30] + "..." if token else "NONE")

headers = {"Authorization": f"Bearer {token}"}

# Create call
print("\n=== Create Call ===")
resp = client.post("http://localhost:8080/api/calls", json={"scenarioFlag": "URGENT"}, headers=headers)
print("status:", resp.status_code)
call_data = resp.json()
call_id = call_data.get("callId")
print("callId:", call_id)

# Create test audio chunk (3 seconds)
sr = 16000
dur = 3
samples = [int(16000 * (0.5 if i % 200 < 100 else -0.5)) for i in range(sr * dur)]
buf = io.BytesIO()
with wave.open(buf, "wb") as wf:
    wf.setnchannels(1)
    wf.setsampwidth(2)
    wf.setframerate(sr)
    wf.writeframes(struct.pack("<" + "h" * len(samples), *samples))
audio_bytes = buf.getvalue()

# Upload chunk
print("\n=== Upload Chunk ===")
resp = client.post(f"http://localhost:8080/api/calls/{call_id}/chunks", content=audio_bytes, headers={**headers, "Content-Type": "application/octet-stream"})
print("status:", resp.status_code)
risk = resp.json()
print("riskScore:", risk.get("riskScore"))
print("riskScoreSmoothed:", risk.get("riskScoreSmoothed"))
print("riskLevel:", risk.get("riskLevel"))
print("policyAction:", risk.get("policyAction"))
print("explanation:", risk.get("explanation"))
print("degraded:", risk.get("degraded") if "degraded" in risk else "N/A")
if "factors" in risk:
    f = risk["factors"]
    print("  synthetic:", f.get("synthetic"))
    print("  identityMismatch:", f.get("identityMismatch"))
    print("  replay:", f.get("replay"))
    print("  socialEngineering:", f.get("socialEngineering"))
    print("  context:", f.get("context"))
if "modelVersions" in risk:
    mv = risk["modelVersions"]
    print("  antiSpoof:", mv.get("antiSpoof"))
    print("  stt:", mv.get("stt"))

# Upload second chunk
print("\n=== Upload Chunk 2 ===")
resp = client.post(f"http://localhost:8080/api/calls/{call_id}/chunks", content=audio_bytes, headers={**headers, "Content-Type": "application/octet-stream"})
print("status:", resp.status_code)
risk2 = resp.json()
print("riskScore:", risk2.get("riskScore"))
print("riskScoreSmoothed:", risk2.get("riskScoreSmoothed"))
print("policyAction:", risk2.get("policyAction"))

# Get transcript
print("\n=== Get Transcript ===")
resp = client.get(f"http://localhost:8080/api/calls/{call_id}/transcript", headers=headers)
print("status:", resp.status_code)
t = resp.json()
print("segments:", len(t.get("segments", [])))
