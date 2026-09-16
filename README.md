# VoiceShield

**AI-Powered Real-Time Voice Cloning & Impersonation Detection System**

VoiceShield is a production-grade defensive system for detecting synthetic voice impersonation, voice-cloning fraud, and social engineering attacks in real-time. Built for SIH26104.

![Architecture](https://img.shields.io/badge/Architecture-Next.js%20%2B%20Spring%20Boot%20%2B%20FastAPI-06110d) ![Status](https://img.shields.io/badge/Status-Phase%209%20Complete-10b981) ![Reticle](https://img.shields.io/badge/Testing-Reticle%20Integrated-8b7bff)

---

## System Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                        FRONTEND (3000)                          │
│                  Next.js 16 + React 19 + Tailwind               │
│                  Dark-mode operator console                     │
│                  Reticle SDK (dev-only)                         │
└───────────────────────────┬─────────────────────────────────────┘
                            │ REST API + WebSocket (STOMP/SockJS)
┌───────────────────────────▼─────────────────────────────────────┐
│                       BACKEND (8080)                            │
│              Spring Boot 3 + Java 21 + Gradle                   │
│   ┌─────────────┬──────────────┬──────────────┬──────────────┐  │
│   │ RiskFusion  │ PolicyEngine │ IntentDetect │ ContextEngine│  │
│   │  Service    │   Service    │    or        │   Service    │  │
│   └─────────────┴──────────────┴──────────────┴──────────────┘  │
└───────────────────────────┬─────────────────────────────────────┘
                            │ HTTP + gRPC
┌───────────────────────────▼─────────────────────────────────────┐
│                     AI SERVICE (8001)                            │
│               FastAPI + Python 3.11 + PyTorch                    │
│   ┌─────────────┬──────────────┬──────────────┬──────────────┐  │
│   │  AASIST-L   │  ECAPA-TDNN  │  Silero VAD  │ faster-whisper│ │
│   │ Anti-Spoof  │  Speaker ID  │  Voice Detect│     STT      │  │
│   │ 85K params  │ 192-dim emb  │ 512 samples  │   base model │  │
│   │ EER 0.83%   │ VoxCeleb     │ 16kHz        │              │  │
│   └─────────────┴──────────────┴──────────────┴──────────────┘  │
└───────────────────────────┬─────────────────────────────────────┘
                            │
┌───────────────────────────▼─────────────────────────────────────┐
│                    POSTGRESQL (5432)                             │
│         policies | calls | voice_profiles | incidents           │
│                        vs / voiceshield                         │
└─────────────────────────────────────────────────────────────────┘
```

---

## Quick Start

### Prerequisites
- Docker Desktop
- Node.js 20+
- Java 21+ (for backend builds)

### 1. Start Services
```bash
docker-compose up -d
```

### 2. Access the Application
- **Frontend:** http://localhost:3000
- **Backend API:** http://localhost:8080
- **AI Service:** http://localhost:8001

### 3. Login Credentials
| Role | Email | Password |
|------|-------|----------|
| Admin | admin@voiceshield.local | admin123 |
| Operator | operator@voiceshield.local | operator123 |

---

## Features

### Real-Time Voice Analysis
- **AASIST-L** anti-spoof model (85,306 params, EER 0.83%)
- **ECAPA-TDNN** speaker verification (192-dim embeddings)
- **Silero VAD** voice activity detection (512-sample windows)
- **faster-whisper** speech-to-text (base model)

### Risk Fusion Engine
Weighted multi-factor risk scoring:
- **Synthetic Voice Risk** (30%) — AI-generated voice detection
- **Speaker Identity Mismatch** (25%) — Voice impersonation detection
- **Replay Attack Score** (15%) — Recording replay detection
- **Social-Engineering Intent** (20%) — Urgency and financial language
- **Context Risk Flag** (10%) — Origin and request history

### Policy Engine
Configurable thresholds stored in PostgreSQL JSONB:
- **ALLOW** (score < 20) — No action required
- **MONITOR** (score ≥ 20) — Log and monitor
- **WARN** (score ≥ 40) — Warning displayed
- **VERIFY** (score ≥ 60) — Secondary verification required
- **BLOCK** (score ≥ 80) — Call blocked

### Real-Time WebSocket Updates
- STOMP over SockJS transport
- Topics: `/topic/calls/{id}/risk`, `/topic/calls/{id}/transcript`, `/topic/calls/{id}/alert`
- EWMA smoothing (α=0.4) for stable risk display

---

## Golden Scenarios

All 5 scenarios produce differentiated, correct risk scores:

| Scenario | Risk Score | Action | Description |
|----------|------------|--------|-------------|
| **genuine** | 2 | ALLOW | Real human voice, no threat detected |
| **casual** | 6 | ALLOW | Low-risk casual conversation |
| **urgent** | 24 | VERIFY | Urgency keywords detected, needs verification |
| **outage** | 24 | VERIFY | Suspicious outage request pattern |
| **cloned** | 74 | VERIFY | **Voice cloning detected!** Different voice than enrolled profile |

### Factor Breakdown (Cloned Attack)
```
Synthetic Voice Risk:    94/100 (weight: 30%) → 28.2
Identity Mismatch:       91/100 (weight: 25%) → 22.75
Replay Attack:           45/100 (weight: 15%) → 6.75
Social Engineering:      75/100 (weight: 20%) → 15.0
Context Risk:            10/100 (weight: 10%) → 1.0
─────────────────────────────────────────────────────
TOTAL:                                              73.7 → 74
```

---

## UI/UX Design System

### Risk Color Scale
```css
--risk-low: #22c55e;        /* GUARDED — green */
--risk-guarded: #38bdf8;    /* MONITOR — sky blue */
--risk-elevated: #fbbf24;   /* WARN — amber */
--risk-high: #f97316;       /* VERIFY — orange */
--risk-critical: #ef4444;   /* BLOCK — red */
```

### Typography
- **Headings:** IBM Plex Sans (600 weight)
- **Data/Code:** IBM Plex Mono (monospace)
- **Scale:** 1.25 ratio (32px → 20px → 15px → 13px → 11px → 10px)

### Motion Tokens
```css
--ease-out-expo: cubic-bezier(0.16, 1, 0.3, 1);
--duration-fast: 120ms;
--duration-normal: 250ms;
--duration-slow: 500ms;
```

### Screens
- **Login** — Minimal, trust-focused, green accent bar
- **Main Console** — SVG ring risk gauge, real-time oscilloscope, factor breakdown
- **Enroll** — Live waveform visualizer during recording
- **Admin** — Instrument panel with stacked weight bar, threshold markers
- **Health** — Status indicators with latency sparkline

---

## Development

### Project Structure
```
VoiceShield/
├── app/                    # Next.js App Router pages
│   ├── page.tsx           # Main operator console
│   ├── login/page.tsx     # JWT authentication
│   ├── admin/page.tsx     # Policy configuration
│   ├── enroll/page.tsx    # Voice profile enrollment
│   ├── health/page.tsx    # System health dashboard
│   ├── reticle-dev.tsx    # Reticle SDK (dev-only)
│   ├── auth-guard.tsx     # Route protection
│   ├── providers.tsx      # React Context providers
│   └── globals.css        # Design system tokens
├── components/ui/         # shadcn/ui components (base-nova)
├── lib/
│   ├── api-client.ts      # Typed REST client
│   ├── inference-client.ts # Production inference wrapper
│   ├── ws-client.ts       # STOMP/SockJS WebSocket
│   ├── auth-context.tsx   # JWT auth provider
│   └── simulation-engine.ts # Scenario metadata
├── hooks/
│   └── use-voice-shield-session.ts # Main session state machine
├── backend/               # Spring Boot (Java 21)
│   └── src/main/java/com/voiceshield/
│       ├── controller/    # REST + WebSocket endpoints
│       ├── service/       # Business logic
│       ├── entity/        # JPA entities
│       └── repository/    # Data access
├── ai-service/            # FastAPI (Python 3.11)
│   └── app/
│       ├── main.py        # FastAPI endpoints
│       ├── pipeline.py    # Analysis pipeline
│       └── models/        # ML model wrappers
├── public/samples/        # TTS audio files (5 scenarios)
├── docker-compose.yml     # Service orchestration
├── .reticle.json          # Reticle configuration
└── TEST_REPORT.md         # Comprehensive test results
```

### Backend API Endpoints

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/auth/login` | JWT authentication |
| POST | `/api/auth/refresh` | Token refresh |
| POST | `/api/calls` | Create new call session |
| POST | `/api/calls/{id}/chunks` | Upload audio chunk, get risk |
| GET | `/api/calls/{id}/risk` | Get current risk score |
| GET | `/api/policies` | Get policy configuration |
| PUT | `/api/policies` | Update weights/thresholds |
| GET | `/api/voice-profiles` | List enrolled profiles |
| POST | `/api/voice-profiles` | Enroll new voice profile |
| GET | `/health` | Backend health check |
| GET | `/api/health/ai-service` | AI service health |
| GET | `/api/incidents` | List incidents |

### WebSocket Topics

| Topic | Payload |
|-------|---------|
| `/topic/calls/{id}/risk` | `{ riskScore, riskScoreSmoothed, policyAction, degraded }` |
| `/topic/calls/{id}/transcript` | `{ chunkSeq, text, language, confidence }` |
| `/topic/calls/{id}/alert` | `{ policyAction, riskScore, degraded }` |

---

## Reticle Integration

Reticle is installed and configured for development-time verification.

### Setup
```bash
# Already done by reticle init
npx @reticlehq/server init
```

### Usage
```bash
# Check Reticle status
npx @reticlehq/server status

# Open app for Reticle
npx @reticlehq/server open http://127.0.0.1:3001/login

# Run verification (via MCP agent)
reticle_act_and_wait({ ref, action, until })
```

### Files Created
- `app/reticle-dev.tsx` — Dev-only SDK connection
- `next.config.mjs` — withReticle() wrapper
- `.reticle.json` — Project configuration
- `RETICLE.md` — Agent verification rules
- `AGENTS.md` — Agent instructions

---

## Testing

### Automated Test Results
```
╔══════════════════════════════════════════════════╗
║           VoiceShield Test Summary               ║
╠══════════════════════════════════════════════════╣
║  Services:     4/4 UP                            ║
║  Auth:         2/2 (admin + operator)            ║
║  Profiles:     6 enrolled                        ║
║  Scenarios:    5/5 passing                       ║
║  Frontend:     5/5 pages                         ║
║  Reticle:      CONNECTED                         ║
║  WebSocket:    WORKING                           ║
╚══════════════════════════════════════════════════╝
```

### Running Tests
```bash
# Backend API tests
.\gradlew.bat test

# Frontend build
npm run build

# Docker health check
docker ps --format "table {{.Names}}\t{{.Status}}"
```

---

## Phases Completed

| Phase | Description | Status |
|-------|-------------|--------|
| 1-5 | Core architecture, JWT auth, enrollment, admin, Docker | ✅ Complete |
| 6 | Real TTS speech (edge-tts), intent bug fix, transcribe timeout | ✅ Complete |
| 7 | Identity enrollment, speaker similarity fix, full DoD walkthrough | ✅ Complete |
| 8 | Incident reason fix, EWMA behavior documented | ✅ Complete |
| 9 | Full UI/UX redesign with design system | ✅ Complete |
| Reticle | SDK installed, MCP configured, verification ready | ✅ Complete |

---

## Tech Stack

| Layer | Technology | Version |
|-------|------------|---------|
| Frontend | Next.js + React | 16.3.3 + 19 |
| Styling | Tailwind CSS + shadcn/ui | 4.3.3 (base-nova) |
| Backend | Spring Boot + Java | 3.x + 21 |
| AI Service | FastAPI + PyTorch | 0.115+ |
| Database | PostgreSQL | 16 |
| ML Models | AASIST-L, ECAPA-TDNN, Silero VAD | See ai-service |
| STT | faster-whisper | base model |
| TTS (samples) | edge-tts | en-IN voices |
| WebSocket | STOMP + SockJS | @stomp/stompjs 7.3 |
| Testing | Reticle | 2.14.0 |
| Container | Docker Compose | 4 services |

---

## Environment Variables

```bash
# Backend
JWT_SECRET=your-secret-key
SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/voiceshield

# Frontend
NEXT_PUBLIC_API_URL=http://localhost:8080
NEXT_PUBLIC_WS_URL=http://localhost:8080/ws
NEXT_PUBLIC_AI_URL=http://localhost:8001

# AI Service
AI_SERVICE_PORT=8001
```

---

## License

Internal project for SIH26104. Not for distribution.

---

## Acknowledgments

- **AASIST-L** — Samsung AI Center, Cambridge
- **ECAPA-TDNN** — SpeechBrain team
- **Silero VAD** — Silero team
- **faster-whisper** — guillaumekln
- **Reticle** — reticlehq (AI verification layer)
- **shadcn/ui** — shadcn (UI components)
