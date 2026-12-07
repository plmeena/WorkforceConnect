import type { NextAuthOptions } from "next-auth";
import type { JWT } from "next-auth/jwt";
import OIDCProvider from "next-auth/providers/oidc";

const issuer = process.env.OIDC_ISSUER_URL;
const clientId = process.env.OIDC_CLIENT_ID;
const clientSecret = process.env.OIDC_CLIENT_SECRET;

if (!issuer || !clientId || !clientSecret) {
  throw new Error("OIDC_ISSUER_URL, OIDC_CLIENT_ID and OIDC_CLIENT_SECRET must be configured on the server.");
}

export const authOptions: NextAuthOptions = {
  providers: [
    OIDCProvider({
      id: "workforceconnect",
      name: "WorkforceConnect SSO",
      issuer,
      clientId,
      clientSecret,
      authorization: { params: { scope: "openid profile email" } },
      checks: ["pkce", "state"]
    })
  ],
  secret: process.env.NEXTAUTH_SECRET,
  session: { strategy: "jwt", maxAge: 8 * 60 * 60, updateAge: 15 * 60 },
  pages: { signIn: "/login" },
  callbacks: {
    async jwt({ token, account }) {
      if (account) {
        token.accessToken = account.access_token;
        token.accessTokenExpires = account.expires_at ? account.expires_at * 1000 : undefined;
        token.refreshToken = account.refresh_token;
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
