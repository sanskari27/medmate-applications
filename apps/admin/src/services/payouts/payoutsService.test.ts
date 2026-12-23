import { afterEach, describe, expect, it, vi } from "vitest";
import { payoutsService } from "./payoutsService";

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("payoutsService", () => {
  it("sends the filters, reads the export as text, and marks payouts as paid", async () => {
    const calls: unknown[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const request = input as Request;
        const url = new URL(request.url);
        const text = await request.text();
        calls.push([request.method, url.pathname + url.search, text ? JSON.parse(text) : null]);
        if (url.pathname.endsWith("/export")) {
          return new Response("id,net", { headers: { "content-type": "text/csv" } });
        }
        return new Response("{}", { headers: { "content-type": "application/json" } });
      }),
    );
    const filters = { pharmacyId: "shop-1", status: "due" as const, from: "2026-12-01", to: "" };
    await payoutsService.list({ ...filters, page: 2, size: 25 });
    await expect(payoutsService.exportCsv(filters)).resolves.toBe("id,net");
    await payoutsService.pay(["a", "b"], "UTR-1");
    expect(calls).toEqual([
      [
        "GET",
        "/api/v1/admin/payouts?pharmacyId=shop-1&status=due&from=2026-12-01&page=2&size=25",
        null,
      ],
      ["GET", "/api/v1/admin/payouts/export?pharmacyId=shop-1&status=due&from=2026-12-01", null],
      ["POST", "/api/v1/admin/payouts/paid", { ids: ["a", "b"], reference: "UTR-1" }],
    ]);
  });
});
