import type { NextAuthOptions } from "next-auth";
import type { OAuthConfig } from "next-auth/providers";
import type { JWT } from "next-auth/jwt";

type OIDCProfile = {
  sub: string;
  name?: string;
  preferred_username?: string;
  email?: string;
  picture?: string;
};

const issuer = process.env.OIDC_ISSUER_URL?.replace(/\/$/, "");
const clientId = process.env.OIDC_CLIENT_ID;
const clientSecret = process.env.OIDC_CLIENT_SECRET;

if (!issuer || !clientId || !clientSecret) {
  throw new Error("OIDC_ISSUER_URL, OIDC_CLIENT_ID and OIDC_CLIENT_SECRET must be configured on the server.");
}

const workforceConnectProvider: OAuthConfig<OIDCProfile> = {
  id: "workforceconnect",
  name: "WorkforceConnect SSO",
  type: "oauth",
  wellKnown: `${issuer}/.well-known/openid-configuration`,
  clientId,
  clientSecret,
  authorization: { params: { scope: "openid profile email" } },
  idToken: true,
  checks: ["pkce", "state"],
  profile(profile) {
    return {
      id: profile.sub,
      name: profile.name ?? profile.preferred_username ?? null,
      email: profile.email ?? null,
      image: profile.picture ?? null
    };
  }
};

export const authOptions: NextAuthOptions = {
  providers: [workforceConnectProvider],
  secret: process.env.NEXTAUTH_SECRET,
  session: { strategy: "jwt", maxAge: 8 * 60 * 60, updateAge: 15 * 60 },
  pages: { signIn: "/login" },
  callbacks: {
    async jwt({ token, account }) {
      if (account) {
        token.accessToken = account.access_token;
        token.accessTokenExpires = account.expires_at ? account.expires_at * 1000 : undefined;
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
