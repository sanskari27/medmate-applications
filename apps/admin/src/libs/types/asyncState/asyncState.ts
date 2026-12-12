export type AsyncStatus = "idle" | "loading" | "succeeded" | "failed";

export type AsyncState<T> = {
  data: T | null;
  status: AsyncStatus;
  error: string | null;
};

export function idle<T>(data: T | null = null): AsyncState<T> {
  return { data, status: "idle", error: null };
}

export function markPending<T>(slot: AsyncState<T>) {
  slot.status = "loading";
  slot.error = null;
}

export function markSucceeded<T>(slot: AsyncState<T>, data: T) {
  slot.status = "succeeded";
  slot.data = data;
  slot.error = null;
}

export function markFailed<T>(slot: AsyncState<T>, error: string) {
  slot.status = "failed";
  slot.error = error;
}

export function awaitingData<T>(slot: AsyncState<T>): boolean {
  return slot.data == null && slot.status !== "failed";
}
