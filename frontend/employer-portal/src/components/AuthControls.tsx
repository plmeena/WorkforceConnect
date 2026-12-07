"use client";

import { signIn, signOut, useSession } from "next-auth/react";

export default function AuthControls() {
  const { data: session, status } = useSession();
  if (status === "loading") return <span className="environment" aria-live="polite">Checking session…</span>;
  if (session?.user) {
    return <div className="auth-controls"><span className="environment">{session.user.name ?? session.user.email ?? "Signed in"}</span>
      <button className="button button-secondary" onClick={() => signOut({ callbackUrl: "/login" })}>Sign out</button></div>;
  }
  return <button className="button" onClick={() => signIn("workforceconnect", { callbackUrl: "/" })}>Sign in</button>;
}
