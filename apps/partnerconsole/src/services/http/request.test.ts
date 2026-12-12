import { configureStore } from "@reduxjs/toolkit";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Session } from "@/libs/types";
import { request } from "@/services/http/index";
import { injectStore } from "@/services/http/index";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "pharmacy",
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

const rotated: Session = { ...session, accessToken: "next-access", refreshToken: "next-refresh" };

type Seen = { url: string; authorization: string | null; body: unknown };

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function seenFrom(input: RequestInfo | URL, init?: RequestInit): Seen {
  const headers = new Headers(init?.headers);
  const raw = init?.body;
  return {
    url: String(input),
    authorization: headers.get("Authorization"),
    body: typeof raw === "string" ? (JSON.parse(raw) as unknown) : null,
  };
}

function flush() {
  return new Promise((resolve) => setTimeout(resolve, 0));
}

function makeStore(pinReset = false) {
  const store = configureStore({ reducer: { auth: authReducer } });
  store.dispatch(sessionStarted({ session, pinReset }));
  injectStore(store);
  return store;
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("request", () => {
  it("refreshes once and retries with the new access token", async () => {
    const seen: Seen[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const call = seenFrom(input, init);
        seen.push(call);
        if (call.url.includes("/auth/refresh")) return json(rotated);
        if (seen.filter((item) => item.url.includes("/ping")).length === 1) {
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
        const url = String(input);
        if (url.includes("/auth/refresh")) {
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

  it("clears the session when refresh fails and does not retry", async () => {
    let pingCalls = 0;
    let refreshCalls = 0;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input);
        if (url.includes("/auth/refresh")) {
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
        const url = String(input);
        if (url.includes("/auth/refresh")) {
          refreshCalls += 1;
          return json(rotated);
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
    expect(pingCalls).toBe(2);
    expect(store.getState().auth.session?.accessToken).toBe("next-access");
  });

  it("does not refresh or clear the session for a rejected OTP", async () => {
    let refreshCalls = 0;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        if (String(input).includes("/auth/refresh")) refreshCalls += 1;
        return json({ title: "Unauthorized", detail: "Code was not accepted" }, 401);
      }),
    );

    const store = makeStore(true);
    await expect(
      request("/auth/otp/verify", { method: "POST", body: { ok: true } }),
    ).rejects.toMatchObject({ status: 401 });
    expect(refreshCalls).toBe(0);
    expect(store.getState().auth.session?.refreshToken).toBe("refresh");
    expect(store.getState().auth.pinReset).toBe(true);
  });

  it("joins a relative path, sends raw bodies, and reads blob, text, and empty payloads", async () => {
    const seen: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        seen.push(`${init?.method ?? "GET"} ${String(input)} ${typeof init?.body}`);
        if (String(input).includes("empty-error")) return new Response("", { status: 400 });
        if (String(input).includes("bad-json")) return new Response("not-json", { status: 400 });
        if (String(input).includes("empty-ok")) return new Response("", { status: 200 });
        return json({ ok: true });
      }),
    );
    makeStore();
    await expect(request("relative")).resolves.toEqual({ ok: true });
    await expect(request("/file", { method: "POST", body: new Blob(["pic"]) })).resolves.toEqual({
      ok: true,
    });
    await expect(request("/raw", { method: "POST", body: "plain" })).resolves.toEqual({ ok: true });
    await expect(
      request("/typed", {
        method: "POST",
        body: { ok: true },
        headers: { "Content-Type": "application/json" },
      }),
    ).resolves.toEqual({ ok: true });
    const photo = await request<Blob>("/photo", { responseType: "blob" });
    expect(await photo.text()).toBe('{"ok":true}');
    await expect(request<string>("/export", { responseType: "text" })).resolves.toContain("ok");
    await expect(request("/empty-ok")).resolves.toBeUndefined();
    await expect(request("/empty-error")).rejects.toMatchObject({ status: 400, detail: null });
    await expect(request("/bad-json")).rejects.toMatchObject({ status: 400, detail: null });
    expect(seen.some((line) => line.includes("relative"))).toBe(true);
  });

  it("clears the session when refresh returns a non-session or the network fails", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        if (String(input).includes("/auth/refresh")) return json(null);
        return json({ title: "Unauthorized" }, 401);
      }),
    );
    const store = makeStore();
    await expect(request("/pharmacy/purchases?page=1")).rejects.toMatchObject({ status: 401 });
    expect(store.getState().auth.session).toBeNull();

    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        if (String(input).includes("/auth/refresh")) return json("nope");
        return json({ title: "Unauthorized" }, 401);
      }),
    );
    const textSession = makeStore();
    await expect(request("/ping")).rejects.toMatchObject({ status: 401 });
    expect(textSession.getState().auth.session).toBeNull();

    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        if (String(input).includes("/auth/refresh")) throw new Error("offline");
        return json({ title: "Unauthorized" }, 401);
      }),
    );
    const again = makeStore();
    await expect(request("/ping")).rejects.toMatchObject({ status: 401 });
    expect(again.getState().auth.session).toBeNull();
  });

  it("clears the session when there is no refresh token", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ title: "Unauthorized" }, 401)),
    );
    const store = configureStore({ reducer: { auth: authReducer } });
    injectStore(store);
    await expect(request("/ping")).rejects.toMatchObject({ status: 401 });
    expect(store.getState().auth.session).toBeNull();

    injectStore(null as unknown as Parameters<typeof injectStore>[0]);
    await expect(request("/ping")).rejects.toMatchObject({ status: 401 });
  });

  it("treats a missing pin flag as false when the refreshed session is stored", async () => {
    let attempts = 0;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        if (String(input).includes("/auth/refresh")) return json(rotated);
        attempts += 1;
        if (attempts === 1) return json({ title: "Unauthorized" }, 401);
        return json({ ok: true });
      }),
    );
    const dispatched: unknown[] = [];
    injectStore({
      getState: () => ({ auth: { session: { accessToken: "access", refreshToken: "refresh" } } }),
      dispatch: (action) => {
        dispatched.push(action);
      },
    });
    await expect(request("/ping")).resolves.toEqual({ ok: true });
    expect(dispatched).toEqual([
      { type: "auth/sessionStarted", payload: { session: rotated, pinReset: false } },
    ]);
  });

  it("keeps a relative path when the api origin is empty", async () => {
    vi.stubEnv("VITEST", "");
    const seen: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        seen.push(String(input));
        return json({ ok: true });
      }),
    );
    makeStore();
    await expect(request("/ping")).resolves.toEqual({ ok: true });
    expect(seen).toEqual(["/ping"]);
    (import.meta.env as { DEV: boolean }).DEV = true;
    vi.unstubAllEnvs();
  });
});
