export type ApiError = { message: string; status: number };

export async function api<T>(
  path: string,
  token: string,
  init: RequestInit = {}
): Promise<T> {
  const baseUrl = (process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080").replace(/\/$/, "");
  const response = await fetch(`${baseUrl}${path}`, {
    ...init,
    headers: {
      Accept: "application/json",
      "Content-Type": "application/json",
      Authorization: `Bearer ${token}`,
      ...init.headers
    },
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
