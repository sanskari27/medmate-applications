function detailFrom(data: unknown): string | null {
  if (typeof data === "string") {
    try {
      return detailFrom(JSON.parse(data) as unknown);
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

/** The sentence a person reads: an ApiResponse message, a problem detail, a rejectWithValue string, or the caller's fallback. */
export function problemMessage(error: unknown, fallback: string): string {
  if (typeof error === "string" && error.length > 0) return error;
  if (typeof error === "object" && error && "data" in error) {
    const detail = detailFrom((error as { data?: unknown }).data);
    if (detail) return detail;
  }
  const detail = detailFrom(error);
  if (detail) return detail;
  return fallback;
}

export function actionError(
  result: { meta?: { requestStatus?: string }; payload?: unknown },
  fallback: string,
): string | null {
  if (result.meta?.requestStatus !== "rejected") return null;
  return problemMessage(result.payload, fallback);
}
