import {
  API_PRODUCTION_ORIGIN,
  AUTH_SESSION_CLEARED,
  AUTH_SESSION_STARTED,
} from "@/libs/constants";
import { authEndpoints } from "./apiEndpoints";

export function apiFileUrl(url: string): string {
  if (!url.startsWith("/")) return url;
  return `${apiBaseUrl()}${url}`;
}

export function apiBaseUrl(): string {
  if (import.meta.env.DEV && !import.meta.env.VITEST) return "";
  const configured = import.meta.env.VITE_API_BASE_URL;
  if (typeof configured === "string" && configured.length > 0) {
    return configured.replace(/\/$/, "");
  }
  if (import.meta.env.VITEST) return "http://127.0.0.1:8080";
  return API_PRODUCTION_ORIGIN;
}

type AuthReader = {
  getState: () => {
    auth?: {
      pinReset?: boolean;
      session?: { accessToken?: string; refreshToken?: string } | null;
    };
  };
  dispatch: (action: { type: string; payload?: unknown }) => void;
};

type SessionBody = {
  accessToken?: unknown;
  refreshToken?: unknown;
};

let appStore: AuthReader | null = null;
let refreshing: Promise<boolean> | null = null;

const refreshSkipped = new Set<string>([
  authEndpoints.sendOtp,
  authEndpoints.verifyOtp,
  authEndpoints.pin,
  authEndpoints.signOut,
  authEndpoints.refresh,
  authEndpoints.recovery,
  "/auth/admin-bootstrap",
]);

export function injectStore(store: AuthReader) {
  appStore = store;
}

export class RequestError extends Error {
  readonly status: number;
  readonly detail: string;

  constructor(status: number, detail: string) {
    super(detail);
    this.name = "RequestError";
    this.status = status;
    this.detail = detail;
  }
}

export type RequestOptions = {
  method?: string;
  body?: unknown;
  params?: Record<string, string | number | boolean | null | undefined>;
  responseType?: "json" | "blob" | "text";
  headers?: Record<string, string>;
};

function stripQuery(path: string): string {
  const query = path.indexOf("?");
  return query === -1 ? path : path.slice(0, query);
}

function isSession(value: unknown): value is { accessToken: string; refreshToken: string } {
  if (!value || typeof value !== "object") return false;
  const session = value as SessionBody;
  return typeof session.accessToken === "string" && typeof session.refreshToken === "string";
}

function resolveUrl(path: string, params?: RequestOptions["params"]): string {
  const base =
    path.startsWith("http://") || path.startsWith("https://") ? path : `${apiBaseUrl()}${path}`;
  const url = new URL(base, "http://127.0.0.1");
  if (params) {
    for (const [key, value] of Object.entries(params)) {
      if (value === undefined || value === null || value === "") continue;
      url.searchParams.set(key, String(value));
    }
  }
  if (path.startsWith("http://") || path.startsWith("https://")) return url.toString();
  if (!apiBaseUrl()) return `${url.pathname}${url.search}`;
  return url.toString();
}

function buildRequest(path: string, options: RequestOptions): Request {
  const headers = new Headers(options.headers);
  const token = appStore?.getState().auth?.session?.accessToken;
  if (token) headers.set("Authorization", `Bearer ${token}`);
  const method = options.method ?? "GET";
  let body: BodyInit | undefined;
  if (options.body instanceof FormData) {
    body = options.body;
  } else if (options.body !== undefined) {
    headers.set("Content-Type", "application/json");
    body = JSON.stringify(options.body);
  }
  if (options.responseType !== "blob" && options.responseType !== "text") {
    headers.set("Accept", "application/json");
  }
  return new Request(resolveUrl(path, options.params), { method, headers, body });
}

function mediaType(response: Response) {
  const header = response.headers.get("content-type");
  if (!header) return "";
  return header.split(";")[0].trim().toLowerCase();
}

function rawBody(type: string): "text" | "blob" | null {
  if (type === "text/csv" || type === "application/csv") return "text";
  if (
    type === "application/octet-stream" ||
    type === "application/pdf" ||
    type.startsWith("image/") ||
    type.startsWith("audio/") ||
    type.startsWith("video/")
  ) {
    return "blob";
  }
  return null;
}

