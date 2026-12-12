import { afterEach, describe, expect, it, vi } from "vitest";
import { reviewsService } from "./reviewsService";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("reviewsService", () => {
  it("returns the server payload", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ applications: [], page: 1, size: 25, total: 0 })),
    );
    await expect(reviewsService.listApplications({ page: 1, size: 25 })).resolves.toEqual({
      applications: [],
      page: 1,
      size: 25,
      total: 0,
    });
  });

  it("rejects with the problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Applications are not available" }, 403)),
    );
    await expect(reviewsService.listApplications({ page: 1, size: 25 })).rejects.toMatchObject({
      detail: "Applications are not available",
      status: 403,
    });
  });
});
