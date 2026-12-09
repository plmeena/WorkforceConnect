import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // Amplify's Next.js adapter packages the normal Next.js build output.
  // Do not use output: "export" with the adapter deployment.
  images: { unoptimized: true },
  trailingSlash: true
};

export default nextConfig;
