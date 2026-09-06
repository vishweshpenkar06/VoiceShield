# VoiceShield — Master Plan
## AI-Powered Real-Time Detection and Prevention of Voice Cloning Impersonation Attacks (SIH26104)

---

## 1. Problem Statement

Neural voice cloning now needs only a few seconds of reference audio to produce a convincing impersonation. Attackers combine cloned voices of CXOs, officials, or family members with caller-ID spoofing and leaked personal data to pressure targets into fund transfers, OTP disclosure, or credential leaks. Caller ID and "I recognize the voice" are no longer trustworthy signals.

There is no widely deployed system that scores a live call's authenticity in real time and intervenes **before** the damaging action happens — across India's many languages and accents — without indefinitely storing raw voice data.

---

## 2. Product Vision

**VoiceShield judges whether an entire voice interaction should be trusted — not just whether one clip is synthetic.**

```
VOICE → AUTHENTICITY → IDENTITY → REPLAY → PROSODY → CONTENT → CONTEXT
                              ↓
                        THREAT FUSION
                              ↓
                          RISK SCORE (0–100)
                              ↓
                         POLICY DECISION
                              ↓
              ALLOW · MONITOR · WARN · VERIFY · ESCALATE / BLOCK
                              ↓
                 HUMAN HAS FINAL SAY ON HIGH-RISK CASES
```

Design principles that shape every decision below:

1. **No single model is the final authority.** The Risk Engine fuses independent signals; the Policy Engine turns risk into a workflow; a human confirms anything above the verification threshold.
2. **Explainability over a black-box number.** Every score ships with the factor breakdown that produced it.
3. **Privacy by minimization.** Store embeddings and features, not raw audio, by default.
4. **Fail loud, not safe.** If a component is missing or times out, the system escalates caution — it never silently treats an outage as "all clear."
5. **Configurable, not hard-coded.** Weights, thresholds, and policies are data, editable without a redeploy.

---

## 3. Scope: MVP vs. Long-Term Vision

### 3.1 Hackathon MVP (buildable in ~36 hours by a 4–5 person team)

A browser-based **Protected Call Simulator**:

1. Operator logs in, opens a "Protected Call" screen, and either uploads a pre-recorded call or streams mic audio in short chunks (simulating a live call).
2. Audio streams to the backend in ~2–4s chunks.
3. The Python AI service runs, per chunk/window: anti-spoof score, speaker-similarity score (vs. one enrolled reference voice), replay heuristic, prosody features, transcript (STT), and rule-based social-engineering tagging.
4. The Risk Engine fuses these into a 0–100 score with a factor breakdown; the score updates live over WebSocket.
5. The Policy Engine maps risk + detected intent (e.g., "financial request") to an action. The UI shows a warning banner and, above the VERIFY threshold, forces a simulated secondary-verification step (callback/OTP confirmation) before the operator can "approve" the simulated transaction.
6. A minimal incident record is written when a call is blocked/escalated, viewable in a one-page investigation view with a risk timeline.

That's the whole build. No RBAC beyond `admin`/`operator`, no object storage, no telecom integration, no hash-chained audit — a plain Postgres audit table is sufficient to prove the concept end to end.

### 3.2 Explicitly Out of Scope for the Hackathon Build

- Real telecom/VoIP/PBX integration (SIP trunking, carrier APIs) — demoed via the browser simulator, with the architecture built so a real audio source can be swapped in later without a rewrite.
- Federated learning, drift detection, model ensembles, edge inference.
- Full RBAC (Admin / Analyst / Operator / Auditor / User) — collapsed to Admin + Operator for the demo; documented as roadmap.
- Enterprise SSO / OAuth2 / MFA — a standard JWT login is enough.
- Object storage (e.g., MinIO) for audio evidence — store nothing but short evidence clips on local disk, or nothing at all if time is short; feature-only logging satisfies the privacy requirement either way.

