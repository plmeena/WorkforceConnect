import { NextResponse } from "next/server";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function GET() {
  const apiBase = process.env.WORKFORCECONNECT_API_BASE_URL;
  if (!apiBase) {
    return NextResponse.json({ message: "WORKFORCECONNECT_API_BASE_URL is not configured" }, { status: 503 });
  }
  return NextResponse.redirect(new URL("/oauth2/authorization/google", apiBase));
}
