/** @type {import('next').NextConfig} */
const nextConfig = {
  // Photo doubts arrive as base64 JSON (<~200KB); keep body limits tight elsewhere.
  serverExternalPackages: ["mongodb", "bcryptjs"],
  poweredByHeader: false,
};
export default nextConfig;
