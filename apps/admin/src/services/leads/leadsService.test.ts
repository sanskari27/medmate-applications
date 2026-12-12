import { afterEach, describe, expect, it, vi } from "vitest";
import { leadsService } from "./leadsService";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("leadsService", () => {
  it("returns the server payload", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ leads: [], page: 1, size: 25, total: 0 })),
    );
    await expect(leadsService.list({ page: 1, size: 25 })).resolves.toEqual({
      leads: [],
      page: 1,
      size: 25,
      total: 0,
    });
  });

  it("rejects with the problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load leads" }, 403)),
    );
    await expect(leadsService.list({ page: 1, size: 25 })).rejects.toMatchObject({
      detail: "Could not load leads",
      status: 403,
    });
  });
});
