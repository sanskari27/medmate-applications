export type RequestStatus = "idle" | "loading" | "succeeded" | "failed";

export type AsyncState<T> = {
  data: T | null;
  status: RequestStatus;
  error: string | null;
};

export function idleState<T>(data: T | null = null): AsyncState<T> {
  return { data, status: "idle", error: null };
}
