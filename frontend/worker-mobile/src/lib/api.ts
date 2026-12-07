import * as SecureStore from "expo-secure-store";
const API_BASE = process.env.EXPO_PUBLIC_API_BASE_URL;
export async function getAccessToken() { return SecureStore.getItemAsync("wc_access_token"); }
export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const token = await getAccessToken();
  if (!token) throw new Error("Please sign in to continue.");
  if (!API_BASE) throw new Error("EXPO_PUBLIC_API_BASE_URL is not configured.");
  const response = await fetch(`${API_BASE.replace(/\/$/, "")}${path}`, {
    ...init, headers: { Accept:"application/json", ...(init.body ? {"Content-Type":"application/json"} : {}), Authorization:`Bearer ${token}`, ...init.headers }
  });
  const text = await response.text();
  let result: unknown = null;
  if (text) { try { result = JSON.parse(text); } catch { result = text; } }
  if (!response.ok) {
    const message = typeof result === "object" && result && "message" in result ? String((result as {message:unknown}).message) : String(result || response.statusText);
    throw new Error(message);
  }
  return result as T;
}
