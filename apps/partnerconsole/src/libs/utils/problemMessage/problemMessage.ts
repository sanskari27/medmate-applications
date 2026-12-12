function detailFrom(data: unknown): string | null {
  if (typeof data === "string") {
    try {
      return detailFrom(JSON.parse(data) as unknown);
    } catch {
      return null;
    }
  }
  if (typeof data === "object" && data && "detail" in data) {
    const detail = (data as { detail?: unknown }).detail;
    if (typeof detail === "string" && detail.length > 0) return detail;
  }
  return null;
}

/** The sentence a person reads: problem `detail`, a rejectWithValue string, or the caller's fallback. */
export function problemMessage(error: unknown, fallback: string): string {
  if (typeof error === "string" && error.length > 0) return error;
  if (typeof error === "object" && error && "data" in error) {
    const detail = detailFrom((error as { data?: unknown }).data);
    if (detail) return detail;
  }
  if (typeof error === "object" && error && "detail" in error) {
    const detail = (error as { detail?: unknown }).detail;
    if (typeof detail === "string" && detail.length > 0) return detail;
  }
  return fallback;
}

export function actionError(
  result: { meta?: { requestStatus?: string }; payload?: unknown },
  fallback: string,
): string | null {
  if (result.meta?.requestStatus !== "rejected") return null;
  return problemMessage(result.payload, fallback);
}
