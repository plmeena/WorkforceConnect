export type ApiError = { message: string; status: number };

let csrfToken: string | null = null;
async function getCsrfToken(): Promise<string> {
  if (csrfToken) return csrfToken;
  const response = await fetch("/api/backend/api/v1/security/csrf", { cache: "no-store" });
  if (!response.ok) throw { message: "Unable to establish a secure session token", status: response.status } satisfies ApiError;
  const payload = await response.json() as { token: string };
  csrfToken = payload.token;
  return csrfToken;
}
export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const method = (init.method ?? "GET").toUpperCase();
  const headers = new Headers(init.headers);
  if (init.body && !headers.has("Content-Type")) headers.set("Content-Type", "application/json");
  if (!["GET", "HEAD", "OPTIONS"].includes(method)) headers.set("X-XSRF-TOKEN", await getCsrfToken());
  headers.set("Accept", "application/json");
  const response = await fetch(`/api/backend${path}`, {
    ...init,
    headers,
    cache: "no-store"
  });
  const body = await response.text();
  let parsed: unknown = null;
  if (body) {
    try { parsed = JSON.parse(body); } catch { parsed = body; }
  }
  if (!response.ok) {
    const detail = typeof parsed === "object" && parsed && "message" in parsed
      ? String((parsed as { message: unknown }).message)
      : typeof parsed === "string" ? parsed : response.statusText;
    throw { message: detail || "Request failed", status: response.status } satisfies ApiError;
  }
  return parsed as T;
}

export function recordId(value: unknown): string | undefined {
  if (!value || typeof value !== "object") return undefined;
  const record = value as Record<string, unknown>;
  for (const key of ["id", "tenantId", "employerId", "locationId", "demandId"]) {
    if (typeof record[key] === "string") return record[key] as string;
  }
  return undefined;
}
