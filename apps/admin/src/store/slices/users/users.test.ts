import { afterEach, describe, expect, it, vi } from "vitest";
import { json, serve } from "../../../../test-page";
import { signInAs } from "../../../../test-rights";
import { createAppStore } from "@/store";
import { actOnPerson, fetchPerson, fetchStaff } from "@/store/slices/users";

afterEach(() => {
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("users slice", () => {
  it("stores the problem detail when the list cannot load", async () => {
    serve(() => json({ detail: "Not for you" }, 403));
    const store = createAppStore();
    await store.dispatch(fetchStaff({ state: "", role: "", page: 1, size: 25 }));
    expect(store.getState().users.list).toMatchObject({ status: "failed", error: "Not for you" });
  });

  it("loads the person again after a refused step, and keeps the own session", async () => {
    signInAs("admin");
    const calls = serve((_url, request) =>
      request.method === "GET" ? json({}) : json({ detail: "No" }, 409),
    );
    const store = createAppStore();
    await store.dispatch(fetchPerson("account-id"));
    await expect(
      store
        .dispatch(actOnPerson({ id: "account-id", step: { kind: "endSessions", reason: "x" } }))
        .unwrap(),
    ).rejects.toBe("No");
    expect(store.getState().auth.session).not.toBeNull();
    expect(calls.map(([line]) => line)).toEqual([
      "GET /staff/account-id",
      "POST /staff/account-id/sessions/end",
      "GET /staff/account-id",
    ]);
  });
});
