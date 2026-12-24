import { afterEach, expect, it, vi } from "vitest";
import { json, serve } from "../../../test-page";
import { auditService } from "./auditService";

afterEach(() => void vi.unstubAllGlobals());

it("reads the log, one row and the views without the empty filters", async () => {
  const calls = serve(() => json({}));
  const days = { from: "2026-12-01", to: "2026-12-24", page: 1, size: 25 };
  await auditService.list({ ...days, person: "Ada", action: "", mark: "bulk" });
  await auditService.detail("row-1");
  await auditService.views({ ...days, subject: "customer-1", kind: "" });
  await auditService.subject("9800011122");
  const range = "from=2026-12-01&to=2026-12-24&page=1&size=25";
  expect(calls).toEqual([
    [`GET /api/v1/admin/audit?${range}&person=Ada&mark=bulk`],
    ["GET /api/v1/admin/audit/row-1"],
    [`GET /api/v1/admin/sensitive-views?${range}&subject=customer-1`],
    ["POST /api/v1/admin/sensitive-views/subject", { phone: "9800011122" }],
  ]);
});
