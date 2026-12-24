import { afterEach, expect, it, vi } from "vitest";
import { json, serve } from "../../../test-page";
import { payoutsService } from "./payoutsService";

afterEach(() => vi.unstubAllGlobals());

it("leaves empty filters out, and never sends a number in an address", async () => {
  const calls = serve(() => json({ value: "123456789012" }));
  await payoutsService.ordersCsv({ pharmacyId: "a", status: "", from: "2026-12-01", to: "" });
  await payoutsService.statement({ pharmacyId: "a", from: "", to: "2026-12-24" });
  const number = await payoutsService.number("a", "bank-1", "Compare with the proof");
  expect(number).toBe("123456789012");
  expect(calls).toEqual([
    ["GET /api/v1/admin/payouts/export?pharmacyId=a&from=2026-12-01"],
    ["GET /api/v1/admin/payouts/shops/a/statement?to=2026-12-24"],
    ["POST /api/v1/admin/payouts/shops/a/bank/bank-1/number", { reason: "Compare with the proof" }],
  ]);
});

it("sends new bank details as a form, with the proof in the body", async () => {
  const seen: Request[] = [];
  vi.stubGlobal("fetch", async (request: Request) => {
    seen.push(request);
    return json(null);
  });
  const body = new FormData();
  body.set("number", "123456789012");
  await payoutsService.recordBank("a", body);
  expect(seen[0]!.method).toBe("POST");
  expect(new URL(seen[0]!.url).pathname).toBe("/api/v1/admin/payouts/shops/a/bank");
  expect(seen[0]!.url).not.toContain("123456789012");
  expect(seen[0]!.headers.get("content-type")).toMatch(/^multipart\/form-data/);
});
