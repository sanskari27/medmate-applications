import { afterEach, describe, expect, it, vi } from "vitest";
import { medicineRequestsService } from "./medicineRequestsService";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("medicineRequestsService", () => {
  it("returns the server payload", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ requests: [] })),
    );
    await expect(medicineRequestsService.list("all")).resolves.toEqual({ requests: [] });
  });

  it("rejects with the problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load medicine requests" }, 403)),
    );
    await expect(medicineRequestsService.list("all")).rejects.toMatchObject({
      detail: "Could not load medicine requests",
      status: 403,
    });
  });
});
