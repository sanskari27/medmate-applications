export type AsyncStatus = "idle" | "loading" | "succeeded" | "failed";

export type AsyncState<T> = {
  data: T | null;
  status: AsyncStatus;
  error: string | null;
};

export function idle<T>(data: T | null = null): AsyncState<T> {
  return { data, status: "idle", error: null };
}

/** First load shows as loading. A refetch keeps the rows already on screen. */
export function beginList<T>(state: AsyncState<T>) {
  if (state.data == null) state.status = "loading";
  state.error = null;
}

export function beginTask<T>(state: AsyncState<T>) {
  state.status = "loading";
  state.error = null;
}

export function succeed<T>(state: AsyncState<T>, data: T) {
  state.data = data;
  state.status = "succeeded";
  state.error = null;
}

export function succeedTask<T>(state: AsyncState<T>) {
  state.status = "succeeded";
  state.error = null;
}

export function fail<T>(state: AsyncState<T>, error: string) {
  state.status = "failed";
  state.error = error;
}

/** Matches the flags screens used to read from a query result. */
export function asyncView<T>(state: AsyncState<T>) {
  return {
    data: state.data,
    error: state.error,
    isLoading: state.status === "loading",
    isFetching: state.status === "loading",
    isError: state.status === "failed",
  };
}

export function rejectedText(payload: unknown, fallback: string) {
  return typeof payload === "string" && payload.length > 0 ? payload : fallback;
}