Scoping the build this tightly is deliberate: it turns an unbuildable enterprise spec into something a small team can actually finish, demo live, and defend under judge questioning.

---

## 4. System Architecture

```
React + TypeScript (Vite)
        │  REST + WebSocket (STOMP/SockJS)
        ▼
Spring Boot (Java) — auth, call sessions, risk/policy orchestration, incidents, audit
        │  REST (sync, per chunk), circuit breaker + timeout
        ▼
FastAPI (Python) — VAD → anti-spoof → speaker verify → replay heuristic → prosody → STT → NLP tagging
        │
        ▼
PostgreSQL (all structured data)  +  local disk (short evidence clips only, optional, TTL'd)
```

- **Modular monolith** on the Java side (not microservices) plus one Python AI service — enough separation to reason about, cheap enough to run and demo on a single machine.
- Java↔Python communication is synchronous REST per chunk, wrapped in a timeout + circuit breaker (Resilience4j) so a slow or dead AI service degrades predictably instead of hanging the call session (see §7.4 Fail-Safe Rule).
- Everything runs via a single `docker compose up`.

---

## 5. Tech Stack

| Layer | Choice | Why |
|---|---|---|
| Backend | Java 21, Spring Boot 3, Spring Security, Spring Data JPA, WebSocket (STOMP), Resilience4j | Mature, fast to scaffold, team likely already knows it |
| AI service | Python 3.11, FastAPI, Uvicorn, asyncio | Async-native, easy to wire to PyTorch |
| ML/DSP | PyTorch, torchaudio, librosa, SpeechBrain, faster-whisper, Silero VAD | See §6 for exact models |
| DB | PostgreSQL 16 | Relational fits the domain (calls, sessions, incidents) cleanly |
| Frontend | React 18, TypeScript, Vite, TanStack Query, Recharts (live risk timeline) | Fast dev loop, good real-time charting |
| Infra | Docker Compose (frontend, backend, ai-service, postgres) | One-command demo startup |
| Observability | Spring Actuator + a simple `/metrics` page; structured JSON logs | Enough to show judges latency/throughput live |
| Testing | JUnit5 + Mockito (Java), Pytest + httpx (Python), Playwright (E2E happy path) | Standard, catches regressions before the demo |

---

## 6. Data & Models

### 6.1 Voice Anti-Spoofing (synthetic/cloned speech detection)
- **Model:** AASIST (Audio Anti-Spoofing using Integrated Spectro-temporal Graph Attention Networks) or RawNet2 — both have public pretrained checkpoints trained on **ASVspoof 2019 LA**. Default to RawNet2 for CPU-friendliness; upgrade to AASIST if the demo machine has a GPU and latency allows.
- **Additional eval/fine-tune data:** ASVspoof 2021 (LA + DF conditions), the **In-the-Wild** deepfake-audio dataset (real-world, diverse, closer to a phone-call scenario than lab-recorded ASVspoof).
- **Indian-language gap, addressed honestly:** public anti-spoof datasets are overwhelmingly English/Mandarin. Build a small (200–500 clip) **augmentation/eval set**: genuine speech from **AI4Bharat's IndicTTS / IndicVoices** and **Mozilla Common Voice** (Hindi, Marathi, Tamil, etc.), paired with synthetic counterparts generated by open TTS models (**Coqui XTTS-v2, MMS-TTS, Bark**) — cloning the same speakers where licensing permits, or using freshly recorded team-member voices and team-cloned versions. This proves accent robustness (or honestly quantifies its limits) rather than claiming false generality.
- **Output:** `synthetic_probability`, `confidence`, `model_version`.
- **Calibration:** report Equal Error Rate (EER) and a precision/recall curve on the held-out augmentation set; pick the operating threshold from that curve, not a guess.

