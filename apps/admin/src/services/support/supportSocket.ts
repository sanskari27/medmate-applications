import { apiBaseUrl } from "@/services/api";

export function supportSocketUrl(accessToken?: string): string {
  const base = apiBaseUrl();
  const url = base
    ? new URL(base)
    : new URL(`${window.location.protocol}//${window.location.host}`);
  if (url.protocol === "https:") url.protocol = "wss:";
  if (url.protocol === "http:") url.protocol = "ws:";
  url.pathname = "/support/stream";
  url.search = "";
  url.hash = "";
  if (accessToken) url.searchParams.set("accessToken", accessToken);
  return url.toString();
}
