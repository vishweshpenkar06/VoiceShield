'use client'

import { useState, useEffect } from 'react'
import { useRouter } from 'next/navigation'
import { useAuth } from '@/lib/auth-context'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { ArrowLeft, Save, RefreshCw } from 'lucide-react'

const API_BASE = process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8080'

interface PolicyData {
  id: string
  version: number
  weights: Record<string, number>
  thresholds: Record<string, number>
  isActive: boolean
}

const WEIGHT_KEYS = [
  { key: 'synthetic', label: 'SYNTHETIC', color: '#10b981', description: 'AI-generated voice detection' },
  { key: 'identity', label: 'IDENTITY', color: '#38bdf8', description: 'Voice impersonation detection' },
  { key: 'replay', label: 'REPLAY', color: '#a78bfa', description: 'Recording replay detection' },
  { key: 'intent', label: 'INTENT', color: '#f59e0b', description: 'Social engineering language' },
  { key: 'context', label: 'CONTEXT', color: '#f97316', description: 'Origin and request history' },
]

const THRESHOLD_KEYS = [
  { key: 'monitor', label: 'MONITOR', color: 'var(--risk-guarded)', description: 'Score above this triggers monitoring' },
  { key: 'warn', label: 'WARN', color: 'var(--risk-elevated)', description: 'Score above this triggers warning' },
  { key: 'verify', label: 'VERIFY', color: 'var(--risk-high)', description: 'Score above this triggers verification' },
  { key: 'block', label: 'BLOCK', color: 'var(--risk-critical)', description: 'Score above this triggers blocking' },
]

