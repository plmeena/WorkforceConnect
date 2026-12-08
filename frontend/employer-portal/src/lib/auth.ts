import type { NextAuthOptions } from "next-auth";
import type { JWT } from "next-auth/jwt";
import CredentialsProvider from "next-auth/providers/credentials";

type OIDCProfile = {
  sub: string;
  name?: string;
  preferred_username?: string;
  email?: string;
  picture?: string;
};

const localAuthEnabled = process.env.WORKFORCECONNECT_LOCAL_AUTH_BYPASS === "true";
if (localAuthEnabled && process.env.NODE_ENV === "production") {
  throw new Error("WORKFORCECONNECT_LOCAL_AUTH_BYPASS must never be enabled in production.");
}

const issuer = process.env.OIDC_ISSUER_URL?.replace(/\/$/, "");
const clientId = process.env.OIDC_CLIENT_ID;
const clientSecret = process.env.OIDC_CLIENT_SECRET;

const localProvider = CredentialsProvider({
  id: "local-dev",
  name: "Local developer",
  credentials: {},
  async authorize() {
    if (!localAuthEnabled || process.env.NODE_ENV === "production") return null;
    return { id: "local-dev-user", name: "Local Developer", email: "local-dev@workforceconnect.test" };
  }
});

const workforceConnectProvider = {
  id: "workforceconnect",
  name: "WorkforceConnect SSO",
  type: "oauth",
  wellKnown: issuer ? `${issuer}/.well-known/openid-configuration` : undefined,
  clientId,
  clientSecret,
  authorization: { params: { scope: "openid profile email" } },
  idToken: true,
  checks: ["pkce", "state"],
  profile(profile: OIDCProfile) {
    return {
      id: profile.sub,
      name: profile.name ?? profile.preferred_username ?? null,
      email: profile.email ?? null,
      image: profile.picture ?? null
    };
  }
} as unknown as NextAuthOptions["providers"][number];

if (!localAuthEnabled && (!issuer || !clientId || !clientSecret)) {
  throw new Error("OIDC_ISSUER_URL, OIDC_CLIENT_ID and OIDC_CLIENT_SECRET must be configured on the server.");
}

export const authOptions: NextAuthOptions = {
  providers: localAuthEnabled ? [localProvider] : [workforceConnectProvider],
  secret: process.env.NEXTAUTH_SECRET,
  session: { strategy: "jwt", maxAge: 8 * 60 * 60, updateAge: 15 * 60 },
  pages: { signIn: "/login" },
  callbacks: {
    async jwt({ token, account }) {
      if (account) {
        token.accessToken = account.access_token;
        token.accessTokenExpires = account.expires_at ? account.expires_at * 1000 : undefined;
      }
      if (localAuthEnabled) {
        token.sub = "local-dev-user";
        token.name = "Local Developer";
        token.email = "local-dev@workforceconnect.test";
      }
      return token as JWT;
    },
    async session({ session }) {
      // Deliberately do not expose provider access/refresh tokens to browser JavaScript.
      return session;
    }
  },
  cookies: {
    sessionToken: {
      name: process.env.NODE_ENV === "production" ? "__Secure-next-auth.session-token" : "next-auth.session-token",
      options: { httpOnly: true, sameSite: "lax", path: "/", secure: process.env.NODE_ENV === "production" }
    }
  }
};
