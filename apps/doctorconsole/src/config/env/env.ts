export function apiBase(): string {
  const env = import.meta.env;
  if (env?.DEV) return "";
  const configured = env?.VITE_API_BASE_URL;
  return typeof configured === "string" ? configured.replace(/\/$/, "") : "";
}
