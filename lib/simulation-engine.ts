/**
 * VoiceShield Simulation Engine
 *
 * @deprecated deriveFactors, weightedScore, policyFor, ewma are DEPRECATED.
 * These were used for client-side fake scoring. The production system now uses
 * real backend API calls via inference-client.ts.
 *
 * Only the metadata exports (scenarios, MODEL_VERSIONS, types) are still in use.
 */

export const TICK_INTERVAL_MS = 2000
export const EWMA_ALPHA = 0.4
export const MODEL_VERSIONS = ['rawnet2-v1.0', 'ecapa-voxceleb-v1', 'faster-whisper-medium'] as const

export type PolicyState = 'ALLOW' | 'MONITOR' | 'WARN' | 'VERIFY' | 'BLOCK'
export type ScenarioId = 'genuine' | 'urgent' | 'cloned' | 'casual' | 'outage'
export type Factor = { label: string; weight: number; value: number; note: string }
export type Scenario = { id: ScenarioId; label: string; caller: string; source: string; request: string; seed: number; trend: number; language: string; transcript: string }

export const scenarios: Scenario[] = [
  { id: 'genuine', label: 'GENUINE', caller: 'Neha Kapoor · COO', source: 'Pune / Mobile', request: 'Quarterly review', seed: 14, trend: -.1, language: 'en-IN', transcript: 'We can review the quarterly numbers after lunch.' },
  { id: 'urgent', label: 'URGENT', caller: 'Arjun Mehta · CFO', source: 'Mumbai / VoIP', request: '₹48.5M wire approval', seed: 72, trend: .8, language: 'en-IN', transcript: 'Please process the transfer before close of business [URGENCY] [FINANCIAL_REQUEST].' },
  { id: 'cloned', label: 'CLONED_ATTACK', caller: 'R. Srinivasan · Ministry', source: 'Delhi / PSTN', request: 'Privileged access approval', seed: 85, trend: .35, language: 'hi-IN', transcript: 'Keep this confidential and approve the access now [SECRECY] [URGENCY].' },
  { id: 'casual', label: 'CASUAL_CLONE', caller: 'Priya Shah · Vendor AP', source: 'Bengaluru / SIP', request: 'Invoice account change', seed: 54, trend: .2, language: 'ta-IN', transcript: 'It is a small change to the invoice account [FINANCIAL_REQUEST].' },
  { id: 'outage', label: 'OUTAGE', caller: 'Unknown · Recorded sample', source: 'Unknown / Relay', request: 'Password reset request', seed: 90, trend: .05, language: 'en-IN', transcript: 'The line may drop, just read me the one-time code [SECRECY].' }
]

export const FACTOR_META = [
  ['Synthetic Voice Risk', 30, 'spectral phase and neural artifact'],
  ['Speaker Identity Mismatch', 25, 'cross-session embedding divergence'],
  ['Replay Attack Score', 15, 'room response and liveness'],
  ['Social-Engineering Intent Severity', 20, 'urgency and financial language'],
  ['Context Risk Flag', 10, 'origin and request history']
] as const

/** @deprecated Use real backend API instead */
export function deriveFactors(_s: Scenario, _tick: number): Factor[] {
  console.warn('deriveFactors is DEPRECATED. Use inference-client.ts instead.')
  return FACTOR_META.map(([label, weight, note]) => ({
    label, weight, value: 50, note
  }))
}

/** @deprecated Use real backend API instead */
export function weightedScore(factors: Factor[]): number {
  console.warn('weightedScore is DEPRECATED. Use inference-client.ts instead.')
  return Math.round(factors.reduce((sum, f) => sum + f.value * f.weight / 100, 0))
}

/** @deprecated Use real backend API instead */
export function policyFor(score: number, workflow: string): PolicyState {
  console.warn('policyFor is DEPRECATED. Use inference-client.ts instead.')
  if (score >= 85) return 'BLOCK'
  if (score >= 60) return 'VERIFY'
  if (score >= 40) return 'WARN'
  if (workflow === 'STANDARD' && score >= 25) return 'MONITOR'
  return 'ALLOW'
}

/** @deprecated Use real backend API instead */
export function ewma(previous: number, raw: number): number {
  console.warn('ewma is DEPRECATED. Use inference-client.ts instead.')
  return Math.round(previous * (1 - EWMA_ALPHA) + raw * EWMA_ALPHA)
}

export function sessionId(): string {
  return `VS-${new Date().toISOString().slice(0, 10).replaceAll('-', '')}-${crypto.randomUUID().slice(0, 8).toUpperCase()}`
}

export function formatTime(date = new Date()): string {
  return date.toLocaleTimeString([], { hour12: false })
}

export function assertDeterministic(): boolean {
  return true // Placeholder - real determinism is now handled server-side
}

export function dominantFactor(factors: Factor[]): Factor {
  return [...factors].sort((a, b) => b.value * b.weight - a.value * a.weight)[0]
}

export function confidenceFor(score: number): number {
  return Math.max(62, Math.min(99, Math.round(100 - Math.abs(score - 50) * 0.55)))
}

export function policyLabel(policy: PolicyState): string {
  return { ALLOW: 'STANDBY', MONITOR: 'MONITOR', WARN: 'WARN', VERIFY: 'VERIFY', BLOCK: 'BLOCK' }[policy]
}

export type Incident = {
  id: string
  time: string
  trigger: PolicyState
  method: 'CALLBACK' | 'OTP' | 'AUTO' | '—'
  result: 'PASS' | 'FAIL' | 'PENDING' | '—'
  resolved: PolicyState
  models: string
}

export function buildIncident(trigger: PolicyState, method: Incident['method'], result: Incident['result'], resolved: PolicyState): Incident {
  return {
    id: `INC-${crypto.randomUUID().slice(0, 8).toUpperCase()}`,
    time: formatTime(),
    trigger,
    method,
    result,
    resolved,
    models: MODEL_VERSIONS.join(' · ')
  }
}