### 6.2 Speaker Verification (does the voice match the claimed identity?)
- **Model:** SpeechBrain's pretrained **ECAPA-TDNN** (`speechbrain/spkrec-ecapa-voxceleb`), trained on VoxCeleb — strong off-the-shelf speaker embeddings, pip-installable, no training required for the MVP.
- **Enrollment:** one 10–20s reference clip per protected identity → 192-dim embedding stored (never the raw audio) as the Voice Profile.
- **Output:** cosine similarity → `similarity_score` (0–1). The decision threshold is validated empirically on a small held-out set, not hard-coded blindly, and is re-tunable from the admin screen.

### 6.3 Replay / Playback-Attack Detection
Rather than a second full deep model, reuse two cheap, already-available signals:
(a) the **PA (physical-access) sub-scores already produced by ASVspoof-trained anti-spoof models**, explicitly trained to catch replay/loudspeaker artifacts, and
(b) a lightweight spectral-envelope / energy-consistency heuristic (channel and reverb fingerprint mismatch vs. the enrolled reference).
Combine both into a single `replay_probability`. This is a realistic, buildable substitute for a fully separate replay subsystem.

### 6.4 Prosody / Behavioral Analysis
- **Extraction:** `librosa`/`torchaudio` for pitch (F0 via YIN or CREPE-lite), speaking rate, pause ratio, energy variance, jitter/shimmer.
- **Role:** fed as auxiliary features into fusion — never a standalone classifier. Prosody augments the acoustic signal; it doesn't replace it.

### 6.5 Voice Activity Detection
- **Model:** **Silero VAD** (via `torch.hub`, CPU-fast) — skips silent/noise-only chunks before the heavier models run, which is where most of the real-time latency budget is saved.

### 6.6 Speech-to-Text (multilingual, Indian accents)
- **Model:** **faster-whisper** (Whisper `large-v3` or `medium`, CTranslate2-accelerated) for broad language coverage; swap in **AI4Bharat's IndicWhisper/IndicConformer** if time allows, for materially better Indian-language and accent accuracy.
- **Output:** timestamped transcript segments + detected language + confidence.

### 6.7 Social-Engineering / Intent Detection
- **Layer 1 (rules — build first, highest ROI for a demo):** regex/keyword spotting for OTP, password, "transfer," "urgent," "don't tell anyone," "wire," account numbers, etc., localized per detected language.
- **Layer 2 (ML, if time allows):** a small fine-tuned classifier (DistilBERT/IndicBERT) over transcript windows for `URGENCY`, `FINANCIAL_REQUEST`, `SECRECY_REQUEST`, `AUTHORITY_IMPERSONATION`.
- **Layer 3 (LLM, optional, strictly bounded — see §7.5):** natural-language explanation only, never a scoring input.

### 6.8 Model Registry (minimal)
One `model_versions` table (name, task, version, checkpoint path/hash, eval metrics, calibration date) — enough to guarantee every result names its model version, without building a full MLOps registry.

---

## 7. Detection Pipeline

### 7.1 Per-Chunk Flow
```
Audio chunk (2–4s, 16kHz mono, PCM)
   → Silero VAD (skip if silence)
   → RawNet2/AASIST      → synthetic_probability
   → ECAPA-TDNN embedding → cosine similarity vs. enrolled profile
   → PA sub-score + spectral heuristic → replay_probability
   → librosa prosody features → prosody_score
   → buffered every ~5–10s → faster-whisper → transcript segment
   → rules + (optional) classifier → social-engineering tags
```

### 7.2 Windowing
Heavy models (anti-spoof, speaker verify) run on rolling **2–4s windows**, tuned against measured latency on the demo hardware (§15). STT runs on a larger buffered window (~5–10s) since transcription needs more context than spoof detection to be accurate.

