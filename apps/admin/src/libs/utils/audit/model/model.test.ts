import { describe, expect, it } from "vitest";
import type { SensitiveView } from "@/libs/types/audit";
import {
  ACTION_OPTIONS,
  actionLabel,
  changes,
  dayBeforePeriod,
  kindLabel,
  lastDays,
  markLabel,
  periodOf,
  periodUntil,
  phaseLabel,
  recordLabel,
  recordTarget,
  shortRecordId,
  valueText,
  viewDetail,
  viewTarget,
} from "./model";

const view = (patch: Partial<SensitiveView>): SensitiveView => ({
  id: "view",
  at: "2026-12-24T04:30:00Z",
  personId: "staff",
  person: "Nia",
  pharmacyId: "pharm-1",
  subjectId: "rider-1",
  subject: "Ria",
  kind: "prescription",
  recordId: "record-1",
  detail: null,
  reason: null,
  refused: false,
  ...patch,
});

describe("audit labels", () => {
  it("names what it knows and writes a new code as words", () => {
    expect(actionLabel("payout.paid")).toBe("Mark payment as paid");
    expect(actionLabel("order.urgent_mark")).toBe("Order urgent mark");
    expect(recordLabel("medicine_request")).toBe("Medicine request");
    expect(recordLabel("price_rule")).toBe("Price rule");
    expect(markLabel("single_admin")).toBe("One admin alone");
    expect(markLabel("two_admins")).toBe("Two admins");
    expect(kindLabel("rider.number_view")).toBe("Rider number");
    expect(kindLabel("new_kind")).toBe("New kind");
    expect(ACTION_OPTIONS[0]).toEqual(["", "All"]);
    expect(ACTION_OPTIONS[1]).toEqual(["admin.create", "Add an admin"]);
  });

  it("shortens only a long id", () => {
    expect(shortRecordId("0f8fad5b-d9cb-469f-a165-70867728950e")).toBe("0f8fad5b");
    expect(shortRecordId("all")).toBe("all");
    expect(
      shortRecordId("0f8fad5b-d9cb-469f-a165-70867728950e,7c9e6679-7425-40de-944b-e07fc1f90ae7"),
    ).toBe("0f8fad5b, 7c9e6679");
  });
});

it("names how a catalogue change ended", () => {
  expect(["started", "failed", "done", null].map(phaseLabel)).toEqual([
    "Started",
    "Not saved",
    null,
    null,
  ]);
});

describe("audit links", () => {
  it("opens the person for a view of a staff number or document", () => {
    for (const kind of ["staff_document", "staff.number_view"]) {
      expect(viewTarget(view({ kind, subjectId: "s-1" }))).toEqual({
        to: "/users/s-1",
        right: "staff:read",
      });
    }
  });

  it("opens the record of a row when it has a page", () => {
    expect(recordTarget("order", "a")).toEqual({ to: "/orders/a", right: "orders:read" });
    expect(recordTarget("order", null)).toBeNull();
    expect(recordTarget("payment", "a")).toEqual({
      to: "/payouts/payments/a",
      right: "payouts:read",
    });
    expect(recordTarget("payout", "a")).toBeNull();
    expect(recordTarget("chat", "a")).toBeNull();
    expect(recordTarget("unknown", "a")).toBeNull();
  });

  it.each([
    [{}, "/prescriptions/record-1"],
    [{ detail: "order" }, "/orders/record-1"],
    [{ kind: "medicine_request" }, "/medicine-requests/record-1"],
    [{ kind: "rider_document" }, "/riders/rider-1"],
    [{ kind: "rider.number_view", recordId: "cashout-1" }, "/riders/rider-1"],
    [{ kind: "pharmacy_document" }, "/pharmacies/pharm-1"],
    [{ kind: "support_photo", detail: "case case-1" }, "/support/cases/case-1"],
    [{ kind: "support_photo" }, undefined],
    [{ kind: "patient" }, undefined],
  ])("opens what was seen for %j", (patch, to) => {
    expect(viewTarget(view(patch))?.to).toBe(to);
  });

  it.each([
    [{}, ""],
    [{ detail: "page 2" }, "Page 2"],
    [{ detail: "order" }, "File of an order"],
    [{ kind: "rider_document", detail: "driving_licence" }, "Driving licence"],
    [{ kind: "rider_document", detail: "photo 1" }, "Vehicle photo"],
    [{ kind: "pharmacy_document", detail: "gst" }, "GST certificate"],
    [{ kind: "rider.number_view", detail: "upiId" }, "UPI"],
    [{ kind: "support_photo", detail: "case case-1" }, ""],
  ])("names the part that was seen for %j", (patch, text) => {
    expect(viewDetail(view(patch))).toBe(text);
  });
});

