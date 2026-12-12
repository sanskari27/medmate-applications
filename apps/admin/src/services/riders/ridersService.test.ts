import { afterEach, describe, expect, it, vi } from "vitest";
import { ridersService } from "./ridersService";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("ridersService", () => {
  it("returns the server payload", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ riders: [], page: 1, size: 25, total: 0 })),
    );
    await expect(ridersService.listRiders({ page: 1, size: 25 })).resolves.toEqual({
      riders: [],
      page: 1,
      size: 25,
      total: 0,
    });
  });

  it("rejects with the problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Riders are not available" }, 403)),
    );
    await expect(ridersService.listRiders({ page: 1, size: 25 })).rejects.toMatchObject({
      detail: "Riders are not available",
      status: 403,
    });
  });

  it("filters by status, reviews a rider, and reads a file", async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = input instanceof Request ? input : new Request(input);
        urls.push(`${next.method} ${next.url}`);
        return json({});
      }),
    );
    await ridersService.listRiders({ page: 1, size: 25, status: "pending" });
    await ridersService.reviewRider("rider-1", { decision: "approve" });
    await ridersService.readFile("/files/aadhaar");
    expect(urls[0]).toContain("status=pending");
    expect(urls[1]).toContain("POST");
    expect(urls[2]).toContain("/files/aadhaar");
  });
});
