import { describe, expect, it } from "vitest";
import type { Account } from "@/libs/types";
import type { ApplicationDetail, ApplicationSummary } from "@/libs/types/reviews";
import {
  applicationSections,
  decisionNote,
  decisionRoute,
  formatWhen,
  isRemoteFile,
  listValue,
  mergeQueues,
  slotLabel,
  stageLabel,
  statusLabel,
  textValue,
  yesNo,
} from "./reviewModel";

const admin: Account = {
  id: "a",
  accountType: "admin",
  phone: "1",
  displayName: "Ada",
  pharmacyId: null,
  pharmacyRole: null,
  verificationStatus: null,
  rejection: null,
  subtypes: [],
  permissions: [],
  pinSetupRequired: false,
};

const compliance: Account = { ...admin, accountType: "staff", subtypes: ["compliance"] };
const sales: Account = { ...admin, accountType: "staff", subtypes: ["sales"] };

function summary(id: string, submittedAt: string | null): ApplicationSummary {
  return {
    pharmacyId: id,
    name: id,
    phone: "1",
    status: "pending_admin",
    submittedAt,
    live: false,
  };
}

function detail(overrides: Partial<ApplicationDetail> = {}): ApplicationDetail {
  return {
    pharmacyId: "pharm-1",
    status: "approved",
    rejection: null,
    phone: "1",
    name: null,
    tagline: null,
    email: null,
    address: null,
    city: null,
    state: null,
    pincode: null,
    latitude: null,
    longitude: null,
    businessTypes: [],
    industry: null,
    registrationType: null,
    pharmacyType: null,
    gstin: null,
    pan: null,
    drugLicenceNo: null,
    fssaiNo: null,
    tradeLicenceNo: null,
    enableTds: false,
    enableTcs: true,
    pharmacistName: null,
    invoicePrefix: null,
    terms: null,
    acceptOnlineOrders: false,
    selfOrderKiosk: true,
    eInvoicing: false,
    looseSelling: false,
    lowStockAlerts: false,
    submittedAt: null,
    documents: [],
    ...overrides,
  };
}

describe("review labels", () => {
  it("names the compliance stage", () => {
    expect(stageLabel("pending_compliance")).toBe("Compliance review");
    expect(statusLabel("approved")).toBe("Approved");
  });

  it("sorts queues and describes a decision", () => {
    expect(stageLabel("pending_admin")).toBe("Final review");
    expect(statusLabel("pending_compliance")).toBe("Compliance review");
    expect(statusLabel("pending_admin")).toBe("Final review");
    expect(statusLabel("incomplete")).toBe("Incomplete");
    expect(statusLabel("rejected")).toBe("Rejected");
    expect(statusLabel("other")).toBe("other");
    expect(slotLabel("pan")).toBe("PAN card");
    expect(slotLabel("other")).toBe("other");
    expect(textValue(" Ada ")).toBe("Ada");
    expect(textValue(" ")).toBe("—");
    expect(yesNo(false)).toBe("No");
    expect(yesNo(true)).toBe("Yes");
    expect(listValue([])).toBe("—");
    expect(listValue(undefined)).toBe("—");
    expect(listValue(["A"])).toBe("A");
    expect(formatWhen("not-a-date")).toBe("not-a-date");
    expect(formatWhen("2026-01-02T03:04:00Z")).not.toBe("2026-01-02T03:04:00Z");
    expect(isRemoteFile("/file")).toBe(false);
    const ids = (rows: ApplicationSummary[]) => rows.map((row) => row.pharmacyId);
    expect(ids(mergeQueues([summary("a", null), summary("b", null)], []))).toEqual(["a", "b"]);
    expect(ids(mergeQueues([summary("a", null)], [summary("b", "2020-01-01")]))).toEqual([
      "b",
      "a",
    ]);
    expect(ids(mergeQueues([summary("a", "2020-01-01")], [summary("b", null)]))).toEqual([
      "a",
      "b",
    ]);
    expect(ids(mergeQueues([summary("a", "2020-01-02")], [summary("b", "2020-01-01")]))).toEqual([
      "b",
      "a",
    ]);
    expect(ids(mergeQueues([summary("a", "2020-01-01")], [summary("b", "2020-01-02")]))).toEqual([
      "a",
      "b",
    ]);
    expect(ids(mergeQueues([summary("a", "2020-01-01")], [summary("b", "2020-01-01")]))).toEqual([
      "a",
      "b",
    ]);
    expect(decisionRoute(admin, "pending_compliance")).toBe("compliance-decision");
    expect(decisionRoute(compliance, "pending_compliance")).toBe("compliance-decision");
    expect(decisionRoute(sales, "pending_compliance")).toBeNull();
    expect(decisionRoute(admin, "pending_admin")).toBe("admin-decision");
    expect(decisionRoute(compliance, "pending_admin")).toBeNull();
    expect(decisionRoute(admin, "approved")).toBeNull();
    expect(decisionNote(admin, "pending_compliance")).toBeNull();
    expect(decisionNote(compliance, "pending_admin")).toBe("Final review is with admin.");
    expect(decisionNote(admin, "approved")).toBe("This application is not waiting for review.");
    expect(applicationSections(detail()).some((section) => section.title === "Extra details")).toBe(
      false,
    );
    const withExtra = applicationSections(
      detail({
        latitude: 1,
        longitude: 2,
        submittedAt: "2026-01-02T03:04:00Z",
        businessTypes: ["Retail"],
        rejection: { stage: "admin", comment: "no" },
        extraDetails: [{ label: "Floor", value: "2" }],
      }),
    );
    expect(withExtra.some((section) => section.title === "Extra details")).toBe(true);
    expect(
      applicationSections(
        detail({ rejection: { stage: "compliance", comment: "x" } }),
      )[0]?.rows.find((row) => row.label === "Rejection")?.value,
    ).toContain("Compliance");
    expect(
      applicationSections(detail({ rejection: { stage: "other", comment: "" } }))[0]?.rows.find(
        (row) => row.label === "Rejection",
      )?.value,
    ).toContain("other");
  });
});
