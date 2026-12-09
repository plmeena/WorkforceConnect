import { NextResponse } from "next/server";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function GET() {
  const apiBase = process.env.WORKFORCECONNECT_API_BASE_URL;
  if (!apiBase) {
    return NextResponse.json({ message: "WORKFORCECONNECT_API_BASE_URL is not configured" }, { status: 503 });
  }
  const publicApiBase = process.env.WORKFORCECONNECT_PUBLIC_API_URL || apiBase;
  const registrationId = process.env.WORKFORCECONNECT_OIDC_REGISTRATION_ID || "primary";
  if (!/^[a-z0-9][a-z0-9_-]{0,63}$/.test(registrationId)) return NextResponse.json({ message: "Invalid OIDC registration identifier" }, { status: 500 });
  return NextResponse.redirect(new URL(`/oauth2/authorization/${registrationId}`, publicApiBase));
}