export default function AdminPage() {
  const [policy, setPolicy] = useState<PolicyData | null>(null)
  const [weights, setWeights] = useState<Record<string, number>>({})
  const [thresholds, setThresholds] = useState<Record<string, number>>({})
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const { token, user } = useAuth()
  const router = useRouter()

  const fetchPolicy = async () => {
    setLoading(true)
    setError('')
    try {
      const res = await fetch(`${API_BASE}/api/policies`, {
        headers: { 'Authorization': `Bearer ${token}` },
      })
      if (!res.ok) throw new Error('Failed to fetch policy')
      const data = await res.json()
      setPolicy(data)
      setWeights(data.weights)
      setThresholds(data.thresholds)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load policy')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { if (token) fetchPolicy() }, [token])

  const handleSave = async () => {
    setSaving(true)
    setError('')
    setSuccess('')
    try {
      const res = await fetch(`${API_BASE}/api/policies`, {
        method: 'PUT',
        headers: {
          'Authorization': `Bearer ${token}`,
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({ weights, thresholds }),
      })
      if (!res.ok) {
        const body = await res.json()
        throw new Error(body?.error?.message || 'Failed to save policy')
      }
      const data = await res.json()
      setPolicy(data)
      setSuccess('Policy saved successfully')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to save')
    } finally {
      setSaving(false)
    }
  }

  const updateWeight = (key: string, value: number) => {
    setWeights(prev => ({ ...prev, [key]: Math.round(value * 100) / 100 }))
  }

  const updateThreshold = (key: string, value: number) => {
    setThresholds(prev => ({ ...prev, [key]: value }))
  }

  const weightSum = Object.values(weights).reduce((a, b) => a + b, 0)
  const weightSumPct = (weightSum * 100).toFixed(0)
  const weightValid = Math.abs(weightSum - 1.0) < 0.01

  if (loading) {
    return (
      <div className="admin-page">
        <div style={{ textAlign: 'center', padding: 60, color: 'var(--muted)' }}>
          <span className="t-data-sm">Loading policy...</span>
        </div>
      </div>
    )
  }

  return (
    <div className="admin-page">
      <div style={{ maxWidth: 900, margin: '0 auto' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 10, marginBottom: 28 }}>
          <Button variant="ghost" size="sm" onClick={() => router.push('/')} style={{ color: 'var(--muted)' }}>
            <ArrowLeft className="w-4 h-4" />
          </Button>
          <div>
            <h1 className="t-title">POLICY CONFIGURATION</h1>
            <p className="t-micro" style={{ color: 'var(--muted)', marginTop: 2 }}>Adjust risk fusion weights and decision thresholds</p>
          </div>
          {user?.role === 'ADMIN' && <Badge className="ml-auto" style={{ font: '9px var(--font-mono)' }}>ADMIN</Badge>}
        </div>

        <div className="admin-grid">
          {/* ── Weights Panel ── */}
          <div className="admin-panel">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: 16 }}>
              <div>
                <h2 className="t-heading">RISK FUSION WEIGHTS</h2>
                <p className="t-micro" style={{ color: 'var(--muted-dim)', marginTop: 2 }}>Must sum to 1.0</p>
              </div>
              <Badge variant="outline" style={{
                font: '10px var(--font-mono)',
                color: weightValid ? 'var(--risk-low)' : 'var(--crimson)',
                borderColor: weightValid ? 'rgba(34,197,94,0.3)' : 'rgba(239,68,68,0.3)',
              }}>
                {weightSumPct}%
              </Badge>
            </div>

            {/* Stacked weight bar */}
            <div className="weight-bar">
              {WEIGHT_KEYS.map(({ key, color }) => (
                <div key={key} style={{
                  width: `${((weights[key] || 0) / Math.max(weightSum, 0.01)) * 100}%`,
                  background: color,
                }} />
              ))}
            </div>

            <div className="space-y-4" style={{ marginTop: 16 }}>
              {WEIGHT_KEYS.map(({ key, label, color, description }) => (
                <div key={key}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'baseline', marginBottom: 4 }}>
                    <label style={{ fontSize: 12, color: 'var(--foreground)', display: 'flex', alignItems: 'center', gap: 6 }}>
                      <span style={{ width: 8, height: 8, borderRadius: 2, background: color, display: 'inline-block' }} />
                      {label}
                    </label>
                    <span className="t-data" style={{ color: 'var(--foreground)' }}>
                      {((weights[key] || 0) * 100).toFixed(0)}%
                    </span>
                  </div>
                  <input
                    type="range"
                    min="0"
                    max="1"
                    step="0.01"
                    value={weights[key] || 0}
                    onChange={e => updateWeight(key, parseFloat(e.target.value))}
                  />
                  <p className="t-data-sm" style={{ color: 'var(--muted-dim)', marginTop: 3 }}>{description}</p>
                </div>
              ))}
            </div>
          </div>

          {/* ── Thresholds Panel ── */}
          <div className="admin-panel">
            <div style={{ marginBottom: 16 }}>
              <h2 className="t-heading">DECISION THRESHOLDS</h2>
              <p className="t-micro" style={{ color: 'var(--muted-dim)', marginTop: 2 }}>Risk score boundaries</p>
            </div>

            {/* Threshold visualization */}
            <div style={{
              height: 40,
              background: 'var(--panel-3)',
              border: '1px solid var(--border)',
              borderRadius: 2,
              position: 'relative',
              margin: '12px 0 20px',
              overflow: 'hidden',
            }}>
              {/* Gradient fill */}
              <div style={{
                position: 'absolute',
                top: 0, bottom: 0, left: 0,
                width: `${Math.min(100, (thresholds.block || 85))}%`,
                background: 'linear-gradient(90deg, var(--risk-low-bg) 0%, var(--risk-guarded-bg) 25%, var(--risk-elevated-bg) 50%, var(--risk-high-bg) 75%, var(--risk-critical-bg) 100%)',
              }} />
              {/* Markers */}
              {THRESHOLD_KEYS.map(({ key, color, label }) => (
                <div key={key} style={{
                  position: 'absolute',
                  top: 0, bottom: 0,
                  left: `${thresholds[key] || 0}%`,
                  width: 2,
                  background: color,
                  zIndex: 2,
                }}>
                  <span style={{
                    position: 'absolute',
                    top: -16,
                    left: '50%',
                    transform: 'translateX(-50%)',
                    font: '8px var(--font-mono)',
                    color,
                    whiteSpace: 'nowrap',
                    letterSpacing: '0.06em',
                  }}>{label}</span>
                </div>
              ))}
              {/* Score line */}
              <div style={{
                position: 'absolute',
                top: 0, bottom: 0,
                left: '50%',
                width: 1,
                background: 'var(--foreground)',
                opacity: 0.4,
              }} />
            </div>

            <div className="space-y-4">
              {THRESHOLD_KEYS.map(({ key, label, color, description }) => (
                <div key={key}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'baseline', marginBottom: 4 }}>
                    <label style={{ fontSize: 12, color: 'var(--foreground)', display: 'flex', alignItems: 'center', gap: 6 }}>
                      <span style={{ width: 8, height: 8, borderRadius: 2, background: color, display: 'inline-block' }} />
                      {label}
                    </label>
                    <span className="t-data" style={{ color: 'var(--foreground)' }}>
                      ≥ {thresholds[key] || 0}
                    </span>
                  </div>
                  <input
                    type="range"
                    min="0"
                    max="100"
                    step="1"
                    value={thresholds[key] || 0}
                    onChange={e => updateThreshold(key, parseInt(e.target.value))}
                  />
                  <p className="t-data-sm" style={{ color: 'var(--muted-dim)', marginTop: 3 }}>{description}</p>
                </div>
              ))}
            </div>
          </div>
        </div>

        {/* ── Policy Info Bar ── */}
        <div style={{
          marginTop: 16,
          padding: '12px 16px',
          background: 'var(--panel)',
          border: '1px solid var(--border)',
          borderRadius: 2,
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
        }}>
          <div style={{ display: 'flex', gap: 24 }}>
            <span className="t-data-sm" style={{ color: 'var(--muted)' }}>
              POLICY <span style={{ color: 'var(--foreground)' }}>{policy?.id?.slice(0, 8) || 'N/A'}</span>
            </span>
            <span className="t-data-sm" style={{ color: 'var(--muted)' }}>
              VERSION <span style={{ color: 'var(--foreground)' }}>{policy?.version || 'N/A'}</span>
            </span>
          </div>
          <Badge style={{
            font: '9px var(--font-mono)',
            background: policy?.isActive ? 'var(--risk-low-bg)' : 'var(--panel-2)',
            color: policy?.isActive ? 'var(--risk-low)' : 'var(--muted)',
            borderColor: policy?.isActive ? 'rgba(34,197,94,0.3)' : 'var(--border)',
          }}>
            {policy?.isActive ? 'ACTIVE' : 'INACTIVE'}
          </Badge>
        </div>

        {/* ── Actions ── */}
        <div style={{ marginTop: 16, display: 'flex', gap: 8 }}>
          <Button variant="outline" onClick={fetchPolicy} disabled={loading}>
            <RefreshCw data-icon="inline-start" /> RELOAD
          </Button>
          <Button onClick={handleSave} disabled={saving || user?.role !== 'ADMIN'}>
            <Save data-icon="inline-start" /> {saving ? 'SAVING...' : 'SAVE POLICY'}
          </Button>
        </div>

        {error && (
          <div style={{
            marginTop: 12,
            padding: '10px 12px',
            background: 'var(--risk-critical-bg)',
            border: '1px solid rgba(239,68,68,0.3)',
            borderRadius: 2,
            color: 'var(--crimson)',
            font: '12px var(--font-mono)',
          }}>
            {error}
          </div>
        )}

        {success && (
          <div style={{
            marginTop: 12,
            padding: '10px 12px',
            background: 'var(--risk-low-bg)',
            border: '1px solid rgba(34,197,94,0.3)',
            borderRadius: 2,
            color: 'var(--risk-low)',
            font: '12px var(--font-mono)',
          }}>
            {success}
          </div>
        )}
      </div>
    </div>
  )
}
