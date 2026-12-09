import type { NextAuthOptions } from "next-auth";
import CredentialsProvider from "next-auth/providers/credentials";

const localAuthEnabled = process.env.WORKFORCECONNECT_LOCAL_AUTH_BYPASS === "true";
if (localAuthEnabled && process.env.NODE_ENV === "production") {
  throw new Error("WORKFORCECONNECT_LOCAL_AUTH_BYPASS must never be enabled in production.");
}

const localProvider = CredentialsProvider({
  id: "local-dev",
  name: "Local developer",
  credentials: {},
  async authorize() {
    if (!localAuthEnabled || process.env.NODE_ENV === "production") return null;
    return { id: "local-dev-user", name: "Local Developer", email: "local-dev@workforceconnect.test" };
  }
});

/**
 * NextAuth is retained only for the isolated local-development identity shortcut.
 * Production authentication is performed by Spring Security OAuth2 Client / OIDC.
 */
export const authOptions: NextAuthOptions = {
  providers: localAuthEnabled ? [localProvider] : [],
  secret: process.env.NEXTAUTH_SECRET,
  session: { strategy: "jwt", maxAge: 8 * 60 * 60, updateAge: 15 * 60 },
  pages: { signIn: "/login" }
};