### 7.3 Context Engine (lightweight, still real)
Per call session, track: whether the caller matches a known Voice Profile, prior call history for that profile, and an operator-set scenario flag (`STANDARD` / `HIGH_VALUE` / `PRIVILEGED`). This feeds a `context_score` into fusion — enough to demonstrate "unknown caller + urgent transfer request" scoring materially higher than the same voice-risk with a known, low-stakes caller, without building a real fraud-history system.

### 7.4 Fail-Safe Rule
If the AI service is unreachable or a model call times out, the system **must not default to "safe."**
- If a sensitive-intent tag has already fired on the call, or the operator has flagged the scenario `HIGH_VALUE`/`PRIVILEGED`, the Policy Engine forces `VERIFY` regardless of the missing AI score.
- The UI explicitly shows "risk assessment degraded — AI service unavailable" rather than silently freezing the last-known score.
- Every fail-safe activation is written to `audit_events` for post-hoc review.

### 7.5 The LLM's Bounded Role
If an LLM is used at all, it is called **after** the Risk Engine has already produced a score and level, purely to turn the structured factor breakdown into one or two plain-English sentences for the operator (e.g., "This call shows a high probability of a cloned voice combined with an urgent request for a wire transfer from an unrecognized number"). It never receives permission to change the score, and the Policy Engine never reads the LLM's output as an input signal. This keeps the trust boundary auditable: the number that decides ALLOW/VERIFY/BLOCK always comes from deterministic, versioned model outputs.

---

## 8. Risk Fusion — Concrete Formula

Each signal is normalized to 0–100 before fusion:

```
synthetic_component  = synthetic_probability          * 100
identity_component   = (1 - speaker_similarity)        * 100
replay_component     = replay_probability              * 100
intent_component     = social_engineering_severity     * 100   (0 if no tags fired)
context_component    = context_risk_score              * 100   (unknown caller / high-value flag raises this)

risk_raw   = (w1 * synthetic_component)
           + (w2 * identity_component)
           + (w3 * replay_component)
           + (w4 * intent_component)
           + (w5 * context_component)

risk_score = clamp(risk_raw, 0, 100)
```

**Default weights** (stored in the `policies` table, editable live from the admin screen — not hard-coded):

| Signal | Weight |
|---|---|
| Synthetic voice | 0.30 |
| Speaker mismatch | 0.25 |
| Replay | 0.15 |
| Social-engineering intent | 0.20 |
| Context | 0.10 |

**Risk levels:**

| Range | Level |
|---|---|
| 0–19 | LOW |
| 20–39 | GUARDED |
| 40–59 | ELEVATED |
| 60–79 | HIGH |
| 80–100 | CRITICAL |

**Worked example** (matches the primary attack scenario, §16.3):

```
synthetic = 0.80   → synthetic_component  = 80
similarity = 0.20  → identity_component   = (1 - 0.20) * 100 = 80
replay     = 0.30  → replay_component     = 30
intent     = 0.90  → intent_component     = 90   (financial + urgency + secrecy)
context    = 0.70  → context_component    = 70   (unknown caller, high-value flagged)

risk_raw = 0.30(80) + 0.25(80) + 0.15(30) + 0.20(90) + 0.10(70)
         = 24 + 20 + 4.5 + 18 + 7
         = 73.5  →  HIGH  →  policy action: VERIFY
```

The UI shows this exact factor breakdown, not just the final number — turning "explainable risk" from a slide bullet into something judges can see updating in real time.

### 8.1 Fusion Design Notes
- **Score decay, not score freeze:** a spike from one bad chunk should visibly influence the trend line but not permanently pin the call at CRITICAL if subsequent chunks come back clean — use an exponentially weighted moving average (α ≈ 0.4) over the last 5–8 chunk scores, with the raw per-chunk score always shown alongside the smoothed trend.
- **Never let one factor alone force BLOCK** except at the extreme (e.g., synthetic_probability > 0.95 *and* similarity < 0.1) — the design intent is corroborating evidence across independent signals, not a single brittle classifier.
- Weights and thresholds are versioned in the `policies` table so a live threshold change during the demo (§17 step 5) is fully auditable.

