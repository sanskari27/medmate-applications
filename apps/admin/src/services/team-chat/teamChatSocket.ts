import { apiBaseUrl } from "@/services/api";

export function teamChatSocketUrl(): string {
  const base = apiBaseUrl();
  const url = base
    ? new URL(base)
    : new URL(`${window.location.protocol}//${window.location.host}`);
  if (url.protocol === "https:") url.protocol = "wss:";
  if (url.protocol === "http:") url.protocol = "ws:";
  url.pathname = "/team-chat/stream";
  url.search = "";
  url.hash = "";
  return url.toString();
}
