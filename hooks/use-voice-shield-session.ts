'use client'
import { useCallback, useEffect, useRef, useState } from 'react'
import { scenarios, MODEL_VERSIONS, type PolicyState, type ScenarioId, type Incident, type Factor, formatTime } from '@/lib/simulation-engine'
import { inferenceClient, type InferenceResult } from '@/lib/inference-client'
import { connectWs, subscribeToCall } from '@/lib/ws-client'

const CHUNK_DURATION_S = 3

export function useVoiceShieldSession() {
  const [scenarioId, setScenarioId] = useState<ScenarioId>('urgent')
  const [tick, setTick] = useState(0)
  const [running, setRunning] = useState(false)
  const [paused, setPaused] = useState(false)
  const [locked, setLocked] = useState(false)
  const [operatorId, setOperatorId] = useState('AK-042')
  const [workflow, setWorkflow] = useState('HIGH-VALUE TRANSACTION')
  const [modal, setModal] = useState(false)
  const [modalMethod, setModalMethod] = useState<'CALLBACK' | 'OTP'>('CALLBACK')
  const [incidents, setIncidents] = useState<Incident[]>([])

  const callIdRef = useRef<string | null>(null)
  const tickTimerRef = useRef<ReturnType<typeof setInterval> | null>(null)
  const audioBufferRef = useRef<ArrayBuffer | null>(null)
  const chunkOffsetRef = useRef<number>(0)
  const wsUnsubRef = useRef<(() => void) | null>(null)

  // Real risk state from backend
  const [riskScore, setRiskScore] = useState(0)
  const [riskScoreSmoothed, setRiskScoreSmoothed] = useState(0)
  const [factors, setFactors] = useState<Factor[]>([])
  const [policyAction, setPolicyAction] = useState<PolicyState>('ALLOW')
  const [degraded, setDegraded] = useState(false)
  const [explanation, setExplanation] = useState('')

  const scenario = scenarios.find(s => s.id === scenarioId) ?? scenarios[0]
  const raw = riskScore
  const score = locked ? 100 : riskScoreSmoothed

  // Build factor display from real backend data
  const buildFactors = (result: InferenceResult): Factor[] => {
    const f = result.factors
    return [
      { label: 'Synthetic Voice Risk', weight: 30, value: f.synthetic.score, note: 'spectral phase and neural artifact' },
      { label: 'Speaker Identity Mismatch', weight: 25, value: f.identityMismatch.score, note: 'cross-session embedding divergence' },
      { label: 'Replay Attack Score', weight: 15, value: f.replay.score, note: 'room response and liveness' },
      { label: 'Social-Engineering Intent Severity', weight: 20, value: f.socialEngineering.score, note: 'urgency and financial language' },
      { label: 'Context Risk Flag', weight: 10, value: f.context.score, note: 'origin and request history' },
    ]
  }

  // Map policy action string to PolicyState type
  const mapPolicyAction = (action: string): PolicyState => {
    const upper = action.toUpperCase()
    if (upper === 'ESCALATE' || upper === 'BLOCK') return 'BLOCK'
    if (upper === 'VERIFY') return 'VERIFY'
    if (upper === 'WARN') return 'WARN'
    if (upper === 'MONITOR') return 'MONITOR'
    return 'ALLOW'
  }

  const addIncident = useCallback((next: Incident) => setIncidents(old => [next, ...old]), [])

  // Poll risk endpoint while running
  const pollRisk = useCallback(async () => {
    if (!callIdRef.current) return
    try {
      const result = await inferenceClient.getRisk(callIdRef.current)
      setRiskScore(result.riskScore)
      setRiskScoreSmoothed(result.riskScoreSmoothed)
      setFactors(buildFactors(result))
      const mapped = mapPolicyAction(result.policyAction)
      setPolicyAction(mapped)
      setExplanation(result.explanation || '')
      setDegraded(false)
    } catch (e) {
      console.error('Risk poll failed:', e)
      setDegraded(true)
    }
  }, [])

  // Upload an audio chunk from the sample file, segmented into windows
  const uploadChunk = useCallback(async (callId: string) => {
    try {
      // Load audio buffer once, then slice into segments
      if (!audioBufferRef.current) {
        const audioUrl = `/samples/${scenarioId}.wav`
        console.log(`[VoiceShield] Loading audio file: ${audioUrl} for scenario: ${scenarioId}`)
        const resp = await fetch(audioUrl)
        const audioBlob = await resp.blob()
        audioBufferRef.current = await audioBlob.arrayBuffer()
        chunkOffsetRef.current = 0
        console.log(`[VoiceShield] Loaded ${audioBufferRef.current.byteLength} bytes from ${audioUrl}`)
      }

      const buffer = audioBufferRef.current
      const bytesPerSecond = 16000 * 2 // 16kHz, 16-bit mono
      const chunkBytes = CHUNK_DURATION_S * bytesPerSecond
      const startByte = chunkOffsetRef.current
      const endByte = Math.min(startByte + chunkBytes, buffer.byteLength)

      if (startByte >= buffer.byteLength) {
        // Loop back to beginning for continuous streaming
        chunkOffsetRef.current = 0
        return
      }

      const chunk = buffer.slice(startByte, endByte)
      chunkOffsetRef.current = endByte

      const result = await inferenceClient.analyzeChunk(callId, chunk)
      setRiskScore(result.riskScore)
      setRiskScoreSmoothed(result.riskScoreSmoothed)
      setFactors(buildFactors(result))
      const mapped = mapPolicyAction(result.policyAction)
      setPolicyAction(mapped)
      setExplanation(result.explanation || '')
      setDegraded(false)
    } catch (e) {
      console.error('Chunk upload failed:', e)
      setDegraded(true)
    }
  }, [scenarioId])

  // WebSocket risk handler
  const onRiskMessage = useCallback((data: {
    riskScore: number;
    riskScoreSmoothed: number;
    riskLevel: string;
    policyAction: string;
    degraded: boolean;
  }) => {
    setRiskScore(data.riskScore)
    setRiskScoreSmoothed(data.riskScoreSmoothed)
    setDegraded(data.degraded)
    const mapped = mapPolicyAction(data.policyAction)
    setPolicyAction(mapped)
  }, [])

  // WebSocket transcript handler
  const onTranscriptMessage = useCallback((_data: {
    chunkSeq: number;
    text: string;
    language: string;
    confidence: number;
  }) => {
    // Transcript segments are available via getTranscript() if needed
  }, [])

  // WebSocket alert handler
  const onAlertMessage = useCallback((data: {
    policyAction: string;
    riskScore: number;
    riskScoreSmoothed: number;
    degraded: boolean;
  }) => {
    const mapped = mapPolicyAction(data.policyAction)
    if (mapped === 'BLOCK' || mapped === 'VERIFY') {
      addIncident(buildIncidentFromPolicy(data.policyAction, 'AUTO', 'PENDING', mapped))
    }
  }, [addIncident])

  // Start the session
  const start = useCallback(async () => {
    try {
      connectWs()
      const { callId } = await inferenceClient.createCall(scenarioId)
      callIdRef.current = callId
      setRunning(true)
      setPaused(false)
      setLocked(false)
      setTick(0)
      setRiskScore(0)
      setRiskScoreSmoothed(0)
      setDegraded(false)
      setIncidents([])
      setPolicyAction('ALLOW')
      setFactors([])
      audioBufferRef.current = null
      chunkOffsetRef.current = 0

      // Subscribe to WebSocket topics for this call
      if (wsUnsubRef.current) wsUnsubRef.current()
      wsUnsubRef.current = subscribeToCall(callId, onRiskMessage, onTranscriptMessage, onAlertMessage)

      // Upload first chunk immediately
      await uploadChunk(callId)
    } catch (e) {
      console.error('Failed to create call:', e)
    }
  }, [scenarioId, uploadChunk, onRiskMessage, onTranscriptMessage, onAlertMessage])

  // Chunk upload timer (risk updates arrive via WebSocket, no polling needed)
  useEffect(() => {
    if (!running || paused || locked || !callIdRef.current) {
      return
    }
    const timer = setInterval(() => {
      uploadChunk(callIdRef.current!)
    }, 3000)
    return () => {
      clearInterval(timer)
    }
  }, [running, paused, locked, uploadChunk])

  // Tick timer for session duration display
  useEffect(() => {
    if (!running || paused || locked) {
      if (tickTimerRef.current) clearInterval(tickTimerRef.current)
      return
    }
    tickTimerRef.current = setInterval(() => {
      setTick(t => t + 1)
    }, 3000)
    return () => {
      if (tickTimerRef.current) clearInterval(tickTimerRef.current)
    }
  }, [running, paused, locked])

  // Auto-verify when score >= 60
  useEffect(() => {
    if (running && score >= 60 && !modal && !locked) {
      setModal(true)
      setPaused(true)
      addIncident(buildIncidentFromPolicy('VERIFY', 'AUTO', 'PENDING', policyAction))
    }
  }, [score, running, modal, locked, policyAction, addIncident])

  // Switch scenario
  const switchScenario = (id: ScenarioId) => {
    if (wsUnsubRef.current) { wsUnsubRef.current(); wsUnsubRef.current = null }
    setScenarioId(id)
    setTick(0)
    setRiskScore(0)
    setRiskScoreSmoothed(0)
    setRunning(false)
    setPaused(false)
    setLocked(false)
    setModal(false)
    callIdRef.current = null
    setDegraded(false)
    audioBufferRef.current = null
    chunkOffsetRef.current = 0
  }

  // Verify action
  const verify = (result: 'PASS' | 'FAIL') => {
    const resolved = result === 'PASS' ? 'ALLOW' : 'BLOCK'
    addIncident(buildIncidentFromPolicy('VERIFY', modalMethod, result, resolved))
    setModal(false)
    if (result === 'FAIL') {
      setLocked(true)
      setRunning(false)
    } else {
      setRiskScoreSmoothed(Math.min(35, score))
      setPaused(false)
    }
  }

  // Pause toggle
  const pause = () => setPaused(p => !p)

  // Stop
  const stop = () => {
    setRunning(false)
    setPaused(false)
    if (wsUnsubRef.current) { wsUnsubRef.current(); wsUnsubRef.current = null }
    if (tickTimerRef.current) clearInterval(tickTimerRef.current)
  }

  // Flag
  const flag = () => addIncident(buildIncidentFromPolicy(policyAction, 'AUTO', 'PENDING', policyAction))

  return {
    scenario, scenarioId, switchScenario,
    tick, running, paused, locked,
    operatorId, setOperatorId,
    workflow, setWorkflow,
    factors, raw, score, policy: policyAction,
    history: [], // Will be populated by the UI from risk assessments
    incidents, modal, modalMethod,
    setModal, setModalMethod,
    start, verify, pause, stop, flag,
    degraded, explanation,
  }
}

function buildIncidentFromPolicy(
  trigger: string, method: Incident['method'], result: Incident['result'], resolved: string
): Incident {
  return {
    id: `INC-${crypto.randomUUID().slice(0, 8).toUpperCase()}`,
    time: formatTime(),
    trigger: resolved as PolicyState,
    method,
    result,
    resolved: resolved as PolicyState,
    models: MODEL_VERSIONS.join(' · '),
  }
}

export type VoiceShieldSession = ReturnType<typeof useVoiceShieldSession>
export { formatTime }
