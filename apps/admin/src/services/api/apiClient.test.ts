import { configureStore } from "@reduxjs/toolkit";
import { afterEach, describe, expect, it, vi } from "vitest";
import { authInitialState, authReducer } from "@/store/slices/auth";
import { apiBaseUrl, apiFileUrl, injectStore, request, RequestError } from "@/services/api";
import { AUTH_SESSION_CLEARED, AUTH_SESSION_STARTED } from "@/libs/constants";
import type { Session } from "@/libs/types";

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "admin",
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: null,
    pharmacyRole: "owner",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

const rotated: Session = {
  ...session,
  accessToken: "next-access",
  refreshToken: "next-refresh",
};

type Seen = { url: string; authorization: string | null; body: unknown };

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function asRequest(input: RequestInfo | URL): Request {
  return input instanceof Request ? input : new Request(input);
}

function flush() {
  return new Promise((resolve) => setTimeout(resolve, 0));
}

function makeStore(pinReset = false) {
  const store = configureStore({
    reducer: { auth: authReducer },
    preloadedState: { auth: { ...authInitialState, session, pinReset } },
  });
  injectStore(store);
  return store;
}

afterEach(() => {
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

describe("request", () => {
  it("refreshes once and retries with the new access token", async () => {
    const seen: Seen[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const request = asRequest(input);
        const body = request.method === "POST" ? await request.clone().json() : null;
        seen.push({ url: request.url, authorization: request.headers.get("Authorization"), body });
        if (request.url.includes("/auth/refresh")) return json(rotated);
        if (seen.filter((call) => call.url.includes("/ping")).length === 1) {
          return json({ title: "Unauthorized" }, 401);
        }
        return json({ ok: true });
      }),
    );

    const store = makeStore(true);
    const result = await request<{ ok: boolean }>("/ping", { method: "POST", body: { ok: true } });

    const refresh = seen.filter((call) => call.url.includes("/auth/refresh"));
    const pings = seen.filter((call) => call.url.includes("/ping"));
    expect(refresh).toHaveLength(1);
    expect(refresh[0]?.authorization).toBeNull();
    expect(refresh[0]?.body).toEqual({ refreshToken: "refresh" });
    expect(pings.map((call) => call.authorization)).toEqual([
      "Bearer access",
      "Bearer next-access",
    ]);
    expect(result).toEqual({ ok: true });
    expect(store.getState().auth.session?.refreshToken).toBe("next-refresh");
    expect(store.getState().auth.pinReset).toBe(true);
  });

  it("shares one refresh across overlapping 401s", async () => {
    let pingCalls = 0;
    let refreshCalls = 0;
    let releaseFirstAttempts = () => {};
    let releaseRefresh = () => {};
    const firstAttempts = new Promise<void>((resolve) => {
      releaseFirstAttempts = resolve;
    });
    const refreshHeld = new Promise<void>((resolve) => {
      releaseRefresh = resolve;
    });

    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const request = asRequest(input);
        if (request.url.includes("/auth/refresh")) {
          refreshCalls += 1;
          await refreshHeld;
          return json(rotated);
        }
        pingCalls += 1;
        if (pingCalls <= 2) {
          await firstAttempts;
          return json({ title: "Unauthorized" }, 401);
        }
        return json({ ok: true });
      }),
    );

    makeStore();
    const first = request("/ping/a", { method: "POST", body: { ok: true } });
    const second = request("/ping/b", { method: "POST", body: { ok: true } });
    try {
      await flush();
      expect(pingCalls).toBe(2);
      releaseFirstAttempts();
      await flush();
      expect(refreshCalls).toBe(1);
      releaseRefresh();
      const [left, right] = await Promise.all([first, second]);
      expect(refreshCalls).toBe(1);
      expect(pingCalls).toBe(4);
      expect(left).toEqual({ ok: true });
      expect(right).toEqual({ ok: true });
    } finally {
      releaseFirstAttempts();
      releaseRefresh();
    }
  });

  it("drops the answer of a refresh that comes after the sign-out", async () => {
    for (const answer of [json(rotated), json({ title: "Unauthorized" }, 401)]) {
      let release = () => {};
      const held = new Promise<void>((resolve) => {
        release = resolve;
      });
      vi.stubGlobal(
        "fetch",
        vi.fn(async (input: RequestInfo | URL) => {
          if (!asRequest(input).url.includes("/auth/refresh")) return json({}, 401);
          await held;
          return answer;
        }),
      );
      const store = makeStore();
      const asked = request("/ping").catch((error: unknown) => error);
      await flush();
      store.dispatch({ type: AUTH_SESSION_CLEARED });
      const next = answer.ok ? null : { ...session, refreshToken: "somebody-else" };
      if (next)
        store.dispatch({ type: AUTH_SESSION_STARTED, payload: { session: next, pinReset: false } });
      release();
      expect(await asked).toMatchObject({ status: 401 });
      expect(store.getState().auth.session).toEqual(next);
    }
  });

  it("clears the session when refresh fails and does not retry", async () => {
    let pingCalls = 0;
    let refreshCalls = 0;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const request = asRequest(input);
        if (request.url.includes("/auth/refresh")) {
          refreshCalls += 1;
          return json({ title: "Unauthorized" }, 401);
        }
        pingCalls += 1;
        return json({ title: "Unauthorized" }, 401);
      }),
    );

    const store = makeStore();
    await expect(request("/ping", { method: "POST", body: { ok: true } })).rejects.toMatchObject({
      status: 401,
    });

    expect(refreshCalls).toBe(1);
    expect(pingCalls).toBe(1);
    expect(store.getState().auth.session).toBeNull();
  });

  it("does not refresh again when the retry is still 401", async () => {
    let pingCalls = 0;
    let refreshCalls = 0;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const request = asRequest(input);
        if (request.url.includes("/auth/refresh")) {
          refreshCalls += 1;
          return json(rotated);
        }
        pingCalls += 1;
        return json({ title: "Unauthorized" }, 401);
      }),
    );

    const store = makeStore();
    await expect(request("/ping", { method: "POST", body: { ok: true } })).rejects.toBeInstanceOf(
      RequestError,
    );

    expect(refreshCalls).toBe(1);
    expect(pingCalls).toBe(2);
    expect(store.getState().auth.session?.accessToken).toBe("next-access");
  });

  it("does not refresh or clear the session for a rejected OTP", async () => {
    let refreshCalls = 0;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const request = asRequest(input);
        if (request.url.includes("/auth/refresh")) refreshCalls += 1;
        return json({ title: "Unauthorized", detail: "Code was not accepted" }, 401);
      }),
    );

    const store = makeStore(true);
    await expect(
      request("/auth/otp/verify", { method: "POST", body: { code: "000000" } }),
    ).rejects.toMatchObject({
      status: 401,
      detail: "Code was not accepted",
    });

    expect(refreshCalls).toBe(0);
    expect(store.getState().auth.session?.refreshToken).toBe("refresh");
    expect(store.getState().auth.pinReset).toBe(true);
  });

  it("skips blank query params, keeps an absolute url, and reads every success shape", async () => {
    const seen: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = asRequest(input);
        seen.push(next.url);
        if (next.url.includes("/text")) return new Response("plain", { status: 200 });
        if (next.url.includes("/empty")) return new Response("", { status: 200 });
        if (next.url.includes("/raw")) return new Response("not-json", { status: 200 });
        return json({ ok: true });
      }),
    );
    makeStore();
    await request("/ping", {
      params: { a: "1", b: "", c: null, d: undefined, e: 0, f: false },
    });
    expect(seen[0]).toContain("a=1");
    expect(seen[0]).toContain("e=0");
    expect(seen[0]).toContain("f=false");
    expect(seen[0]).not.toContain("b=");
    await request("https://files.example/doc?x=1");
    expect(seen[1]).toContain("https://files.example/doc");
    await expect(request("/text", { responseType: "text" })).resolves.toBe("plain");
    await expect(request("/empty")).resolves.toBeUndefined();
    await expect(request("/raw")).resolves.toBe("not-json");
  });

  it("reads an empty or unreadable error body", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = asRequest(input);
        if (next.url.includes("/blank")) return new Response("", { status: 500 });
        if (next.url.includes("/junk")) return new Response("nope", { status: 500 });
        if (next.url.includes("/number")) return json({ detail: 12 }, 500);
        return {
          ok: false,
          status: 500,
          text: async () => {
            throw new Error("unreadable");
          },
        } as unknown as Response;
      }),
    );
    makeStore();
    await expect(request("/blank")).rejects.toMatchObject({ status: 500, detail: "" });
    await expect(request("/junk")).rejects.toMatchObject({ detail: "" });
    await expect(request("/number")).rejects.toMatchObject({ detail: "" });
    await expect(request("/broken")).rejects.toMatchObject({ detail: "" });
  });

  it("keeps the session when refresh gives a bad body, a server error, or no answer", async () => {
    const store = makeStore();
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = asRequest(input);
        if (next.url.includes("/auth/refresh")) return json(null);
        return json({ title: "Unauthorized" }, 401);
      }),
    );
    await expect(request("/ping")).rejects.toMatchObject({ status: 401 });
    expect(store.getState().auth.session?.refreshToken).toBe("refresh");

    const busy = makeStore();
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = asRequest(input);
        if (next.url.includes("/auth/refresh")) return json({ message: "Try again" }, 503);
        return json({ title: "Unauthorized" }, 401);
      }),
    );
    await expect(request("/ping")).rejects.toMatchObject({ status: 401 });
    expect(busy.getState().auth.session?.refreshToken).toBe("refresh");

    const missing = makeStore();
    missing.dispatch({ type: "auth/sessionCleared" });
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ title: "Unauthorized" }, 401)),
    );
    await expect(request("/ping")).rejects.toMatchObject({ status: 401 });

    const networked = makeStore();
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = asRequest(input);
        if (next.url.includes("/auth/refresh")) throw new Error("offline");
        return json({ title: "Unauthorized" }, 401);
      }),
    );
    await expect(request("/ping")).rejects.toMatchObject({ status: 401 });
    expect(networked.getState().auth.session?.refreshToken).toBe("refresh");
  });

  it("keeps pinReset false when the store omits it", async () => {
    const dispatch = vi.fn();
    injectStore({
      getState: () => ({
        auth: { session: { accessToken: "access", refreshToken: "refresh" } },
      }),
      dispatch,
    });
    let pings = 0;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = asRequest(input);
        if (next.url.includes("/auth/refresh")) return json(rotated);
        pings += 1;
        if (pings === 1) return json({ title: "Unauthorized" }, 401);
        return json({ ok: true });
      }),
    );
    await request("/ping");
    expect(dispatch).toHaveBeenCalledWith(
      expect.objectContaining({ payload: { session: rotated, pinReset: false } }),
    );
  });

  it("does not refresh a skipped path that still has a query string", async () => {
    let refreshCalls = 0;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = asRequest(input);
        if (next.url.includes("/auth/refresh")) refreshCalls += 1;
        return json({ title: "Unauthorized" }, 401);
      }),
    );
    makeStore();
    await expect(request("/auth/otp/verify?extra=1")).rejects.toMatchObject({ status: 401 });
    expect(refreshCalls).toBe(0);
  });

  it("throws when the network fails before a response", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => {
        throw new Error("offline");
      }),
    );
    makeStore();
    await expect(request("/ping")).rejects.toMatchObject({ status: 0, detail: "" });
  });

  it("unwraps a success envelope and reads an ApiResponse or problem sentence", async () => {
    let attempts = 0;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = asRequest(input);
        if (next.url.includes("/auth/refresh")) {
          return json({ success: true, data: rotated, message: null, code: null });
        }
        if (next.url.includes("/ping")) {
          attempts += 1;
          if (attempts === 1) return json({ title: "Unauthorized" }, 401);
          return json({ success: true, data: { ok: true }, message: "Saved", code: null });
        }
        if (next.url.includes("/closed")) {
          return json(
            { success: false, data: null, message: "Closed for the day", code: "CLOSED" },
            400,
          );
        }
        if (next.url.includes("/still-closed")) {
          return json(
            { success: false, data: null, message: "Closed for the day", code: "CLOSED" },
            200,
          );
        }
        if (next.url.includes("/problem")) {
          return json({ title: "Bad Request", detail: "Code was not accepted" }, 400);
        }
        if (next.url.includes("/csv")) {
          return new Response('{"success":true,"data":"hidden"}', {
            status: 200,
            headers: { "content-type": "text/csv;charset=UTF-8" },
          });
        }
        if (next.url.includes("/sheet")) {
          return new Response("bytes", {
            status: 200,
            headers: { "content-type": "application/pdf" },
          });
        }
        return json({ success: true, data: { hidden: true }, message: null, code: null });
      }),
    );

    const store = makeStore();
    await expect(request<{ ok: boolean }>("/ping")).resolves.toEqual({ ok: true });
    expect(store.getState().auth.session?.accessToken).toBe("next-access");
    await expect(request("/closed")).rejects.toMatchObject({
      status: 400,
      detail: "Closed for the day",
    });
    await expect(request("/still-closed")).rejects.toMatchObject({
      status: 200,
      detail: "Closed for the day",
    });
    await expect(request("/problem")).rejects.toMatchObject({
      status: 400,
      detail: "Code was not accepted",
    });
    await expect(request("/csv")).resolves.toBe('{"success":true,"data":"hidden"}');
    const sheet = await request<Blob>("/sheet");
    // Node 22 fetch returns its Blob, which is not jsdom's Blob.
    expect(sheet.type).toBe("application/pdf");
    expect(await sheet.text()).toBe("bytes");
    await expect(request("/export", { responseType: "text" })).resolves.toContain('"success":true');
    const photo = await request<Blob>("/photo", { responseType: "blob" });
    expect(await photo.text()).toContain('"success":true');
  });

  it("keeps non-envelope JSON and raw media types", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = asRequest(input).url;
        if (url.includes("/bare")) return json({ success: true });
        if (url.includes("/flag")) return json({ success: false, message: "Not an envelope" });
        if (url.includes("/array")) return json([], 400);
        if (url.includes("/null-body")) return json(null, 400);
        if (url.includes("/blank-message")) {
          return json({ success: false, data: null, message: "", code: "CLOSED" });
        }
        if (url.includes("/csv-alt")) {
          return new Response("a,b", {
            status: 200,
            headers: { "content-type": "application/csv" },
          });
        }
        if (url.includes("/png")) {
          return new Response("img", { status: 200, headers: { "content-type": "image/png" } });
        }
        if (url.includes("/audio")) {
          return new Response("snd", { status: 200, headers: { "content-type": "audio/mpeg" } });
        }
        if (url.includes("/video")) {
          return new Response("vid", { status: 200, headers: { "content-type": "video/mp4" } });
        }
        if (url.includes("/bin")) {
          return new Response("bin", {
            status: 200,
            headers: { "content-type": "application/octet-stream" },
          });
        }
        return new Response(new Uint8Array([123, 34, 111, 107, 34, 58, 116, 114, 117, 101, 125]));
      }),
    );
    makeStore();
    await expect(request("/bare")).resolves.toEqual({ success: true });
    await expect(request("/flag")).resolves.toEqual({
      success: false,
      message: "Not an envelope",
    });
    await expect(request("/array")).rejects.toMatchObject({ status: 400, detail: "" });
    await expect(request("/null-body")).rejects.toMatchObject({ status: 400, detail: "" });
    await expect(request("/blank-message")).rejects.toMatchObject({ status: 200, detail: "" });
    await expect(request("/csv-alt")).resolves.toBe("a,b");
    await expect(request<Blob>("/png").then((file) => file.text())).resolves.toBe("img");
    await expect(request<Blob>("/audio").then((file) => file.text())).resolves.toBe("snd");
    await expect(request<Blob>("/video").then((file) => file.text())).resolves.toBe("vid");
    await expect(request<Blob>("/bin").then((file) => file.text())).resolves.toBe("bin");
    await expect(request("/plain")).resolves.toEqual({ ok: true });
  });
});

