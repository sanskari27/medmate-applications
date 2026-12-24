import { afterEach, describe, expect, it, vi } from "vitest";
import { ordersService } from "./ordersService";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("ordersService", () => {
  it("returns the server payload", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ orders: [], counts: {}, page: 1, size: 25, total: 0 })),
    );
    await expect(ordersService.listOrders({ page: 1, size: 25 })).resolves.toEqual({
      orders: [],
      counts: {},
      page: 1,
      size: 25,
      total: 0,
    });
  });

  it("rejects with the problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load orders" }, 403)),
    );
    await expect(ordersService.listOrders({ page: 1, size: 25 })).rejects.toMatchObject({
      detail: "Could not load orders",
      status: 403,
    });
  });

  it("sends filled filters and reads files", async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = input instanceof Request ? input : new Request(input);
        urls.push(next.url);
        return json({});
      }),
    );
    await ordersService.listOrders({
      page: 1,
      size: 25,
      q: "  ada  ",
      status: "DELIVERED",
      paymentStatus: "PAID",
      paymentMethod: "UPI",
      deliveryType: "INSTANT",
      prescription: "required",
      from: "2026-01-01",
      to: "2026-01-02",
      sort: "oldest",
    });
    await ordersService.listOrders({
      page: 1,
      size: 25,
      q: "   ",
      status: "",
      prescription: "any",
      sort: "newest",
    });
    await ordersService.orderDetail("order-1");
    await ordersService.readPrescriptionFile("file-1", 2);
    await ordersService.readParcelPhoto("photo-1");
    expect(urls[0]).toContain("q=ada");
    expect(urls[0]).toContain("prescription=required");
    expect(urls[0]).toContain("sort=oldest");
    expect(urls[1]).not.toContain("sort=");
    expect(urls[1]).not.toContain("prescription=");
    expect(urls[3]).toContain("/api/v1/admin/order-prescriptions/file-1/file/2");
    expect(urls[4]).toContain("/parcel-photo");
  });

  it("cancels, finds another rider, and makes a new code", async () => {
    const calls: unknown[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = input instanceof Request ? input : new Request(input);
        const text = await next.text();
        calls.push([next.method, new URL(next.url).pathname, text ? JSON.parse(text) : null]);
        return json({});
      }),
    );
    await ordersService.cancelOrder("order-1", { reasonCode: "other", note: "Shop closed" });
    await ordersService.reassignOrder("order-1", "Bike broke down");
    await ordersService.newDeliveryCode("order-1");
    expect(calls).toEqual([
      ["POST", "/api/v1/admin/orders/order-1/cancel", { reasonCode: "other", note: "Shop closed" }],
      ["POST", "/api/v1/admin/orders/order-1/reassign", { reason: "Bike broke down" }],
      ["POST", "/api/v1/admin/orders/order-1/delivery-code", null],
    ]);
  });
});
