/** @type {import('next').NextConfig} */
const apiBase = (
  process.env.API_INTERNAL_BASE_URL ?? "http://localhost:8080"
).replace(/\/$/, "");

const nextConfig = {
  async rewrites() {
    return [
      {
        source: "/api/v1/:path*",
        destination: `${apiBase}/api/v1/:path*`,
      },
    ];
  },
};

export default nextConfig;
