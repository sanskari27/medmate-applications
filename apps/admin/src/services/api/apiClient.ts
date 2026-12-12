import {
  API_PRODUCTION_ORIGIN,
  AUTH_SESSION_CLEARED,
  AUTH_SESSION_STARTED,
} from "@/libs/constants";
import { authEndpoints } from "./apiEndpoints";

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
  const headers = new Headers();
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

async function readDetail(response: Response): Promise<string> {
  try {
    const text = await response.text();
    if (!text) return "";
    try {
      const parsed = JSON.parse(text) as { detail?: unknown };
      if (typeof parsed.detail === "string") return parsed.detail;
    } catch {
      return "";
    }
  } catch {
    return "";
  }
  return "";
}

async function readSuccess<T>(
  response: Response,
  responseType: RequestOptions["responseType"],
): Promise<T> {
  if (responseType === "blob") return (await response.blob()) as T;
  if (responseType === "text") return (await response.text()) as T;
  if (response.status === 204) return undefined as T;
  const text = await response.text();
  if (!text) return undefined as T;
  try {
    return JSON.parse(text) as T;
  } catch {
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
    if (!response.ok) {
      appStore.dispatch({ type: AUTH_SESSION_CLEARED });
      return false;
    }
    const data: unknown = await response.json();
    if (!isSession(data)) {
      appStore.dispatch({ type: AUTH_SESSION_CLEARED });
      return false;
    }
    const pinReset = appStore.getState().auth?.pinReset ?? false;
    appStore.dispatch({
      type: AUTH_SESSION_STARTED,
      payload: { session: data, pinReset },
    });
    return true;
  } catch {
    appStore.dispatch({ type: AUTH_SESSION_CLEARED });
    return false;
  }
}

function refreshOnce(): Promise<boolean> {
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
