"use client";

import { useEffect, useState } from "react";

const enabled = process.env.NEXT_PUBLIC_WORKFORCECONNECT_LOCAL_AUTH_BYPASS === "true";

export default function LocalAssumeBanner() {
  const [label, setLabel] = useState<string | null>(null);
  const [stopping, setStopping] = useState(false);

  useEffect(() => {
    if (!enabled) return;
    let active = true;
    fetch("/api/local-assume", { cache: "no-store" })
      .then(response => response.ok ? response.json() as Promise<{ active: boolean; label?: string | null }> : null)
      .then(data => { if (active && data?.active) setLabel(data.label ?? "Selected test identity"); })
      .catch(() => undefined);
    return () => { active = false; };
  }, []);

  if (!enabled || !label) return null;

  async function stopAssuming() {
    setStopping(true);
    try {
      const response = await fetch("/api/local-assume", { method: "DELETE" });
      if (!response.ok) throw new Error("Unable to stop assume-role mode.");
      window.location.assign("/");
    } catch {
      setStopping(false);
    }
  }

  return <div className="local-assume-banner" role="status">
    <span><strong>LOCAL TEST MODE</strong> You are currently testing as <b>{label}</b>. Changes use this account's permissions and data.</span>
    <button type="button" onClick={stopAssuming} disabled={stopping}>{stopping ? "Stopping…" : "Stop assuming role"}</button>
  </div>;
}
