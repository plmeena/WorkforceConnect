import { getServerSession } from "next-auth";
import { NextRequest, NextResponse } from "next/server";
import { authOptions } from "../../../../lib/auth";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

async function proxy(request: NextRequest, context: { params: Promise<{ path: string[] }> }) {
  const method = request.method.toUpperCase();
  if (!["GET", "POST", "PUT", "PATCH", "DELETE"].includes(method)) {
    return NextResponse.json({ message: "Method not allowed" }, { status: 405 });
  }

  if (!["GET", "HEAD"].includes(method)) {
    const origin = request.headers.get("origin");
    if (!origin || origin !== new URL(request.url).origin ||
        request.headers.get("sec-fetch-site") === "cross-site") {
      return NextResponse.json({ message: "Cross-origin request rejected" }, { status: 403 });
    }
  }

  const localBypass = process.env.WORKFORCECONNECT_LOCAL_AUTH_BYPASS === "true"
    && process.env.NODE_ENV !== "production";
  if (localBypass) {
    const session = await getServerSession(authOptions);
    if (!session) return NextResponse.json({ message: "Authentication required" }, { status: 401 });
  }
  else if (!request.cookies.get("WATSESSION") && !request.cookies.get("JSESSIONID")) {
    return NextResponse.json({ message: "Authentication required" }, { status: 401 });
  }

  const { path } = await context.params;
  const apiBase = process.env.WORKFORCECONNECT_API_BASE_URL;
  if (!apiBase) return NextResponse.json({ message: "WORKFORCECONNECT_API_BASE_URL is not configured" }, { status: 503 });
  // The catch-all route already receives the complete backend path (for example, api/v1/tenants).
  const upstreamUrl = new URL(`/${path.map(encodeURIComponent).join("/")}`, apiBase);
  upstreamUrl.search = new URL(request.url).search;

  const headers = new Headers({
    Accept: request.headers.get("accept") ?? "application/json"
  });
  // Production browser sessions are created by Spring Security on api.workanytime.org.
  // The shared-domain HttpOnly cookie is forwarded server-to-server and never exposed to JS.
  const cookie = request.headers.get("cookie");
  if (cookie) headers.set("Cookie", cookie);
  const origin = request.headers.get("origin");
  if (origin) headers.set("Origin", origin);

  if (localBypass) {
    const assumedUserId = request.cookies.get("wc-local-assumed-user")?.value;
    if (assumedUserId && /^[0-9a-f-]{36}$/i.test(assumedUserId)) {
      headers.set("X-WC-Local-User-Id", assumedUserId);
    }
  }

  for (const name of ["content-type", "x-request-id", "x-xsrf-token"]) {
    const value = request.headers.get(name);
    if (value) headers.set(name, value);
  }

  const body = ["GET", "HEAD"].includes(method) ? undefined : await request.arrayBuffer();
  const upstream = await fetch(upstreamUrl, {
    method, headers, body, cache: "no-store", redirect: "manual",
    signal: AbortSignal.timeout(30_000)
  });
  const responseHeaders = new Headers();
  for (const name of ["content-type", "content-disposition", "x-request-id", "set-cookie"]) {
    const value = upstream.headers.get(name);
    if (value) responseHeaders.set(name, value);
  }
  responseHeaders.set("Cache-Control", "no-store");
  return new NextResponse(upstream.body, { status: upstream.status, headers: responseHeaders });
}

export const GET = proxy;
export const POST = proxy;
export const PUT = proxy;
export const PATCH = proxy;
export const DELETE = proxy;
