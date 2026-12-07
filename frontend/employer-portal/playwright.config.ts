import { defineConfig, devices } from "@playwright/test";

const authEnv = {
  NEXTAUTH_URL: "http://127.0.0.1:3000",
  NEXTAUTH_SECRET: "ci-only-random-secret-change-before-deployment",
  OIDC_ISSUER_URL: "https://identity.example.test/realms/workforceconnect",
  OIDC_CLIENT_ID: "workforceconnect-web",
  OIDC_CLIENT_SECRET: "ci-placeholder-not-a-real-secret",
  WORKFORCECONNECT_API_BASE_URL: "http://127.0.0.1:8080"
};

export default defineConfig({
  testDir: "./tests/e2e",
  fullyParallel: true,
  reporter: "list",
  use: { ...devices["Desktop Chrome"], baseURL: "http://127.0.0.1:3000" },
  webServer: {
    command: "npm run start -- --hostname 127.0.0.1",
    url: "http://127.0.0.1:3000",
    reuseExistingServer: !process.env.CI,
    timeout: 120_000,
    env: { ...process.env, ...authEnv }
  }
});