---

## 9. Policy Engine

| Condition | Action |
|---|---|
| risk < 20 | ALLOW |
| 20 ≤ risk < 40 | MONITOR (logged, no UI interruption) |
| 40 ≤ risk < 60 | WARN (banner shown to operator) |
| 60 ≤ risk < 80, **or** any sensitive-intent tag fired | VERIFY (secondary verification required before the operator can approve any flagged action) |
| risk ≥ 80 | ESCALATE + BLOCK the simulated action, auto-create incident |

Thresholds live in the `policies` table (editable in the admin screen), never hard-coded — satisfying the requirement that policy stays configurable while still shipping sane, defensible defaults.

---

## 10. API Design

```
POST /api/auth/login                     → { token, refreshToken }
POST /api/voice-profiles                 → enroll a reference voice (multipart audio + identity)
GET  /api/voice-profiles                 → list enrolled identities
POST /api/calls                          → create a CallSession, returns { callId }
POST /api/calls/{id}/chunks              → upload one audio chunk (binary, sequence number)
GET  /api/calls/{id}/risk                → current fused risk (JSON below)
POST /api/calls/{id}/verify              → operator submits secondary-verification result
POST /api/calls/{id}/end                 → close the session, finalize risk_score/action
GET  /api/incidents                      → list incidents (filter by severity/status)
GET  /api/incidents/{id}                 → investigation view data
GET  /api/policies                       → current weights/thresholds
PUT  /api/policies                       → update weights/thresholds (admin only)
```

Example response for `GET /api/calls/{id}/risk`:

```json
{
  "callId": "c-8213",
  "timestamp": "2026-09-04T10:22:31Z",
  "riskScore": 74,
  "riskScoreSmoothed": 68,
  "riskLevel": "HIGH",
  "factors": {
    "synthetic": { "score": 80, "weight": 0.30 },
    "identityMismatch": { "score": 80, "weight": 0.25 },
    "replay": { "score": 30, "weight": 0.15 },
    "socialEngineering": { "score": 90, "weight": 0.20, "tags": ["FINANCIAL_REQUEST", "URGENCY", "SECRECY_REQUEST"] },
    "context": { "score": 70, "weight": 0.10, "reasons": ["UNKNOWN_CALLER", "HIGH_VALUE_FLAGGED"] }
  },
  "policyAction": "VERIFY",
  "modelVersions": { "antiSpoof": "rawnet2-v1.0", "speakerVerify": "ecapa-voxceleb-v1", "stt": "faster-whisper-medium" },
  "explanation": "High probability of a cloned voice combined with an urgent transfer request from an unrecognized caller."
}
```

Real-time updates are pushed over WebSocket topic `/topic/calls/{id}/risk` using the same payload shape, so the frontend uses one type for both the initial poll and the live stream.

**Error handling contract:** every endpoint returns a structured error body `{ "error": { "code": "...", "message": "..." } }`; the AI-service call from the backend uses a 2s connect / 5s read timeout with one retry, then trips the circuit breaker and invokes the fail-safe rule (§7.4).

---

## 11. Database Schema

