import { describe, expect, it } from "vitest";
import type { OwnerDetail } from "@/libs/types/pharmacy";
import {
  blockLabel,
  blockTone,
  decisionName,
  formatWhen,
  listValue,
  missingSlots,
  ownerSections,
  rowName,
  slotLabel,
  stageName,
  statusLabel,
  statusTone,
  textValue,
  yesNo,
} from "./ownerModel";

function owner(overrides: Partial<OwnerDetail> = {}): OwnerDetail {
  return {
    pharmacyId: "pharm-1",
    status: "approved",
    rejection: null,
    phone: "+919876543210",
    name: "Care",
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
    terms: "  ",
    acceptOnlineOrders: true,
    selfOrderKiosk: false,
    eInvoicing: false,
    looseSelling: false,
    lowStockAlerts: false,
    submittedAt: null,
    createdAt: null,
    extraDetails: [],
    reviews: [],
    blockHistory: [],
    documents: [],
    blockState: "clear",
    request: null,
    ...overrides,
  };
}

describe("owner statusLabel", () => {
  it("names an incomplete pharmacy", () => {
    expect(statusLabel("incomplete")).toBe("Incomplete");
  });

  it("names the other statuses, slots, and sections", () => {
    expect(statusLabel("rejected")).toBe("Rejected");
    expect(statusLabel("pending_compliance")).toBe("Compliance review");
    expect(statusLabel("pending_admin")).toBe("Final review");
    expect(statusLabel("approved")).toBe("Approved");
    expect(statusLabel("other")).toBe("other");
    expect(blockLabel("requested")).toBe("Block requested");
    expect(blockLabel("blocked")).toBe("Blocked");
    expect(blockLabel("clear")).toBe("Active");
    expect(slotLabel("gst")).toBe("GST certificate");
    expect(
      ["pending_compliance", "pending_admin", "rejected", "approved", "incomplete"].map(statusTone),
    ).toEqual(["warn", "warn", "bad", "good", "quiet"]);
    expect((["requested", "blocked", "clear"] as const).map(blockTone)).toEqual([
      "warn",
      "bad",
      "quiet",
    ]);
    expect(slotLabel("other")).toBe("other");
    expect(missingSlots([{ slot: "gst", contentType: "image/png", url: "/a" }])).not.toContain(
      "gst",
    );
    expect(stageName("compliance")).toBe("Compliance");
    expect(stageName("admin")).toBe("Final review");
    expect(stageName("other")).toBe("other");
    expect(decisionName("approve")).toBe("Approved");
    expect(decisionName("reject")).toBe("Rejected");
    expect(decisionName("hold")).toBe("hold");
    expect(textValue(null)).toBe("—");
    expect(textValue("  ")).toBe("—");
    expect(textValue(" Ada ")).toBe("Ada");
    expect(yesNo(true)).toBe("Yes");
    expect(yesNo(false)).toBe("No");
    expect(listValue([])).toBe("—");
    expect(listValue(undefined)).toBe("—");
    expect(listValue(["A", "B"])).toBe("A, B");
    expect(formatWhen("not-a-date")).toBe("not-a-date");
    expect(formatWhen("2026-01-02T03:04:00Z")).not.toBe("2026-01-02T03:04:00Z");
    expect(rowName(" Ada ", "999")).toBe("Ada");
    expect(rowName(" ", "999")).toBe("999");
    expect(rowName(null, "999")).toBe("999");

    const sparse = ownerSections(owner(), true).flatMap((section) => section.rows);
    expect(sparse.find((row) => row.label === "Map pin")?.value).toBe("—");
    const full = ownerSections(
      owner({
        latitude: 1,
        longitude: 2,
        createdAt: "2026-01-02T03:04:00Z",
        submittedAt: "2026-01-03T03:04:00Z",
        rejection: { stage: "compliance", comment: "missing" },
        businessTypes: ["Retail"],
        extraDetails: [{ label: "Floor", value: "2" }],
      }),
      false,
    );
    expect(full.some((section) => section.title === "Extra details")).toBe(true);
    expect(sparse.some((row) => row.label === "GSTIN")).toBe(true);
    expect(sparse.find((row) => row.label === "Account")?.value).toBe("Active");
    // 01 AC-3
    expect(full.some((section) => section.title === "Licences")).toBe(false);
    expect(full[0]?.rows.find((row) => row.label === "Rejection")?.value).toContain("Compliance");
    expect(
      ownerSections(owner({ rejection: { stage: "other", comment: "" } }), true)[0]?.rows.find(
        (row) => row.label === "Rejection",
      )?.value,
    ).toContain("other");
  });
});