function recordOf(value: unknown): Record<string, unknown> | null {
  if (!value || typeof value !== "object" || Array.isArray(value)) return null;
  return value as Record<string, unknown>;
}

function unwrapData(value: unknown): unknown {
  const record = recordOf(value);
  if (record && record.success === true && "data" in record) return record.data;
  return value;
}

function errorSentence(value: unknown): string | null {
  const record = recordOf(value);
  if (!record) return null;
  if (record.success === false && typeof record.message === "string" && record.message.length > 0) {
    return record.message;
  }
  if (typeof record.detail === "string" && record.detail.length > 0) return record.detail;
  return null;
}

function envelopeFailure(value: unknown): string | null | undefined {
  const record = recordOf(value);
  if (!record || record.success !== false) return undefined;
  if (!("data" in record) && !("code" in record)) return undefined;
  return errorSentence(value);
}

async function readDetail(response: Response): Promise<string> {
  try {
    const text = await response.text();
    if (!text) return "";
    try {
      return errorSentence(JSON.parse(text) as unknown) ?? "";
    } catch {
      return "";
    }
  } catch {
    return "";
  }
}

async function readSuccess<T>(
  response: Response,
  responseType: RequestOptions["responseType"],
): Promise<T> {
  if (responseType === "blob") return (await response.blob()) as T;
  if (responseType === "text") return (await response.text()) as T;
  const raw = rawBody(mediaType(response));
  if (raw === "text") return (await response.text()) as T;
  if (raw === "blob") return (await response.blob()) as T;
  if (response.status === 204) return undefined as T;
  const text = await response.text();
  if (!text) return undefined as T;
  try {
    const parsed = JSON.parse(text) as unknown;
    const failed = envelopeFailure(parsed);
    if (failed !== undefined) throw new RequestError(response.status, failed ?? "");
    return unwrapData(parsed) as T;
  } catch (error) {
    if (error instanceof RequestError) throw error;
    return text as T;
  }
}

async function refreshSession(): Promise<boolean> {
  const refreshToken = appStore?.getState().auth?.session?.refreshToken;
  if (!refreshToken || !appStore) {
    appStore?.dispatch({ type: AUTH_SESSION_CLEARED });
    return false;
  }
  try {
    const response = await fetch(
      new Request(resolveUrl(authEndpoints.refresh), {
        method: "POST",
        headers: { "Content-Type": "application/json", Accept: "application/json" },
        body: JSON.stringify({ refreshToken }),
      }),
    );
    const data = response.ok ? unwrapData(await response.json()) : null;
    // The person signed out, or somebody else signed in, while this was on its way. The answer
    // belongs to a session that is over. The server ends it together with the sign-out.
    if (appStore.getState().auth?.session?.refreshToken !== refreshToken) return false;
    // Only a 401 means the session is over. A busy server or a lost network must not sign staff out.
    if (response.status === 401) appStore.dispatch({ type: AUTH_SESSION_CLEARED });
    if (!isSession(data)) return false;
    const pinReset = appStore.getState().auth?.pinReset ?? false;
    appStore.dispatch({
      type: AUTH_SESSION_STARTED,
      payload: { session: data, pinReset },
    });
    return true;
  } catch {
    return false;
  }
}

export function refreshOnce(): Promise<boolean> {
  if (refreshing) return refreshing;
  refreshing = refreshSession().finally(() => {
    refreshing = null;
  });
  return refreshing;
}

export async function request<T>(
  path: string,
  options: RequestOptions = {},
  retry = true,
): Promise<T> {
  let response: Response;
  try {
    response = await fetch(buildRequest(path, options));
  } catch {
    throw new RequestError(0, "");
  }
  if (response.status === 401 && retry && !refreshSkipped.has(stripQuery(path))) {
    const refreshed = await refreshOnce();
    if (refreshed) return request<T>(path, options, false);
  }
  if (!response.ok) throw new RequestError(response.status, await readDetail(response));
  return readSuccess<T>(response, options.responseType);
}
