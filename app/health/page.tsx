'use client'

import { useState, useEffect } from 'react'
import { useRouter } from 'next/navigation'
import { useAuth } from '@/lib/auth-context'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { ArrowLeft, RefreshCw } from 'lucide-react'

const API_BASE = process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8080'
const AI_BASE = process.env.NEXT_PUBLIC_AI_URL || 'http://localhost:8000'

interface HealthStatus {
  status: string
  timestamp: string
  version: string
}

interface AiHealthStatus {
  status: string
  model_version: string
  models_loaded: {
    anti_spoof: boolean
    speaker_verify: boolean
  }
  latency_ms: number
}

interface ModelVersion {
  id: string
  name: string
  task: string
  version: string
  calibrated_at: string
}

export default function HealthPage() {
  const [backendHealth, setBackendHealth] = useState<HealthStatus | null>(null)
  const [aiHealth, setAiHealth] = useState<AiHealthStatus | null>(null)
  const [modelVersions, setModelVersions] = useState<ModelVersion[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [latencyHistory, setLatencyHistory] = useState<number[]>([])
  const { token } = useAuth()
  const router = useRouter()

  const fetchHealth = async () => {
    setLoading(true)
    setError('')
    try {
      const [backendRes, aiRes] = await Promise.allSettled([
        fetch(`${API_BASE}/health`, { headers: { 'Authorization': `Bearer ${token}` } }),
        fetch(`${AI_BASE}/health`),
      ])

      if (backendRes.status === 'fulfilled' && backendRes.value.ok) {
        const data = await backendRes.value.json()
        setBackendHealth({ status: data.status || 'UP', timestamp: new Date().toISOString(), version: '1.0.0' })
      }

      if (aiRes.status === 'fulfilled' && aiRes.value.ok) {
        const data = await aiRes.value.json()
        setAiHealth(data)
        if (data.latency_ms) {
          setLatencyHistory(prev => [...prev.slice(-19), data.latency_ms])
        }
      }

      try {
        const modelsRes = await fetch(`${API_BASE}/api/health/models`, { headers: { 'Authorization': `Bearer ${token}` } })
        if (modelsRes.ok) setModelVersions(await modelsRes.json())
      } catch { /* Models endpoint may not exist */ }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Health check failed')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { if (token) fetchHealth() }, [token])

  const statusFor = (s: string) => {
    switch (s?.toUpperCase()) {
      case 'UP': return 'up'
      case 'DEGRADED': return 'degraded'
      case 'DOWN': return 'down'
      default: return 'down'
    }
  }

  const statusLabel = (s: string) => {
    switch (s?.toUpperCase()) {
      case 'UP': return 'OPERATIONAL'
      case 'DEGRADED': return 'DEGRADED'
      case 'DOWN': return 'DOWN'
      default: return 'UNKNOWN'
    }
  }

  const latencyQuality = (ms: number) => {
    if (ms < 100) return { label: 'EXCELLENT', color: 'var(--risk-low)' }
    if (ms < 300) return { label: 'GOOD', color: 'var(--risk-low)' }
    if (ms < 500) return { label: 'FAIR', color: 'var(--risk-elevated)' }
    return { label: 'SLOW', color: 'var(--risk-critical)' }
  }

  return (
    <div className="health-page">
      <div style={{ maxWidth: 800, margin: '0 auto' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 10, marginBottom: 28 }}>
          <Button variant="ghost" size="sm" onClick={() => router.push('/')} style={{ color: 'var(--muted)' }}>
            <ArrowLeft className="w-4 h-4" />
          </Button>
          <div>
            <h1 className="t-title">SYSTEM HEALTH</h1>
            <p className="t-micro" style={{ color: 'var(--muted)', marginTop: 2 }}>Service status and model information</p>
          </div>
        </div>

        {loading ? (
          <div style={{ textAlign: 'center', padding: 60, color: 'var(--muted)' }}>
            <span className="t-data-sm">Checking services...</span>
          </div>
        ) : error ? (
          <div style={{
            padding: '12px 16px',
            background: 'var(--risk-critical-bg)',
            border: '1px solid rgba(239,68,68,0.3)',
            borderRadius: 2,
            color: 'var(--crimson)',
            font: '12px var(--font-mono)',
          }}>
            {error}
          </div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
            {/* Service Cards */}
            <div className="health-grid">
              {/* Backend */}
              <div className={`health-card status-${statusFor(backendHealth?.status || '')}`}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: 12 }}>
                  <div>
                    <p className="t-micro" style={{ color: 'var(--muted-dim)', marginBottom: 4 }}>BACKEND API</p>
                    <p className="t-data-sm" style={{ color: 'var(--muted)' }}>Spring Boot · Java 21</p>
                  </div>
                  <Badge variant="outline" style={{ font: '9px var(--font-mono)' }}>
                    v{backendHealth?.version || '—'}
                  </Badge>
                </div>
                <div className="status-indicator" style={{ marginBottom: 8 }}>
                  <span className={`status-dot ${statusFor(backendHealth?.status || '')}`} />
                  <span style={{ color: 'var(--foreground)' }}>{statusLabel(backendHealth?.status || '')}</span>
                </div>
                {backendHealth?.timestamp && (
                  <p className="t-data-sm" style={{ color: 'var(--muted-dim)' }}>
                    Last checked: {new Date(backendHealth.timestamp).toLocaleTimeString()}
                  </p>
                )}
              </div>

              {/* AI Service */}
              <div className={`health-card status-${statusFor(aiHealth?.status || '')}`}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: 12 }}>
                  <div>
                    <p className="t-micro" style={{ color: 'var(--muted-dim)', marginBottom: 4 }}>AI SERVICE</p>
                    <p className="t-data-sm" style={{ color: 'var(--muted)' }}>FastAPI · Python 3.11</p>
                  </div>
                  <Badge variant="outline" style={{ font: '9px var(--font-mono)' }}>
                    {aiHealth?.model_version || '—'}
                  </Badge>
                </div>
                <div className="status-indicator" style={{ marginBottom: 8 }}>
                  <span className={`status-dot ${statusFor(aiHealth?.status || '')}`} />
                  <span style={{ color: 'var(--foreground)' }}>{statusLabel(aiHealth?.status || '')}</span>
                </div>
                {aiHealth?.latency_ms !== undefined && (
                  <div style={{ display: 'flex', alignItems: 'baseline', gap: 8, marginTop: 8 }}>
                    <span className="t-data" style={{ color: 'var(--foreground)' }}>{aiHealth.latency_ms}ms</span>
                    <span className="t-micro" style={{ color: latencyQuality(aiHealth.latency_ms).color }}>
                      {latencyQuality(aiHealth.latency_ms).label}
                    </span>
                  </div>
                )}
              </div>
            </div>

            {/* Latency Sparkline */}
            {latencyHistory.length > 1 && (
              <div className="health-card" style={{ gridColumn: '1 / -1' }}>
                <p className="t-micro" style={{ color: 'var(--muted-dim)', marginBottom: 12 }}>LATENCY HISTORY</p>
                <div style={{ display: 'flex', alignItems: 'flex-end', gap: 3, height: 48 }}>
                  {latencyHistory.map((ms, i) => {
                    const maxMs = Math.max(...latencyHistory, 1)
                    const height = Math.max(4, (ms / maxMs) * 44)
                    const q = latencyQuality(ms)
                    return (
                      <div key={i} style={{
                        flex: 1,
                        height: `${height}px`,
                        background: q.color,
                        borderRadius: 1,
                        opacity: 0.7,
                        transition: 'height 250ms ease',
                      }} title={`${ms}ms`} />
                    )
                  })}
                </div>
              </div>
            )}

            {/* Model Status */}
            {aiHealth?.models_loaded && (
              <div className="health-card">
                <p className="t-micro" style={{ color: 'var(--muted-dim)', marginBottom: 12 }}>LOADED MODELS</p>
                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 16 }}>
                  <div>
                    <div className="status-indicator" style={{ marginBottom: 6 }}>
                      <span className={`status-dot ${aiHealth.models_loaded.anti_spoof ? 'up' : 'down'}`} />
                      <span style={{ color: 'var(--foreground)', fontSize: 12 }}>Anti-Spoof (AASIST-L)</span>
                    </div>
                    <p className="t-data-sm" style={{ color: 'var(--muted-dim)' }}>
                      {aiHealth.models_loaded.anti_spoof ? '85,306 params · EER 0.83%' : 'Not loaded'}
                    </p>
                  </div>
                  <div>
                    <div className="status-indicator" style={{ marginBottom: 6 }}>
                      <span className={`status-dot ${aiHealth.models_loaded.speaker_verify ? 'up' : 'down'}`} />
                      <span style={{ color: 'var(--foreground)', fontSize: 12 }}>Speaker Verify (ECAPA-TDNN)</span>
                    </div>
                    <p className="t-data-sm" style={{ color: 'var(--muted-dim)' }}>
                      {aiHealth.models_loaded.speaker_verify ? '192-dim embeddings · VoxCeleb' : 'Not loaded'}
                    </p>
                  </div>
                </div>
              </div>
            )}

            {/* Model Versions */}
            {modelVersions.length > 0 && (
              <div className="health-card">
                <p className="t-micro" style={{ color: 'var(--muted-dim)', marginBottom: 12 }}>MODEL VERSIONS</p>
                <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                  {modelVersions.map(model => (
                    <div key={model.id} style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      padding: '10px 12px',
                      background: 'var(--panel-2)',
                      border: '1px solid var(--border)',
                      borderRadius: 2,
                    }}>
                      <div>
                        <p style={{ fontSize: 12, color: 'var(--foreground)' }}>{model.name}</p>
                        <p className="t-data-sm" style={{ color: 'var(--muted-dim)' }}>{model.task}</p>
                      </div>
                      <div style={{ textAlign: 'right' }}>
                        <Badge variant="outline" style={{ font: '9px var(--font-mono)' }}>{model.version}</Badge>
                        <p className="t-data-sm" style={{ color: 'var(--muted-dim)', marginTop: 3 }}>
                          {model.calibrated_at ? new Date(model.calibrated_at).toLocaleDateString() : '—'}
                        </p>
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            )}

            {/* Refresh */}
            <div style={{ display: 'flex', justifyContent: 'center' }}>
              <Button variant="outline" onClick={fetchHealth} disabled={loading}>
                <RefreshCw data-icon="inline-start" /> REFRESH
              </Button>
            </div>
          </div>
        )}
      </div>
    </div>
  )
}
