import { API_PRODUCTION_ORIGIN } from "@/libs/constants";

export function apiFileUrl(url: string): string {
  if (!url.startsWith("/")) return url;
  const base = apiBaseUrl();
  return base ? `${base}${url}` : url;
}

export function apiBaseUrl(): string {
  if (import.meta.env.DEV && !import.meta.env.VITEST) return "";
  const configured = import.meta.env.VITE_API_BASE_URL;
  if (typeof configured === "string" && configured.length > 0) {
    return configured.replace(/\/$/, "");
  }
  if (import.meta.env.VITEST) return "http://127.0.0.1:8080";
  return API_PRODUCTION_ORIGIN;
}
