import type { Session } from "../auth/authTypes";

export type RequestResult<T> = {
  value: T;
  session: Session | null;
};

export type ProblemDocument = {
  detail?: unknown;
  code?: unknown;
  fields?: unknown;
};