describe("apiFileUrl", () => {
  it("prefixes a document path and leaves an absolute address", () => {
    expect(apiFileUrl("https://cdn.example/banner.png")).toBe("https://cdn.example/banner.png");
    expect(apiFileUrl("/pharmacies/1/documents/coupon-abc")).toBe(
      "http://127.0.0.1:8080/pharmacies/1/documents/coupon-abc",
    );
    vi.stubEnv("DEV", true);
    vi.stubEnv("VITEST", "");
    vi.stubEnv("VITE_API_BASE_URL", "");
    expect(apiFileUrl("/pharmacies/1/documents/logo")).toBe("/pharmacies/1/documents/logo");
  });
});

describe("apiBaseUrl", () => {
  it("uses a configured origin, the dev proxy, or production", () => {
    vi.stubEnv("VITE_API_BASE_URL", "https://api.example.com/");
    expect(apiBaseUrl()).toBe("https://api.example.com");

    vi.stubEnv("VITE_API_BASE_URL", "");
    vi.stubEnv("DEV", true);
    vi.stubEnv("VITEST", "");
    expect(apiBaseUrl()).toBe("");

    vi.stubEnv("DEV", false);
    vi.stubEnv("VITEST", "");
    vi.stubEnv("VITE_API_BASE_URL", "");
    expect(apiBaseUrl()).toBe("https://pharmacy-crm.medmate.in");
  });

  it("keeps a relative path when the dev proxy has no origin", async () => {
    vi.stubEnv("DEV", true);
    vi.stubEnv("VITEST", "");
    vi.stubEnv("VITE_API_BASE_URL", "");
    const base = document.createElement("base");
    base.href = "http://127.0.0.1/";
    document.head.append(base);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ ok: true })),
    );
    makeStore();
    await expect(request("/ping", { params: { q: "a" } })).rejects.toBeInstanceOf(RequestError);
    base.remove();
  });
});
