import { NextRequest, NextResponse } from "next/server";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

const enabled = process.env.WORKFORCECONNECT_LOCAL_AUTH_BYPASS === "true"
  && process.env.NODE_ENV !== "production";

function rejectCrossOrigin(request: NextRequest) {
  const origin = request.headers.get("origin");
  return !origin || origin !== new URL(request.url).origin
    || request.headers.get("sec-fetch-site") === "cross-site";
}

function unavailable() {
  return NextResponse.json({ message: "Local assume-role is available only in local development." }, { status: 404 });
}

export async function GET(request: NextRequest) {
  if (!enabled) return unavailable();
  const userId = request.cookies.get("wc-local-assumed-user")?.value;
  const label = request.cookies.get("wc-local-assumed-label")?.value;
  const contextType = request.cookies.get("wc-local-assumed-context")?.value;
  const tenantId = request.cookies.get("wc-local-assumed-tenant")?.value;
  return NextResponse.json({ active: Boolean(userId), userId: userId ?? null, label: label ?? null, contextType: contextType ?? null, tenantId: tenantId ?? null },
    { headers: { "Cache-Control": "no-store" } });
}

export async function POST(request: NextRequest) {
  if (!enabled) return unavailable();
  if (rejectCrossOrigin(request)) return NextResponse.json({ message: "Cross-origin request rejected" }, { status: 403 });

  let input: { userId?: string; contextType?: string; tenantId?: string | null; label?: string };
  try { input = await request.json(); } catch { return NextResponse.json({ message: "Invalid request body" }, { status: 400 }); }
  if (!input.userId || !/^[0-9a-f-]{36}$/i.test(input.userId)
      || !["EMPLOYER", "WORKER"].includes(input.contextType ?? "")) {
    return NextResponse.json({ message: "Select an existing employer or worker identity." }, { status: 400 });
  }

  const apiBase = process.env.WORKFORCECONNECT_API_BASE_URL;
  if (!apiBase) return NextResponse.json({ message: "Backend API URL is not configured." }, { status: 503 });
  try {
    // This request intentionally carries no assumed-user header: the backend sees the local admin.
    const response = await fetch(new URL("/api/v1/admin/assumable-identities", apiBase), {
      headers: { Accept: "application/json" }, cache: "no-store", signal: AbortSignal.timeout(10000)
    });
    if (!response.ok) return NextResponse.json({ message: "Platform-admin verification failed. Stop assuming a role and retry from the admin workspace." }, { status: response.status });
    const identities = await response.json() as Array<{ userId: string; contextType: string; displayName?: string; email?: string; tenantId?: string; tenantName?: string; role?: string }>;
    const target = identities.find(item => item.userId === input.userId && item.contextType === input.contextType
      && (input.contextType === "WORKER" || (item.tenantId ?? null) === (input.tenantId ?? null)));
    if (!target) return NextResponse.json({ message: "That identity is not an active employer or worker account." }, { status: 404 });

    const label = [target.contextType === "EMPLOYER" ? "Employer" : "Worker",
      target.displayName ?? target.email ?? target.userId,
      target.tenantName, target.role].filter(Boolean).join(" · ");
    const result = NextResponse.json({ active: true, label }, { headers: { "Cache-Control": "no-store" } });
    result.cookies.set("wc-local-assumed-user", target.userId, {
      httpOnly: true, sameSite: "strict", secure: false, path: "/", maxAge: 30 * 60
    });
    result.cookies.set("wc-local-assumed-label", label, {
      httpOnly: true, sameSite: "strict", secure: false, path: "/", maxAge: 30 * 60
    });
    result.cookies.set("wc-local-assumed-context", target.contextType, {
      httpOnly: true, sameSite: "strict", secure: false, path: "/", maxAge: 30 * 60
    });
    if (target.tenantId) result.cookies.set("wc-local-assumed-tenant", target.tenantId, {
      httpOnly: true, sameSite: "strict", secure: false, path: "/", maxAge: 30 * 60
    });
    return result;
  } catch {
    return NextResponse.json({ message: "Unable to verify the selected identity against the local backend." }, { status: 502 });
  }
}

export async function DELETE(request: NextRequest) {
  if (!enabled) return unavailable();
  if (rejectCrossOrigin(request)) return NextResponse.json({ message: "Cross-origin request rejected" }, { status: 403 });
  const result = NextResponse.json({ active: false }, { headers: { "Cache-Control": "no-store" } });
  result.cookies.set("wc-local-assumed-user", "", { httpOnly: true, sameSite: "strict", secure: false, path: "/", maxAge: 0 });
  result.cookies.set("wc-local-assumed-label", "", { httpOnly: true, sameSite: "strict", secure: false, path: "/", maxAge: 0 });
  result.cookies.set("wc-local-assumed-context", "", { httpOnly: true, sameSite: "strict", secure: false, path: "/", maxAge: 0 });
  result.cookies.set("wc-local-assumed-tenant", "", { httpOnly: true, sameSite: "strict", secure: false, path: "/", maxAge: 0 });
  return result;
}