```sql
CREATE TABLE users (
  id UUID PRIMARY KEY, email TEXT UNIQUE NOT NULL,
  password_hash TEXT NOT NULL, role TEXT NOT NULL, created_at TIMESTAMPTZ DEFAULT now()
);

CREATE TABLE voice_profiles (
  id UUID PRIMARY KEY, identity_name TEXT NOT NULL,
  embedding FLOAT8[] NOT NULL,              -- 192-dim ECAPA-TDNN vector, no raw audio stored
  embedding_model_version TEXT NOT NULL,
  created_at TIMESTAMPTZ DEFAULT now()
);

CREATE TABLE call_sessions (
  id UUID PRIMARY KEY, claimed_identity_id UUID REFERENCES voice_profiles(id),
  operator_id UUID REFERENCES users(id), status TEXT NOT NULL,
  scenario_flag TEXT DEFAULT 'STANDARD',    -- STANDARD | HIGH_VALUE | PRIVILEGED
  final_risk_score INT, final_action TEXT,
  started_at TIMESTAMPTZ DEFAULT now(), ended_at TIMESTAMPTZ
);

CREATE TABLE risk_assessments (
  id UUID PRIMARY KEY, call_id UUID REFERENCES call_sessions(id),
  ts TIMESTAMPTZ DEFAULT now(), risk_score INT, risk_score_smoothed INT, risk_level TEXT,
  factors JSONB NOT NULL,                   -- per-factor breakdown, §10
  model_versions JSONB NOT NULL
);

CREATE TABLE transcript_segments (
  id UUID PRIMARY KEY, call_id UUID REFERENCES call_sessions(id),
  start_ts FLOAT, end_ts FLOAT, text TEXT, language TEXT, confidence FLOAT
);

CREATE TABLE incidents (
  id UUID PRIMARY KEY, call_id UUID REFERENCES call_sessions(id),
  severity TEXT, status TEXT DEFAULT 'OPEN', reason TEXT,
  risk_snapshot JSONB, created_at TIMESTAMPTZ DEFAULT now(), resolution TEXT
);

CREATE TABLE policies (
  id UUID PRIMARY KEY, version INT NOT NULL,
  weights JSONB NOT NULL, thresholds JSONB NOT NULL,
  is_active BOOLEAN DEFAULT false, created_by UUID REFERENCES users(id),
  created_at TIMESTAMPTZ DEFAULT now()
);

CREATE TABLE model_versions (
  id UUID PRIMARY KEY, name TEXT NOT NULL, task TEXT NOT NULL,
  version TEXT NOT NULL, checkpoint_ref TEXT, eval_metrics JSONB, calibrated_at TIMESTAMPTZ
);

CREATE TABLE audit_events (
  id UUID PRIMARY KEY, actor_id UUID, action TEXT, resource TEXT,
  result TEXT, call_id UUID, ts TIMESTAMPTZ DEFAULT now()
);
```

This is the minimal set that supports the full demo flow end to end — enroll → call → risk → verify → incident → audit → policy edit — with a real schema behind every screen.

---

## 12. Frontend Screens

1. **Login**
2. **Enroll Voice Profile** — record/upload a reference clip, shows enrollment confidence.
3. **Protected Call** — start a simulated call, choose scenario flag, stream/upload audio; live risk gauge + factor breakdown + running transcript with highlighted keywords.
4. **Verification Modal** — appears when policy = VERIFY; simulated callback/OTP confirmation.
5. **Incident List + Detail** — risk timeline chart, transcript with highlighted social-engineering spans, policy decision, resolution notes.
6. **Admin: Policy Thresholds** — edit weights/thresholds live, see the new policy version take effect on the next assessment (proves configurability during the demo).
7. **System Health (small, optional)** — AI-service latency/uptime, current model versions — useful for both the judges and the fail-safe demo (§16.5).

---

## 13. Real-Time Architecture

WebSocket (STOMP over SockJS) topics:

```
/topic/calls/{id}/risk        — risk updates (payload in §10)
/topic/calls/{id}/transcript  — new transcript segments
/topic/calls/{id}/alert       — WARN/VERIFY/ESCALATE events
```

Backend pushes on every completed chunk analysis; the frontend subscribes on entering the Protected Call screen. This avoids polling and is straightforward to build with Spring's built-in STOMP support.

---

## 14. Privacy & Compliance

