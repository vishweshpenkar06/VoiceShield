'use client'

import { useState } from 'react'
import { useRouter } from 'next/navigation'
import { useAuth } from '@/lib/auth-context'
import { Button } from '@/components/ui/button'
import { ShieldCheck } from 'lucide-react'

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
    <div className="min-h-screen flex items-center justify-center bg-[#080c14]">
      <div className="w-full max-w-md p-8 bg-[#0f172a] border border-[#26344a] rounded-lg">
        <div className="flex items-center gap-3 mb-8">
          <ShieldCheck className="w-8 h-8 text-emerald-500" />
          <div>
            <h1 className="text-xl font-bold text-white">VOICESHIELD</h1>
            <p className="text-xs text-slate-400">SIH26104 // Secure Login</p>
          </div>
        </div>

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className="block text-xs text-slate-400 mb-1">EMAIL</label>
            <input
              type="email"
              value={email}
              onChange={e => setEmail(e.target.value)}
              className="w-full px-3 py-2 bg-[#1e293b] border border-[#26344a] rounded text-white text-sm focus:outline-none focus:border-emerald-500"
              placeholder="admin@voiceshield.local"
              required
            />
          </div>

          <div>
            <label className="block text-xs text-slate-400 mb-1">PASSWORD</label>
            <input
              type="password"
              value={password}
              onChange={e => setPassword(e.target.value)}
              className="w-full px-3 py-2 bg-[#1e293b] border border-[#26344a] rounded text-white text-sm focus:outline-none focus:border-emerald-500"
              placeholder="••••••••"
              required
            />
          </div>

          {error && (
            <div className="p-3 bg-red-900/30 border border-red-700 rounded text-red-400 text-sm">
              {error}
            </div>
          )}

          <Button
            type="submit"
            className="w-full"
            disabled={loading}
          >
            {loading ? 'AUTHENTICATING...' : 'LOGIN'}
          </Button>
        </form>

        <div className="mt-6 p-3 bg-[#1e293b] rounded text-xs text-slate-400">
          <p className="font-medium text-slate-300 mb-1">Demo Credentials:</p>
          <p>Admin: admin@voiceshield.local / admin123</p>
          <p>Operator: operator@voiceshield.local / operator123</p>
        </div>
      </div>
    </div>
  )
}
