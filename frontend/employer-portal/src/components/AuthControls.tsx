"use client";

import { signIn, signOut, useSession } from "next-auth/react";
import { useEffect, useState } from "react";

const localAuthEnabled = process.env.NEXT_PUBLIC_WORKFORCECONNECT_LOCAL_AUTH_BYPASS === "true";

function readCookie(name: string): string | null {
  const prefix = `${name}=`;
  const entry = document.cookie.split("; ").find(value => value.startsWith(prefix));
  if (!entry) return null;
  const value = entry.slice(prefix.length);
  try { return decodeURIComponent(value); } catch { return value; }
}

export default function AuthControls() {
  const { data: localSession, status: localStatus } = useSession();
  const [authenticated, setAuthenticated] = useState(false);
  const [checking, setChecking] = useState(!localAuthEnabled);
  const [busy, setBusy] = useState(false);
  const [logoutError, setLogoutError] = useState<string | null>(null);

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
      <div>
        <button className="button button-secondary" disabled={busy} onClick={async () => {
          setBusy(true);
          setLogoutError(null);
          if (localAuthEnabled) {
            await signOut({ callbackUrl: "/login" });
            return;
          }
          try {
            let csrfToken: string | null = null;
            const csrfResponse = await fetch("/api/backend/api/v1/security/csrf", {
              cache: "no-store",
              credentials: "same-origin"
            });
            if (csrfResponse.ok) {
              const payload = await csrfResponse.json().catch(() => null) as { token?: string } | null;
              csrfToken = payload?.token ?? null;
            }
            // CookieCsrfTokenRepository exposes XSRF-TOKEN to the browser as a fallback.
            csrfToken = csrfToken ?? readCookie("XSRF-TOKEN");
            if (!csrfToken) {
              throw new Error("Could not obtain the security token required to sign out. Please refresh and try again.");
            }

            const response = await fetch("/api/auth/logout", {
              method: "POST",
              credentials: "same-origin",
              headers: { "X-XSRF-TOKEN": csrfToken }
            });
            if (!response.ok) {
              throw new Error(`Sign out failed (HTTP ${response.status}). Please try again.`);
            }
            window.location.assign("/login");
          } catch (error) {
            setLogoutError(error instanceof Error ? error.message : "Sign out failed. Please try again.");
            setBusy(false);
          }
        }}>Sign out</button>
        {logoutError && <p className="hint" role="alert">{logoutError}</p>}
      </div>
    </div>;
  }

  if (localAuthEnabled) {
    return <button className="button" onClick={() => signIn("local-dev", { callbackUrl: "/" })}>
      Continue as local developer
    </button>;
  }
  return <button className="button" aria-label="Sign in" onClick={() => { window.location.assign("/api/auth/login"); }}>
    Continue with Google
  </button>;
}
