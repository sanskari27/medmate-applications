import { apiBase } from "@/config";
import { clearSession, isSession, writeSession } from "../auth/session";
import type { Session } from "../auth/authTypes";
import type { ProblemDocument, RequestResult } from "./httpTypes";

export class ApiError extends Error {
  code: string;
  status: number;

  constructor(message: string, code: string, status: number, options?: ErrorOptions) {
    super(message, options);
    this.code = code;
    this.status = status;
  }
}

export async function request<T>(
  path: string,
  body: unknown,
  session: Session | null,
  fetchImpl: typeof fetch = fetch,
): Promise<RequestResult<T>> {
  return send(path, body, session, fetchImpl, false);
}

async function send<T>(
  path: string,
  body: unknown,
  session: Session | null,
  fetchImpl: typeof fetch,
  retried: boolean,
): Promise<RequestResult<T>> {
  const headers: Record<string, string> = {
    "content-type": "application/json",
  };
  if (session && path !== "/auth/refresh" && path !== "/auth/sign-out") {
    headers.authorization = `Bearer ${session.accessToken}`;
  }
  let response: Response;
  try {
    response = await fetchImpl(`${apiBase()}${path}`, {
      method: "POST",
      headers,
      body: JSON.stringify(body),
    });
  } catch (error) {
    throw new ApiError(offlineDetail(), "unexpected_error", 0, {
      cause: error,
    });
  }
  if (response.status === 401 && !retried && session && path !== "/auth/refresh") {
    const problem = await readProblem(response);
    if (problem.code === "access_token_expired") {
      const refreshed = await refresh(session, fetchImpl);
      writeSession(refreshed);
      return send(path, body, refreshed, fetchImpl, true);
    }
    throw new ApiError(problem.detail, problem.code, response.status);
  }
  if (!response.ok) {
    const problem = await readProblem(response);
    throw new ApiError(problem.detail, problem.code, response.status);
  }
  const value = (await response.json()) as T;
  return { value, session };
}

async function refresh(session: Session, fetchImpl: typeof fetch): Promise<Session> {
  let response: Response;
  try {
    response = await fetchImpl(`${apiBase()}/auth/refresh`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ refreshToken: session.refreshToken }),
    });
  } catch (error) {
    clearSession();
    throw new ApiError(offlineDetail(), "unexpected_error", 0, {
      cause: error,
    });
  }
  if (!response.ok) {
    clearSession();
    const problem = await readProblem(response);
    throw new ApiError(problem.detail, problem.code, response.status);
  }
  const next = (await response.json()) as Session;
  if (!isSession(next)) {
    clearSession();
    throw new ApiError(
      "Sign in again. The clinic server returned a session that could not be read.",
      "refresh_token_rejected",
      401,
    );
  }
  return next;
}

const GENERIC_DETAILS = new Set([
  "request failed",
  "something went wrong",
  "unexpected error",
  "an error occurred",
  "error",
  "bad request",
  "failed to fetch",
  "network error",
  "unknown error",
  "internal server error",
  "the request body was not accepted",
  "check the highlighted fields",
  "check this field",
]);

export function faultText(error: unknown): string {
  if (error instanceof ApiError) return error.message;
  if (error instanceof Error && !isGeneric(error.message)) {
    const text = error.message.trim();
    if (text.length > 0) return text;
  }
  return offlineDetail();
}

function offlineDetail(): string {
  return "Could not reach the clinic server. Check your connection and try again.";
}

function isGeneric(detail: string): boolean {
  return GENERIC_DETAILS.has(
    detail
      .trim()
      .replace(/[.!]+$/, "")
      .toLowerCase(),
  );
}

function statusDetail(status: number): string {
  switch (status) {
    case 400:
      return "The clinic server rejected this input. Check the fields and try again.";
    case 401:
      return "Sign in again. This session was not accepted.";
    case 403:
      return "You do not have permission for this action.";
    case 404:
      return "That record was not found.";
    case 409:
      return "This conflicts with a record that already exists.";
    case 503:
      return "The clinic server is unavailable. Try again in a moment.";
    case 0:
      return offlineDetail();
    default:
      return status >= 500
        ? "The clinic server failed while handling this request. Try again."
        : `The clinic server returned status ${status} and no explanation.`;
  }
}

function fieldSentence(fields: unknown): string {
  if (!Array.isArray(fields)) return "";
  return fields
    .map((field) => {
      if (!field || typeof field !== "object") return "";
      const detail = (field as { detail?: unknown }).detail;
      return typeof detail === "string" ? detail.trim() : "";
    })
    .filter((detail) => detail.length > 0 && !isGeneric(detail))
    .join(" ");
}

async function readProblem(response: Response): Promise<{ detail: string; code: string }> {
  try {
    const body = (await response.json()) as ProblemDocument;
    const written = typeof body.detail === "string" ? body.detail.trim() : "";
    const fields = fieldSentence(body.fields);
    const detail =
      written.length > 0 && !isGeneric(written)
        ? written
        : fields.length > 0
          ? fields
          : statusDetail(response.status);
    const code = typeof body.code === "string" ? body.code : "unexpected_error";
    return { detail, code };
  } catch {
    return { detail: statusDetail(response.status), code: "unexpected_error" };
  }
}
