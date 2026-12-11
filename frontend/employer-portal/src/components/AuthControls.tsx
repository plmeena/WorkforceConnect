"use client";

import { signIn, signOut, useSession } from "next-auth/react";
import { useEffect, useState } from "react";

const localAuthEnabled = process.env.NEXT_PUBLIC_WORKFORCECONNECT_LOCAL_AUTH_BYPASS === "true";
const oidcProviderLabel = process.env.NEXT_PUBLIC_WORKFORCECONNECT_OIDC_PROVIDER_LABEL?.trim() || "your identity provider";

export default function AuthControls() {
  const { data: localSession, status: localStatus } = useSession();
  const [authenticated, setAuthenticated] = useState(false);
  const [checking, setChecking] = useState(!localAuthEnabled);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (localAuthEnabled) return;
    let active = true;
    fetch("/api/backend/api/v1/identity/me", { cache: "no-store" })
      .then(response => {
        if (active) setAuthenticated(response.ok);
      })
      .catch(() => {
        if (active) setAuthenticated(false);
      })
      .finally(() => {
        if (active) setChecking(false);
      });
    return () => { active = false; };
  }, []);

  if (localAuthEnabled && localStatus === "loading") {
    return <span className="environment" aria-live="polite">Checking session…</span>;
  }
  if (checking) return <span className="environment" aria-live="polite">Checking session…</span>;

  const signedIn = localAuthEnabled ? Boolean(localSession?.user) : authenticated;
  const displayName = localAuthEnabled
    ? localSession?.user?.name ?? localSession?.user?.email ?? "Local developer"
    : "Signed in securely";

  if (signedIn) {
    return <div className="auth-controls">
      <span className="environment">{displayName}</span>
      <button className="button button-secondary" disabled={busy} onClick={async () => {
        setBusy(true);
        if (localAuthEnabled) {
          await signOut({ callbackUrl: "/login" });
          return;
        }
        try {
          const csrfResponse = await fetch("/api/backend/api/v1/security/csrf", { cache: "no-store" });
          const csrf = csrfResponse.ok ? await csrfResponse.json() as { token: string } : null;
          if (!csrf?.token) throw new Error("Unable to establish secure logout token");
          await fetch("/api/auth/logout", { method: "POST", headers: { "X-XSRF-TOKEN": csrf.token } });
        } finally {
          window.location.assign("/login");
        }
      }}>Sign out</button>
    </div>;
  }

  if (localAuthEnabled) {
    return <button className="button" onClick={() => signIn("local-dev", { callbackUrl: "/" })}>
      Continue as local developer
    </button>;
  }
  return <button className="button" aria-label="Sign in" onClick={() => { window.location.assign("/api/auth/login"); }}>
    Continue with {oidcProviderLabel}
  </button>;
}
