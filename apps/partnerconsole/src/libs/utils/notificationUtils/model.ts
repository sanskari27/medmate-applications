export type PharmacyNotice = {
  id: string;
  type: string;
  title: string;
  body: string;
  subjectId: string | null;
  href: string;
  createdAt: string;
};

export type InboxList = {
  notifications: PharmacyNotice[];
};

export type StreamEvent =
  | { type: "notification.created"; notification: PharmacyNotice }
  | { type: "notification.cleared"; ids: string[]; all: boolean };

export function noticeWhen(value: string, now = Date.now()): string {
  const then = Date.parse(value);
  if (Number.isNaN(then)) return value;
  const minutes = Math.max(0, Math.round((now - then) / 60_000));
  if (minutes < 1) return "Just now";
  if (minutes < 60) return `${minutes} min ago`;
  const hours = Math.round(minutes / 60);
  if (hours < 24) return `${hours} hr ago`;
  const days = Math.round(hours / 24);
  return `${days} d ago`;
}

export function ctaLabel(type: string): string | null {
  if (type === "order_new") return "Open order";
  if (type === "rider_arrived" || type === "still_looking") return "Open order";
  if (type === "support_reply" || type === "support_resolved") return "Open ticket";
  if (
    type === "stock_low" ||
    type === "stock_out" ||
    type === "stock_expiring" ||
    type === "stock_expired"
  ) {
    return "Open inventory";
  }
  if (type === "payout_bank") return "Open payouts";
  return null;
}

export function parseStreamEvent(raw: string): StreamEvent | null {
  try {
    const value = JSON.parse(raw) as StreamEvent;
    if (value?.type === "notification.created" && value.notification?.id) return value;
    if (value?.type === "notification.cleared") {
      return {
        type: "notification.cleared",
        ids: Array.isArray(value.ids) ? value.ids : [],
        all: Boolean(value.all),
      };
    }
    return null;
  } catch {
    return null;
  }
}

export function readSseChunk(buffer: string): { events: string[]; rest: string } {
  const parts = buffer.split("\n\n");
  const rest = parts.pop() as string;
  const events: string[] = [];
  for (const part of parts) {
    const data = part
      .split("\n")
      .filter((line) => line.startsWith("data:"))
      .map((line) => line.slice(5).trim())
      .join("");
    if (data) events.push(data);
  }
  return { events, rest };
}
