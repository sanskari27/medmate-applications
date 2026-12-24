import { afterEach, describe, expect, it, vi } from "vitest";
import { riderCashService } from "./riderCashService";

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("riderCashService", () => {
  it("records money with the key of its form", async () => {
    const calls: unknown[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const request = input as Request;
        const { pathname } = new URL(request.url);
        const form = await request.formData();
        calls.push([
          request.method,
          pathname,
          request.headers.get("Idempotency-Key"),
          form.get("amount"),
        ]);
        return new Response("{}", { headers: { "content-type": "application/json" } });
      }),
    );
    const form = new FormData();
    form.set("amount", "250.00");
    await riderCashService.handIn("rider-1", "deposits", "form-key", form);
    await riderCashService.handIn("rider-1", "repayments", "other-key", form);
    expect(calls).toEqual([
      ["POST", "/api/v1/admin/riders/rider-1/cash-deposits", "form-key", "250.00"],
      ["POST", "/api/v1/admin/riders/rider-1/cash-repayments", "other-key", "250.00"],
    ]);
  });
});
