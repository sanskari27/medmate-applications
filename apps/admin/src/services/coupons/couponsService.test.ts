import { afterEach, describe, expect, it, vi } from "vitest";
import { couponsService } from "./couponsService";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("couponsService", () => {
  it("returns the server payload", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ coupons: [], page: 1, size: 25, total: 0 })),
    );
    await expect(couponsService.list({ page: 1, size: 25 })).resolves.toEqual({
      coupons: [],
      page: 1,
      size: 25,
      total: 0,
    });
  });

  it("rejects with the problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load coupons" }, 403)),
    );
    await expect(couponsService.list({ page: 1, size: 25 })).rejects.toMatchObject({
      detail: "Could not load coupons",
      status: 403,
    });
  });

  it("reads a coupon and saves with or without an id", async () => {
    const methods: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = input instanceof Request ? input : new Request(input);
        methods.push(next.method);
        return json({ coupon: { id: "c1" } });
      }),
    );
    await couponsService.read("c1");
    await couponsService.save(new FormData());
    await couponsService.save(new FormData(), "c1");
    expect(methods).toEqual(["GET", "POST", "PUT"]);
  });
});
