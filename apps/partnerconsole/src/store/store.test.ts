import { afterEach, describe, expect, it, vi } from "vitest";
import { request } from "@/services/http";
import { createAppStore } from "./store";

afterEach(() => {
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("createAppStore", () => {
  it("dispatches a cleared session through the injected store", async () => {
    const app = createAppStore();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response(JSON.stringify({ title: "Unauthorized" }), { status: 401 })),
    );
    await expect(request("/ping")).rejects.toMatchObject({ status: 401 });
    expect(app.getState().auth.session).toBeNull();
  });
});
