import { afterEach, describe, expect, it, vi } from "vitest";
import { prescriptionsService } from "./prescriptionsService";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("prescriptionsService", () => {
  it("returns the server payload", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ uploads: [] })),
    );
    await expect(prescriptionsService.list("all")).resolves.toEqual({ uploads: [] });
  });

  it("rejects with the problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load prescriptions" }, 403)),
    );
    await expect(prescriptionsService.list("all")).rejects.toMatchObject({
      detail: "Could not load prescriptions",
      status: 403,
    });
  });
});
