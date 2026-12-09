import { NextRequest, NextResponse } from "next/server";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function POST(request: NextRequest) {
  const origin = request.headers.get("origin");
  if (!origin || origin !== new URL(request.url).origin ||
      request.headers.get("sec-fetch-site") === "cross-site") {
    return NextResponse.json({ message: "Cross-origin request rejected" }, { status: 403 });
  }
  const apiBase = process.env.WORKFORCECONNECT_API_BASE_URL;
  if (!apiBase) {
    return NextResponse.json({ message: "WORKFORCECONNECT_API_BASE_URL is not configured" }, { status: 503 });
  }
  const headers = new Headers();
  const cookie = request.headers.get("cookie");
  if (cookie) headers.set("Cookie", cookie);
  const csrfToken = request.headers.get("x-xsrf-token");
  if (csrfToken) headers.set("X-XSRF-TOKEN", csrfToken);
  const upstream = await fetch(new URL("/logout", apiBase), {
    method: "POST", headers, cache: "no-store", redirect: "manual",
    signal: AbortSignal.timeout(15_000)
  });
  if (!upstream.ok && upstream.status !== 401) {
    return NextResponse.json({ message: "Unable to end the server session" }, { status: upstream.status });
  }
  const response = NextResponse.redirect(new URL("/login", request.url), 303);
  const setCookie = upstream.headers.get("set-cookie");
  if (setCookie) response.headers.append("set-cookie", setCookie);
  const domain = process.env.SERVER_SERVLET_SESSION_COOKIE_DOMAIN;
  const cookieOptions = {
    httpOnly: true, secure: process.env.NODE_ENV === "production",
    sameSite: "lax" as const, path: "/", maxAge: 0,
    ...(domain ? { domain } : {})
  };
  response.cookies.set("WATSESSION", "", cookieOptions);
  response.cookies.set("JSESSIONID", "", cookieOptions);
  response.headers.set("Cache-Control", "no-store");
  return response;
}
