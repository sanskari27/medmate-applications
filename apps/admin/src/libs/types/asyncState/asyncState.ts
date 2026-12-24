export type AsyncStatus = "idle" | "loading" | "succeeded" | "failed";

export type AsyncState<T> = {
  data: T | null;
  status: AsyncStatus;
  error: string | null;
  /** What the data was asked with, see argKey. Data of another record or filter is not shown. */
  key?: string;
  /** What the newest request asks for, see argKey. */
  asked?: string;
  /** When the data arrived, in milliseconds. */
  loadedAt?: number;
  /** The newest request. A late answer to an older one is dropped. */
  requestId?: string;
};

/** One text for one request argument. */
export function argKey(arg: unknown): string {
  return JSON.stringify(arg) ?? "";
}

export function idle<T>(data: T | null = null): AsyncState<T> {
  return { data, status: "idle", error: null };
}

export function markPending<T>(slot: AsyncState<T>, requestId?: string, asked?: string) {
  // Another try of the same request keeps the error on screen until the answer comes.
  if (asked === undefined || slot.asked !== asked) slot.error = null;
  slot.status = "loading";
  slot.requestId = requestId;
  slot.asked = asked;
}

export function markSucceeded<T>(
  slot: AsyncState<T>,
  data: T,
  from: { key?: string; loadedAt?: number } = {},
) {
  slot.status = "succeeded";
  slot.data = data;
  slot.error = null;
  slot.key = from.key;
  slot.loadedAt = from.loadedAt;
}

export function markFailed<T>(slot: AsyncState<T>, error: string) {
  slot.status = "failed";
  slot.error = error;
}

/**
 * Puts the record that a saved action answers with on the screen.
 * A late answer about a record that the person already left changes nothing.
 */
export function showRecord<T>(slot: AsyncState<T>, id: string, data: T) {
  // Both: the slot can ask for this record again while it still holds the one between.
  if (slot.asked !== argKey(id) || slot.key !== slot.asked) return;
  slot.data = data;
  slot.status = "succeeded";
  slot.error = null;
}
