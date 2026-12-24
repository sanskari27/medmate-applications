import { afterEach, describe, expect, it, vi } from "vitest";
import { orderPrescriptionsService } from "./orderPrescriptionsService";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("orderPrescriptionsService", () => {
  it("returns the server payload", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ orders: [] })),
    );
    await expect(
      orderPrescriptionsService.list({ status: "pending", page: 1, size: 25 }),
    ).resolves.toEqual({ orders: [] });
  });

  it("rejects with the problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load order prescriptions" }, 403)),
    );
    await expect(
      orderPrescriptionsService.list({ status: "pending", page: 1, size: 25 }),
    ).rejects.toMatchObject({
      detail: "Could not load order prescriptions",
      status: 403,
    });
  });

  it("decides an order and reads its file", async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = input instanceof Request ? input : new Request(input);
        urls.push(`${next.method} ${next.url}`);
        return json({});
      }),
    );
    await orderPrescriptionsService.detail("order-1");
    await orderPrescriptionsService.decide("order-1", {
      decision: "approve",
      prescribedBy: "Dr Rao",
    });
    await orderPrescriptionsService.readFile("order-1", 1);
    expect(urls[1]).toContain("POST");
    expect(urls[2]).toContain("/order-1/file/1");
  });
});
