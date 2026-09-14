'use client'

import { useState } from 'react'
import { useRouter } from 'next/navigation'
import { useAuth } from '@/lib/auth-context'
import { Button } from '@/components/ui/button'

export default function LoginPage() {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  const { login } = useAuth()
  const router = useRouter()

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    setError('')
    setLoading(true)
    try {
      await login(email, password)
      router.push('/')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Login failed')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="login-page">
      <div className="login-card">
        <div className="mb-8">
          <h1 className="t-title" style={{ color: 'var(--foreground)' }}>VOICESHIELD</h1>
          <p className="t-micro" style={{ color: 'var(--muted)', marginTop: 4 }}>SIH26104 // Operator Access</p>
        </div>

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className="t-micro" style={{ color: 'var(--muted)', display: 'block', marginBottom: 6 }}>EMAIL</label>
            <input
              type="email"
              value={email}
              onChange={e => setEmail(e.target.value)}
              className="login-input"
              placeholder="admin@voiceshield.local"
              required
            />
          </div>

          <div>
            <label className="t-micro" style={{ color: 'var(--muted)', display: 'block', marginBottom: 6 }}>PASSWORD</label>
            <input
              type="password"
              value={password}
              onChange={e => setPassword(e.target.value)}
              className="login-input"
              placeholder="••••••••"
              required
            />
          </div>

          {error && (
            <div style={{
              padding: '10px 12px',
              background: 'var(--risk-critical-bg)',
              border: '1px solid rgba(239, 68, 68, 0.3)',
              borderRadius: 2,
              color: 'var(--crimson)',
              font: '12px var(--font-mono)',
            }}>
              {error}
            </div>
          )}

          <Button type="submit" className="w-full" disabled={loading}>
            {loading ? 'AUTHENTICATING...' : 'LOGIN'}
          </Button>
        </form>

        <div style={{
          marginTop: 24,
          padding: '12px',
          background: 'var(--panel-2)',
          border: '1px solid var(--border)',
          borderRadius: 2,
        }}>
          <p className="t-micro" style={{ color: 'var(--muted)', marginBottom: 6 }}>DEMO CREDENTIALS</p>
          <p className="t-data-sm" style={{ color: 'var(--foreground)' }}>admin@voiceshield.local / admin123</p>
          <p className="t-data-sm" style={{ color: 'var(--muted)', marginTop: 2 }}>operator@voiceshield.local / operator123</p>
        </div>
      </div>
    </div>
  )
}
