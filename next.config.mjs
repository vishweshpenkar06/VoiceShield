import { withReticle } from '@reticlehq/next';
/** @type {import('next').NextConfig} */
const nextConfig = {
  output: 'standalone',
  async headers() { return [{ source: '/(.*)', headers: [{ key: 'X-Content-Type-Options', value: 'nosniff' }, { key: 'Referrer-Policy', value: 'strict-origin-when-cross-origin' }, { key: 'Permissions-Policy', value: 'camera=(), microphone=(), geolocation=()' }] }] },
  images: {
    unoptimized: true,
  },
}

export default withReticle(nextConfig
)