describe("audit days", () => {
  it("counts in India time and never asks for more than 92 days", () => {
    // 19:00 UTC is the next day in India.
    expect(lastDays(30, Date.parse("2026-12-23T19:00:00Z"))).toEqual({
      from: "2026-11-25",
      to: "2026-12-24",
    });
    expect(periodUntil("2026-12-24")).toEqual({ from: "2026-09-24", to: "2026-12-24" });
    expect(dayBeforePeriod({ from: "2026-09-24", to: "2026-12-24" })).toBe("2026-09-23");
  });

  it("replaces a day that the address got wrong", () => {
    const month = lastDays(30);
    expect(periodOf({ from: "2026-02-01", to: "2026-02-28" })).toEqual({
      from: "2026-02-01",
      to: "2026-02-28",
    });
    expect(periodOf({ from: "2026-02-31", to: "soon" })).toEqual(month);
  });
});

describe("before and after", () => {
  it("shows each changed field with both sides", () => {
    expect(changes({ status: "due" }, { status: "paid", perOrderRupees: 30 })).toEqual([
      { field: "Per order rupees", before: "—", after: "30" },
      { field: "Status", before: "Due", after: "Paid" },
    ]);
    expect(changes(null, { mrp: "18.00" })[0]?.field).toBe("MRP");
    expect(changes(null, null)).toEqual([]);
    const id = "0f8fad5b-d9cb-469f-a165-70867728950e";
    expect(changes({ riderId: id }, { riderId: null }, { [id]: "Ravi" })).toEqual([
      { field: "Rider id", before: "Ravi (0f8fad5b)", after: "—" },
    ]);
    expect(changes({ active: true }, null)).toEqual([
      { field: "Active", before: "Yes", after: "—" },
    ]);
  });

  it("writes each kind of value as text", () => {
    expect(valueText(false)).toBe("No");
    expect(valueText([])).toBe("—");
    expect(valueText(["finance", "sales"])).toBe("finance, sales");
    expect(valueText([{ orderCount: 5, bonusRupees: "50" }, { orderCount: 9 }])).toBe(
      "Order count: 5 · Bonus rupees: 50\nOrder count: 9",
    );
    expect(valueText("2026-12-24T04:30:00Z")).toBe("24 Dec 2026, 10:00 am");
  });

  it("writes codes as words, and leaves typed text and unknown ids alone", () => {
    expect(valueText("pending_compliance", "reviewStatus")).toBe("Pending compliance");
    expect(valueText("RIDER_ASSIGNED", "status")).toBe("Rider assigned");
    expect(valueText("pct", "discountType")).toBe("Percent");
    expect(valueText("rider.number_view", "kind")).toBe("Rider number");
    expect(valueText(["finance", "sales"], "roles")).toBe("Finance, Sales");
    expect(valueText("welcome_offer", "title")).toBe("welcome_offer");
    expect(valueText({ pharmacyIds: ["a-1", "b-2"] }, "", { "a-1": "City Care" })).toBe(
      "Pharmacy ids: City Care (a-1), b-2",
    );
  });
});
