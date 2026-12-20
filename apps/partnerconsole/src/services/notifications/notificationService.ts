import { apiBaseUrl } from "@/config/env";
import { accessToken, refreshSession, request } from "@/services/http";
import {
  parseStreamEvent,
  readSseChunk,
  type InboxList,
  type StreamEvent,
} from "@/libs/utils/notificationUtils";

export function listNotifications() {
  return request<InboxList>("/pharmacy/notifications");
}

export function clearNotification(id: string) {
  return request<null>(`/pharmacy/notifications/${id}`, { method: "DELETE" });
}

export function clearAllNotifications() {
  return request<null>("/pharmacy/notifications", { method: "DELETE" });
}

export function notificationStreamUrl() {
  const base = apiBaseUrl();
  return `${base}/pharmacy/notifications/stream`;
}

export async function openNotificationStream(
  token: string,
  onEvent: (event: StreamEvent) => void,
  signal: AbortSignal,
): Promise<void> {
  let response = await fetch(notificationStreamUrl(), {
    headers: { Accept: "text/event-stream", Authorization: `Bearer ${token}` },
    signal,
  });
  if (response.status === 401) {
    const refreshed = await refreshSession();
    if (!refreshed) throw new Error("Could not open notifications");
    const next = accessToken() ?? token;
    response = await fetch(notificationStreamUrl(), {
      headers: { Accept: "text/event-stream", Authorization: `Bearer ${next}` },
      signal,
    });
  }
  if (!response.ok || !response.body) throw new Error("Could not open notifications");
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  while (!signal.aborted) {
    const chunk = await reader.read();
    if (chunk.done) break;
    buffer += decoder.decode(chunk.value, { stream: true });
    const parsed = readSseChunk(buffer);
    buffer = parsed.rest;
    for (const data of parsed.events) {
      const event = parseStreamEvent(data);
      if (event) onEvent(event);
    }
  }
}
