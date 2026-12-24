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
    await expect(
      medicineRequestsService.list({ status: "all", page: 1, size: 25 }),
    ).resolves.toEqual({ requests: [] });
  });

  it("rejects with the problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load medicine requests" }, 403)),
    );
    await expect(
      medicineRequestsService.list({ status: "all", page: 1, size: 25 }),
    ).rejects.toMatchObject({
      detail: "Could not load medicine requests",
      status: 403,
    });
  });

  it("sends the status only when it narrows the list, and reads one request", async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        urls.push((input as Request).url);
        return json({});
      }),
    );
    await medicineRequestsService.list({ status: "all", page: 2, size: 25 });
    await medicineRequestsService.list({ status: "pending", page: 1, size: 25 });
    await medicineRequestsService.detail("rq-1");
    expect(urls[0]).toContain("page=2&size=25");
    expect(urls[0]).not.toContain("status");
    expect(urls[1]).toContain("status=pending");
    expect(urls[2]).toContain("/api/v1/medicine-requests/rq-1");
  });

  it("posts a decision and does not read a detail", async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = input instanceof Request ? input : new Request(input);
        urls.push(`${next.method} ${next.url}`);
        return json({});
      }),
    );
    await medicineRequestsService.decide("rq-1", {
      decision: "reject",
      reason: "Not stocked",
    });
    expect(urls[0]).toContain("POST");
    expect(urls[0]).toContain("/api/v1/medicine-requests/rq-1/decision");
    expect(urls.join(" ")).not.toContain("/medicines");
  });
});
