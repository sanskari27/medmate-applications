import { describe, expect, it } from "vitest";
import { rightsOf } from "../../test-rights";
import { appRoutes, detailRoutes } from "./routeConfig";

describe("routeConfig", () => {
  // 01 AC-8: a wrong right here opens a page that the server refuses, or hides one that it allows.
  it("asks the right of the server for each page", () => {
    const rights = [...appRoutes, ...detailRoutes].map((route) => [route.path, route.right]);
    expect(rights).toEqual([
      ["/dashboard", undefined],
      ["/team-chat", "team-chat:use"],
      ["/approvals", "approvals:act"],
      ["/my-requests", "approvals:prepare"],
      ["/orders", "orders:read"],
      ["/orders?status=STUCK&sort=oldest", "orders:read"],
      ["/pharmacies", "pharmacies:read"],
      ["/reviews", "applications:act"],
      ["/riders", "rider-bank:read"],
      ["/riders?status=pending", "riders:act"],
      ["/riders?status=bank_hold", "rider-bank:act"],
      ["/prescriptions", "prescriptions:act"],
      ["/order-prescriptions", "prescriptions:act"],
      ["/medicine-requests", "prescriptions:act"],
      ["/payouts", "payouts:read"],
      ["/payouts/payments", "payouts:read"],
      ["/rider-cash", "payouts:read"],
      ["/cash-outs", "payouts:read"],
      ["/support", "support:read"],
      ["/support/faqs", "support:read"],
      ["/leads", "leads:act"],
      ["/coupons", "coupons:read"],
      ["/catalog", "catalog:read"],
      ["/app-sections", "catalog:read"],
      ["/inventory-prep", "catalog:act"],
      ["/users", "staff:read"],
      ["/audit", "audit:read"],
      ["/sensitive-views", "audit:read"],
      ["/messages", "messages:read"],
      ["/channels", "messages:read"],
      ["/role-guide", undefined],
      ["/pharmacies/:pharmacyId", "pharmacies:read"],
      ["/payouts/payments/:paymentId", "payouts:read"],
      ["/payouts/shops/:pharmacyId", "payouts:read"],
      ["/payouts/shops/:pharmacyId/orders/:payoutId", "payouts:read"],
      ["/rider-cash/:accountId", "payouts:read"],
      ["/cash-outs/:cashoutId", "payouts:read"],
      ["/reviews/:pharmacyId", "applications:act"],
      ["/riders/:accountId", "rider-bank:read"],
      ["/prescriptions/:prescriptionId", "prescriptions:act"],
      ["/order-prescriptions/:orderId", "prescriptions:act"],
      ["/medicine-requests/:requestId", "prescriptions:act"],
      ["/orders/:orderId", "orders:read"],
      ["/support/cases/:caseId", "support:read"],
      ["/leads/:leadId", "leads:act"],
      ["/catalog/drugs/new", "catalog:act"],
      ["/catalog/fmcg/new", "catalog:act"],
      ["/catalog/drugs/:productId", "catalog:act"],
      ["/catalog/fmcg/:productId", "catalog:act"],
      ["/inventory-prep/:listId", "catalog:act"],
      ["/users/:staffId", "staff:read"],
      ["/approvals/:requestId", "approvals:prepare"],
      ["/audit/:auditId", "audit:read"],
      ["/account", undefined],
    ]);
  });

  it("gives every menu item a page, and a right at least as strict as the page has", () => {
    const pages = new Map(appRoutes.filter((r) => r.element).map((r) => [r.path, r.right]));
    for (const { path, element, right } of appRoutes) {
      if (element) continue;
      const page = path.split("?")[0]!;
      expect(pages.has(page)).toBe(true);
      for (const role of ["finance", "support", "sales", "compliance", "pharmacist", "admin"]) {
        if (rightsOf(role).includes(right!)) expect(rightsOf(role)).toContain(pages.get(page));
      }
    }
  });
});
