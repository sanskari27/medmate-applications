import { apiBaseUrl } from "@/config/env";
import { AUTH_SESSION_CLEARED, AUTH_SESSION_STARTED } from "@/libs/constants";
import type { Session } from "@/libs/types";
import { authEndpoints } from "./endpoints";
import { RequestError } from "./requestError";

type AuthView = {
  auth?: {
    pinReset?: boolean;
    session?: { accessToken?: string; refreshToken?: string } | null;
  };
};

type StoreLike = {
  getState: () => AuthView;
  dispatch: (action: { type: string; payload?: unknown }) => void;
};

const refreshSkipped = new Set<string>([
  authEndpoints.sendOtp,
  authEndpoints.verifyOtp,
  authEndpoints.pin,
  authEndpoints.signOut,
  authEndpoints.refresh,
  "/auth/admin-bootstrap",
]);

let injected: StoreLike | null = null;
let refreshing: Promise<boolean> | null = null;

export function injectStore(store: StoreLike) {
  injected = store;
}

export type RequestOptions = {
  method?: string;
  body?: unknown;
  headers?: HeadersInit;
  signal?: AbortSignal;
  responseType?: "json" | "text" | "blob";
};

function resolveUrl(path: string) {
  const base = apiBaseUrl();
  if (!base) return path;
  return `${base}${path.startsWith("/") ? path : `/${path}`}`;
}

function pathOnly(path: string) {
  const query = path.indexOf("?");
  return query === -1 ? path : path.slice(0, query);
}

function isSession(value: unknown): value is Session {
  if (!value || typeof value !== "object") return false;
  const session = value as { accessToken?: unknown; refreshToken?: unknown };
  return typeof session.accessToken === "string" && typeof session.refreshToken === "string";
}

function encodeBody(body: unknown, headers: Headers): BodyInit | undefined {
  if (body === undefined) return undefined;
  if (typeof FormData !== "undefined" && body instanceof FormData) return body;
  if (typeof Blob !== "undefined" && body instanceof Blob) return body;
  if (typeof body === "string") return body;
  if (!headers.has("Content-Type")) headers.set("Content-Type", "application/json");
  return JSON.stringify(body);
}

async function send(
  path: string,
  method: string,
  body: BodyInit | undefined,
  headers: Headers,
  signal: AbortSignal | undefined,
  authed: boolean,
) {
  const next = new Headers(headers);
  if (authed) {
    const token = injected?.getState().auth?.session?.accessToken;
    if (token) next.set("Authorization", `Bearer ${token}`);
  }
  return fetch(resolveUrl(path), { method, body, headers: next, signal });
}

async function readDetail(response: Response) {
  const text = await response.text();
  if (!text) return null;
  try {
    const parsed = JSON.parse(text) as { detail?: unknown };
    if (typeof parsed.detail === "string" && parsed.detail.length > 0) return parsed.detail;
  } catch {
    return null;
  }
  return null;
}

async function readSuccess<T>(response: Response, responseType: "json" | "text" | "blob") {
  if (responseType === "blob") return (await response.blob()) as T;
  if (responseType === "text") return (await response.text()) as T;
  if (response.status === 204) return undefined as T;
  const text = await response.text();
  if (!text) return undefined as T;
  return JSON.parse(text) as T;
}

async function refreshSession() {
  const store = injected;
  const refreshToken = store?.getState().auth?.session?.refreshToken;
  if (!store || !refreshToken) {
    store?.dispatch({ type: AUTH_SESSION_CLEARED });
    return false;
  }
  try {
    const response = await send(
      authEndpoints.refresh,
      "POST",
      JSON.stringify({ refreshToken }),
      new Headers({ "Content-Type": "application/json" }),
      undefined,
      false,
    );
    if (!response.ok) {
      store.dispatch({ type: AUTH_SESSION_CLEARED });
      return false;
    }
    const data: unknown = await response.json();
    if (!isSession(data)) {
      store.dispatch({ type: AUTH_SESSION_CLEARED });
      return false;
    }
    const pinReset = store.getState().auth?.pinReset ?? false;
    store.dispatch({
      type: AUTH_SESSION_STARTED,
      payload: { session: data, pinReset },
    });
    return true;
  } catch {
    store.dispatch({ type: AUTH_SESSION_CLEARED });
    return false;
  }
}

function refreshOnce() {
  const current = refreshing;
  if (current) return current;
  const next = refreshSession().finally(() => {
    refreshing = null;
  });
  refreshing = next;
  return next;
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const method = options.method ?? "GET";
  const headers = new Headers(options.headers);
  const body = encodeBody(options.body, headers);
  const responseType = options.responseType ?? "json";
  let response = await send(path, method, body, headers, options.signal, true);
  if (response.status === 401 && !refreshSkipped.has(pathOnly(path))) {
    const refreshed = await refreshOnce();
    if (refreshed) {
      response = await send(path, method, body, headers, options.signal, true);
    }
  }
  if (!response.ok) throw new RequestError(response.status, await readDetail(response));
  return readSuccess<T>(response, responseType);
}
