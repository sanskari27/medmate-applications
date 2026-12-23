import { afterEach, describe, expect, it, vi } from "vitest";
import { riderCashService } from "./riderCashService";

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("riderCashService", () => {
  it("reads both lists and sends a deposit and a decision", async () => {
    const calls: unknown[] = [];
    const keys: (string | null)[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const request = input as Request;
        const text = await request.text();
        keys.push(request.headers.get("Idempotency-Key"));
        calls.push([request.method, new URL(request.url).pathname, text ? JSON.parse(text) : null]);
        return new Response("{}", { headers: { "content-type": "application/json" } });
      }),
    );
    await riderCashService.held();
    await riderCashService.deposit("rider-1", "250.00", "form-key");
    await riderCashService.cashouts();
    await riderCashService.decide("cashout-1", "paid");
    expect(keys).toEqual([null, "form-key", null, null]);
    expect(calls).toEqual([
      ["GET", "/api/v1/admin/rider-cash", null],
      ["POST", "/api/v1/admin/riders/rider-1/cash-deposits", { amount: "250.00" }],
      ["GET", "/api/v1/admin/rider-cashouts", null],
      ["POST", "/api/v1/admin/rider-cashouts/cashout-1", { decision: "paid" }],
    ]);
  });
});