- Voice Profiles store only the **embedding vector**, never the raw enrollment audio, once the embedding is computed.
- Call audio chunks are processed in memory and discarded after analysis by default; only a short evidence clip is optionally written to disk when an incident is created (configurable retention, default a few days, auto-purged by a scheduled job).
- Transcripts and risk-factor breakdowns (not raw audio) are what's retained for audit/incident review — satisfying minimal-retention without needing an object-storage subsystem for the MVP.
- A single config flag, `retainEvidenceAudio: boolean`, controls this — trivial to demo either way, and the default is `false`.
- Passwords are bcrypt-hashed; JWTs are short-lived with refresh rotation; all endpoints require auth except `/api/auth/login`.
- Every state-changing action (enroll, verify, policy change, incident resolution) writes an `audit_events` row with actor, action, and result — enough to answer "who did what, when" without a hash-chained ledger.

---

## 15. Build Timeline (36-Hour Hackathon Plan)

| Hours | Milestone |
|---|---|
| 0–4 | Repo scaffolding, Docker Compose, Postgres schema, auth |
| 4–10 | AI service: VAD + RawNet2/AASIST inference + ECAPA-TDNN speaker similarity wired up and callable via FastAPI |
| 10–16 | Java backend: call session lifecycle, chunk ingestion, calls AI service with timeout/circuit breaker, computes fused risk (§8), WebSocket push |
| 16–22 | faster-whisper integration + rule-based social-engineering tagging |
| 22–28 | Frontend: Protected Call screen with live risk gauge + transcript, verification modal |
| 28–32 | Incident list/detail, policy admin screen, audit table wiring |
| 32–36 | Golden scenario recordings (§16), latency check, bug fixes, demo rehearsal |

**Measure latency at the end of hour ~10.** If the anti-spoof + speaker-verify pass on a 3s chunk doesn't comfortably finish within the chunk duration on the demo machine, drop to CPU-friendly checkpoints (RawNet2 over AASIST) or increase chunk size before building further on top of it — this single checkpoint prevents discovering a fatal latency problem at hour 30.

---

## 16. Test / Demo Scenarios

1. **Genuine call, no sensitive request** → risk stays LOW, action ALLOW.
2. **Genuine call, but urgent financial request** → risk rises via intent + context even with a low synthetic score → demonstrates the system isn't "just a deepfake classifier."
3. **Cloned voice + financial request + unknown caller** → risk → CRITICAL, VERIFY forced, verification fails in the demo script → BLOCK + incident created.
4. **Cloned voice, ordinary conversation, no sensitive ask** → risk elevated but capped below CRITICAL by policy since no dangerous action was requested → shows the system doesn't over-block on voice score alone.
5. **AI service killed mid-call (fail-safe demo)** → system does not silently mark the call safe; if the scenario is flagged high-value, VERIFY is forced anyway, and the UI clearly shows degraded mode.

Five scenarios, each provable live and rehearsed, beats a large "golden set" that has no realistic path to being fully authored and tested in a hackathon window.

---

## 17. Demo Script for Judges

1. Open with the problem in one sentence: caller-ID and voice familiarity no longer prove who's on the phone.
2. Enroll a "CFO" voice profile live (10s clip).
3. Play Scenario 1 (genuine, low-stakes) — risk stays low, no friction. *"We don't cry wolf on every call."*
4. Play Scenario 3 (cloned voice + urgent transfer) — show the risk gauge climbing in real time as the request is made, the factor breakdown appearing, the VERIFY prompt firing, verification failing, the simulated transfer being blocked, and the incident appearing with a full risk timeline.
5. Show the Admin policy screen, change a threshold live, then rerun a clip to show the action changes accordingly — proves it's not hard-coded.
6. Trigger Scenario 5 (kill the AI service) to show the fail-safe rule live — the single most convincing "we thought about production failure modes" moment in the demo.
7. Close with the roadmap slide (§18) to show the team understands what real deployment requires beyond the demo.

---

## 18. Future Roadmap (Post-Hackathon / Enterprise)

