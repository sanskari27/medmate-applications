function detailFrom(data: unknown): string | null {
  if (typeof data === "string") {
    const trimmed = data.trim();
    if (!trimmed) return null;
    try {
      return detailFrom(JSON.parse(trimmed) as unknown);
    } catch {
      return null;
    }
  }
  if (typeof data !== "object" || !data || Array.isArray(data)) return null;
  const record = data as { success?: unknown; message?: unknown; detail?: unknown };
  if (record.success === false && typeof record.message === "string" && record.message.length > 0) {
    return record.message;
  }
  if (typeof record.detail === "string" && record.detail.length > 0) return record.detail;
  return null;
}

export function problemMessage(error: unknown, fallback: string): string {
  if (typeof error === "string" && error.length > 0) return error;
  const direct = detailFrom(error);
  if (direct) return direct;
  if (typeof error === "object" && error && "data" in error) {
    const nested = detailFrom((error as { data?: unknown }).data);
    if (nested) return nested;
  }
  return fallback;
}
