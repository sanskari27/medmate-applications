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
    await expect(prescriptionsService.list({ status: "all", page: 1, size: 25 })).resolves.toEqual({
      uploads: [],
    });
  });

  it("rejects with the problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load prescriptions" }, 403)),
    );
    await expect(
      prescriptionsService.list({ status: "all", page: 1, size: 25 }),
    ).rejects.toMatchObject({
      detail: "Could not load prescriptions",
      status: 403,
    });
  });

  it("decides an upload and reads its file", async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = input instanceof Request ? input : new Request(input);
        urls.push(`${next.method} ${next.url}`);
        return json({});
      }),
    );
    await prescriptionsService.decide("rx-1", { decision: "reject", reason: "Blurry" });
    await prescriptionsService.readFile("rx-1");
    await prescriptionsService.readFile("rx-1", 1);
    expect(urls[0]).toContain("POST");
    expect(urls[0]).toContain("/api/v1/prescription-uploads/rx-1/decision");
    expect(urls[1]).toContain("/api/v1/prescription-uploads/rx-1/file");
    expect(urls.join(" ")).not.toContain("/medicines");
  });
});