- Real telecom/VoIP integration (SIP media forking, carrier partnerships).
- Full RBAC (Admin/Analyst/Operator/Auditor/User), enterprise SSO/OAuth2/MFA.
- Object storage + hash-chained/tamper-evident audit trail.
- Edge/on-device inference for lower latency and stronger privacy.
- Model ensembles, continuous (not just call-start) speaker authentication, drift detection as cloning technology evolves.
- Federated learning across institutions without centralizing raw voice data.
- Enterprise SDK + banking/contact-center connectors.
- Properly sized, licensed Indian-language anti-spoof training data (beyond the small augmentation set used for the demo) via telecom/banking pilot partnerships.
- Adaptive per-user risk baselines (some callers are naturally more "urgent-sounding" than others) instead of a single global policy.

---

## 19. Risks & Mitigations

| Risk | Mitigation |
|---|---|
| Anti-spoof model trained mostly on English/Mandarin data underperforms on Indian accents | Disclose honestly as a known limitation; show augmentation-set eval numbers (EER, precision/recall) instead of overclaiming; roadmap the real fix in §18 |
| Latency too high for a "real-time" claim | Measure early (§15), tune chunk size, use CPU-fast checkpoints (RawNet2 over larger alternatives) if needed |
| False positives annoy users / erode trust in warnings | Policy defaults require *both* elevated voice risk *and* sensitive intent for anything above WARN — matches Scenario 4 |
| AI service outage | Fail-safe rule (§7.4) — never defaults to "safe"; demoed live as Scenario 5 |
| Overclaiming "detects all voice cloning" | Explicit non-goal stated wherever relevant: this is a risk-scoring and workflow system, not a guaranteed detector |
| Single bad chunk spikes the score and never recovers | EWMA smoothing (§8.1) with both raw and smoothed scores shown, so a transient artifact doesn't permanently pin the call at CRITICAL |
| Demo machine has no GPU on the day | RawNet2 + faster-whisper `medium` are both comfortably CPU-runnable; keep this as the default, not the fallback |

---

## 20. Repository Structure

```
voiceshield/
├── backend/            # Spring Boot: auth, call sessions, risk/policy, incidents, audit, WebSocket
├── ai-service/         # FastAPI: VAD, anti-spoof, speaker-verify, replay heuristic, prosody, STT, NLP tagging
├── frontend/            # React + TS: login, enroll, protected call, verification, incidents, admin
├── datasets/             # ASVspoof subsets, In-the-Wild samples, small Indian-language augmentation set
├── docker/               # Compose files
├── docs/                 # This masterplan + API contracts + demo script
└── README.md
```

---

## 21. Definition of Done (Hackathon Version)

VoiceShield's demo build is done when, live, it can:

1. Enroll a voice profile.
2. Run a simulated call through the full pipeline (anti-spoof, speaker match, replay heuristic, transcript, intent tags).
3. Show a real-time, explainable, weighted risk score with both raw and smoothed values.
4. Trigger the correct policy action at each of the five golden scenarios.
5. Force human verification on high-risk calls.
6. Create an incident with a full risk timeline when a call is blocked.
7. Never silently treat an AI-service outage as "safe."
8. Let a judge edit a policy threshold live and see the next assessment reflect it.

That is an achievable, fully demoable target that still satisfies every core requirement of the original SIH26104 problem statement.

---

## 22. Glossary

- **AASIST / RawNet2** — deep neural architectures for detecting synthetic/spoofed speech.
- **ECAPA-TDNN** — a neural architecture producing fixed-length speaker embeddings used for voice matching.
- **EER (Equal Error Rate)** — the point where false-accept rate equals false-reject rate; a standard anti-spoofing benchmark.
- **EWMA** — exponentially weighted moving average, used here to smooth the risk score across chunks.
- **VAD** — Voice Activity Detection, distinguishing speech from silence/noise.
- **Fail-safe rule** — the requirement that an AI-service outage escalates caution instead of defaulting to "allow."
