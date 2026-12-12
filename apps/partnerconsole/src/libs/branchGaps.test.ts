import { describe, expect, it } from "vitest";
import { openingHoursFrom } from "@/components/organisms/OpeningHours";
import {
  addProduct,
  chooseBatch,
  chargeBlockReason,
  priceLine,
  searchResults,
  setQuantity,
  stockWarning,
  winningOffer,
  type CartLine,
} from "@/libs/utils/billingUtils/model";
import {
  doctorDepartmentChoices,
  filterDepartments,
  parentChoices,
  payload as departmentPayload,
  type Department,
} from "@/libs/utils/departmentsUtils/model";
import {
  blankDraft as blankDistributor,
  draftErrors,
  draftFromDistributor,
  filterDistributors,
  formatWhen as distributorWhen,
  outstandingTone,
  payload as distributorPayload,
  type Distributor,
} from "@/libs/utils/distributorsUtils/model";
import {
  blankDraft as blankDoctor,
  payload as doctorPayload,
  toFormData,
} from "@/libs/utils/doctorsUtils/model";
import {
  displayPartyName,
  downloadFile as downloadExpense,
  expenseCsv,
  expensePdf,
  expenseRange,
  EXPENSE_PRESETS,
  type ExpenseRow,
} from "@/libs/utils/expensesUtils/model";
import {
  expiryLabel,
  expiryTone,
  inventoryCsv,
  isExpired,
  matches,
  onlineAmounts,
  onlinePriceProblem,
  type InventoryProduct,
} from "@/libs/utils/inventoryUtils/model";
import {
  deliveryLabel,
  formatWhen as orderWhen,
  money as orderMoney,
  paymentLabel,
  statusLabel,
  statusTone,
} from "@/libs/utils/onlineOrdersUtils/model";
import {
  discountLabel,
  draftFromOffer,
  draftIsValid,
  offerSaveHint,
  payload as offerPayload,
  type Offer,
} from "@/libs/utils/offersUtils/model";
import {
  blankOnlineDraft,
  draftFromOnline,
  onlineDiscountLabel,
  onlineProblem,
  onlineWindowLabel,
  toOnlineFormData,
  type OnlineOffer,
} from "@/libs/utils/offersUtils/online";
import {
  formFromApplication,
  isDirty,
  toFormData as profileFormData,
  type ProfileApplication,
} from "@/libs/utils/profileUtils/model";
import {
  draftReady,
  formatWhen as purchaseWhen,
  lineComplete,
  moneyTone,
  purchasePayload,
  type DraftLine,
} from "@/libs/utils/purchasesUtils/model";
import {
  downloadFile as downloadReport,
  inr,
  reportCell,
  reportRange,
} from "@/libs/utils/reportsUtils/model";
import {
  payLabel,
  refundAmount,
  returnBlockReason,
  returnDraft,
  type SaleLine,
} from "@/libs/utils/salesUtils/model";
import {
  daysIn,
  formatWhen as wardWhen,
  suggestUhid,
  timeAgo,
  wardPayload,
} from "@/libs/utils/wardsUtils/model";
import type { PatientRow } from "@/libs/utils/patientsUtils/model";
import { downloadSample, draftFromCsv, parsePurchaseCsv } from "@/screens/purchases/model/csv";
import { auditCsv, matchesRack } from "@/screens/racks/model/model";
import {
  applyPatch,
  applicationForm,
  draftFromApplication,
  emptyDraft,
} from "@/screens/setup/model/draft";
import { stepIssue } from "@/screens/setup/model/setupValidation";
import {
  DOCUMENT_SLOTS,
  type PharmacyApplication,
  type SetupDraft,
} from "@/libs/utils/setupUtils/types";
import {
  download,
  exportCsv,
  exportText,
  messageHref,
  rupee,
  segmentLabel,
} from "@/screens/patients/model/patientsView";

const today = new Date("2026-11-12T10:00:00+05:30");

function product(overrides: Partial<InventoryProduct> = {}): InventoryProduct {
  return {
    productId: "med-a",
    name: "Crocin",
    marketer: "GSK",
    composition: "Paracetamol",
    form: "Tablet",
    pack: "Strip",
    type: "allopathy",
    reorderLevel: 20,
    rack: "A1",
    rackAlt: "B2",
    prescriptionRequired: false,
    batches: [{ batchNo: "B1", expiry: "2027-06", qty: 5, rate: "10.00", mrp: "30.00", gst: 12 }],
    ...overrides,
  };
}

function line(overrides: Partial<CartLine> = {}): CartLine {
  return {
    key: "line-1",
    productId: "med-a",
    batchNo: "B1",
    qty: 1,
    discountType: "none",
    discountValue: 0,
    ...overrides,
  };
}

function offer(overrides: Partial<Offer>): Offer {
  return {
    id: "OFR-002",
    title: "Ten",
    code: "TEN",
    type: "pct",
    value: 10,
    scope: "all",
    target: null,
    active: true,
    itemCount: 1,
    ...overrides,
  };
}

describe("billing branches", () => {
  it("searches, adds, merges, prices, and blocks a charge", () => {
    const twin = product({
      batches: [
        { batchNo: "B2", expiry: "2027-06", qty: 4, rate: "10", mrp: "30", gst: 12 },
        { batchNo: "B1", expiry: "2027-06", qty: 5, rate: "10", mrp: "30", gst: 12 },
      ],
    });
    expect(searchResults([twin], "  ")).toEqual([]);
    expect(searchResults([product({ composition: null }), twin], "crocin")).toHaveLength(2);
    expect(searchResults([twin], "med-a")[0]?.productId).toBe("med-a");

    expect(addProduct([], product({ prescriptionRequired: null }), today).error).toMatch(/unknown/);
    expect(
      addProduct(
        [],
        product({
          batches: [{ batchNo: "B1", expiry: "2027-06", qty: 2, rate: "10", mrp: "30", gst: null }],
        }),
        today,
      ).error,
    ).toMatch(/GST/);
    expect(
      addProduct(
        [],
        product({
          batches: [{ batchNo: "B0", expiry: "2020-01", qty: 0, rate: "10", mrp: "30", gst: 12 }],
        }),
        today,
      ).error,
    ).toMatch(/stock/);

    const added = addProduct([], twin, today);
    expect(added.lines).toHaveLength(1);
    expect(addProduct([line({ batchNo: null })], twin, today).error).toBeNull();
    expect(addProduct([line({ batchNo: "GONE" })], twin, today).lines).toHaveLength(2);
    expect(addProduct([line({ qty: 5 })], twin, today).error).toMatch(/Only/);
    expect(
      addProduct([line({ qty: 1 }), line({ key: "line-9", productId: "other" })], twin, today)
        .lines[0]?.qty,
    ).toBe(2);

    expect(chooseBatch([line()], "missing", "B1", twin, today)).toHaveLength(1);
    expect(chooseBatch([line()], "line-1", "NOPE", twin, today)[0]?.batchNo).toBe("B1");
    expect(
      chooseBatch(
        [line(), line({ key: "line-9", productId: "other" })],
        "line-1",
        "B2",
        twin,
        today,
      )[0]?.batchNo,
    ).toBe("B2");
    const merged = chooseBatch(
      [
        line({ key: "line-1", batchNo: "B1", qty: 1 }),
        line({ key: "line-2", batchNo: "B2", qty: 2 }),
        line({ key: "line-3", productId: "other" }),
      ],
      "line-1",
      "B2",
      twin,
      today,
    );
    expect(merged).toHaveLength(2);
    expect(merged.find((row) => row.key === "line-2")?.qty).toBe(3);

    expect(setQuantity([line()], "line-1", Number.NaN)).toHaveLength(1);
    const priced = priceLine([offer({})], "med-a", 30, 1);
    expect(priced.net).toBeGreaterThan(0);

    const weaker = offer({ id: "OFR-001", value: 5 });
    const tied = offer({ id: "OFR-009", value: 10 });
    const productOffer = offer({ id: "OFR-003", scope: "product", target: "med-a", value: 10 });
    expect(
      winningOffer(
        [
          offer({ active: false }),
          offer({ scope: "product", target: "other" }),
          offer({ value: 0 }),
          tied,
          weaker,
          productOffer,
        ],
        "med-a",
        30,
      )?.id,
    ).toBe("OFR-003");
    expect(winningOffer([offer({ id: "PLAIN", value: 10 })], "med-a", 30)?.id).toBe("PLAIN");

    const checkout = {
      lines: [line()],
      products: [product({ prescriptionRequired: true })],
      patientName: "Ada",
      patientPhone: "9876543210",
      prescribedBy: "",
      prescriptionNumber: "",
      today,
    };
    expect(chargeBlockReason({ ...checkout, products: [] })).toMatch(/batch/);
    expect(chargeBlockReason({ ...checkout, lines: [line({ batchNo: null })] })).toMatch(/batch/);
    expect(chargeBlockReason({ ...checkout, lines: [line({ batchNo: "OLD" })] })).toMatch(
      /quantity/,
    );
    expect(chargeBlockReason({ ...checkout, lines: [line({ qty: 0 })] })).toMatch(/quantity/);
    expect(chargeBlockReason(checkout)).toMatch(/doctor/);
    expect(chargeBlockReason({ ...checkout, prescribedBy: "Rao" })).toMatch(/prescription number/);
    expect(
      chargeBlockReason({ ...checkout, prescribedBy: "Rao", prescriptionNumber: "RX1" }),
    ).toBeNull();

    const split = product({
      batches: [
        { batchNo: "B1", expiry: "2027-06", qty: 1, rate: "10", mrp: "30", gst: 12 },
        { batchNo: "B2", expiry: "2027-08", qty: 3, rate: "10", mrp: "30", gst: 12 },
      ],
    });
    expect(
      stockWarning(
        [line({ key: "line-1", qty: 1 }), line({ key: "line-2", batchNo: "B1", qty: 1 })],
        [split],
        today,
      )?.lines,
    ).toBeTruthy();
    expect(
      stockWarning(
        [line({ key: "line-1", qty: 4 }), line({ key: "line-x", productId: "other" })],
        [split],
        today,
      )?.message,
    ).toMatch(/batch/);
    expect(
      stockWarning(
        [line({ key: "line-2", batchNo: "B2", qty: 3 }), line({ qty: 5 })],
        [
          product({
            batches: [
              { batchNo: "B1", expiry: "2027-06", qty: 2, rate: "10", mrp: "30", gst: 12 },
              { batchNo: "B2", expiry: "2027-08", qty: 1, rate: "10", mrp: "30", gst: 12 },
            ],
          }),
        ],
        today,
      )?.lines,
    ).toBeNull();
    expect(
      stockWarning([line({ batchNo: null }), line({ productId: "missing" })], [split], today),
    ).toBeNull();
    expect(stockWarning([line({ batchNo: "OLD" })], [split], today)).toBeNull();
  });
});

describe("remaining model branches", () => {
  it("covers offers, expenses, inventory, sales, and wards", () => {
    expect(draftFromOffer({ ...offer({}), target: null }).target).toBe("");
    expect(
      draftIsValid({ title: "", code: "", type: "pct", value: "10", scope: "all", target: "" }),
    ).toBe(false);
    expect(
      draftIsValid({
        title: "Ten",
        code: "TEN",
        type: "pct",
        value: "0",
        scope: "all",
        target: "",
      }),
    ).toBe(false);
    expect(
      draftIsValid({
        title: "Ten",
        code: "TEN",
        type: "pct",
        value: "150",
        scope: "all",
        target: "",
      }),
    ).toBe(false);
    expect(
      draftIsValid({
        title: "Ten",
        code: "TEN",
        type: "pct",
        value: "10",
        scope: "product",
        target: "",
      }),
    ).toBe(false);
    expect(
      draftIsValid({
        title: "Ten",
        code: "TEN",
        type: "flat",
        value: "10.5",
        scope: "product",
        target: "med-a",
      }),
    ).toBe(true);
    const invalid = {
      title: "Ten",
      code: "",
      type: "pct" as const,
      value: "10",
      scope: "all" as const,
      target: "",
    };
    expect(offerSaveHint(invalid)).toMatch(/code/);
    expect(offerSaveHint({ ...invalid, code: "TEN", title: "" })).toMatch(/title/);
    expect(offerSaveHint({ ...invalid, code: "TEN", value: "150" })).toMatch(/100/);
    expect(offerSaveHint({ ...invalid, code: "TEN", scope: "product", target: "" })).toMatch(
      /product/,
    );
    expect(offerSaveHint({ ...invalid, code: "TEN", value: "nope" })).toMatch(/required/);
    expect(
      offerSaveHint({
        title: "Ten",
        code: "TEN",
        type: "pct",
        value: "10",
        scope: "all",
        target: "",
      }),
    ).toBeNull();
    expect(
      offerPayload({
        title: "Ten",
        code: "ten",
        type: "pct",
        value: "10",
        scope: "all",
        target: "x",
      }).target,
    ).toBeNull();
    expect(
      offerPayload({
        title: "Ten",
        code: "ten",
        type: "flat",
        value: "10",
        scope: "product",
        target: "med-a",
      }).target,
    ).toBe("med-a");
    expect(discountLabel("pct", 10)).toContain("%");
    expect(discountLabel("flat", 10.5)).toContain("₹");

    const online = { ...blankOnlineDraft(), code: "SAVE10", title: "Save ten" };
    expect(onlineProblem({ ...online, code: "" }, false)?.id).toBe("online-code");
    expect(onlineProblem({ ...online, code: "!!" }, false)?.message).toMatch(/letters/);
    expect(onlineProblem({ ...online, title: "  " }, false)?.id).toBe("online-title");
    expect(onlineProblem({ ...online, title: "x".repeat(81) }, false)?.message).toMatch(/long/);
    expect(onlineProblem({ ...online, discountValue: "" }, false)?.message).toMatch(/zero/);
    expect(onlineProblem({ ...online, discountValue: "150" }, false)?.message).toMatch(/100/);
    expect(onlineProblem({ ...online, maxDiscount: "0" }, false)?.id).toBe("online-max");
    expect(
      onlineProblem(
        { ...online, discountType: "flat", discountValue: "10", maxDiscount: "0" },
        false,
      ),
    ).toBeNull();
    expect(onlineProblem({ ...online, minOrder: "0" }, false)?.id).toBe("online-min");
    expect(onlineProblem({ ...online, maxRedemptions: "0" }, false)?.id).toBe("online-uses");
    expect(onlineProblem({ ...online, maxPerCustomer: "x" }, false)?.id).toBe(
      "online-per-customer",
    );
    expect(onlineProblem({ ...online, startsAt: "nope" }, false)?.id).toBe("online-starts");
    expect(onlineProblem({ ...online, endsAt: "nope" }, false)?.id).toBe("online-ends");
    expect(
      onlineProblem({ ...online, startsAt: "2026-06-02T10:00", endsAt: "2026-06-01T10:00" }, false)
        ?.message,
    ).toMatch(/after/);
    expect(onlineProblem(online, true)?.id).toBe("online-banner");
    const gif = new File(["g"], "a.gif", { type: "image/gif" });
    const jpeg = new File(["j"], "a.jpg", { type: "image/jpeg" });
    expect(onlineProblem({ ...online, banner: gif }, false)?.message).toMatch(/JPEG/);
    expect(onlineProblem({ ...online, banner: jpeg }, true)).toBeNull();
    expect(toOnlineFormData(online).get("banner")).toBeNull();
    expect(
      toOnlineFormData({
        ...online,
        banner: jpeg,
        discountType: "flat",
        startsAt: "2026-06-01T10:00",
        endsAt: "2026-06-02T10:00",
        maxRedemptions: "2",
        minOrder: "100",
      }).get("banner"),
    ).toBeTruthy();
    const published: OnlineOffer = {
      id: "c1",
      code: "SAVE10",
      title: "Save",
      discountType: "pct",
      discountValue: "10.00",
      maxDiscount: "50.00",
      minOrder: null,
      startsAt: "not-a-date",
      endsAt: null,
      maxRedemptions: null,
      maxPerCustomer: null,
      active: true,
      redemptions: 0,
      banner: { contentType: "image/jpeg", url: "https://cdn.example/a.jpg" },
    };
    expect(draftFromOnline(published).maxPerCustomer).toBe("");
    expect(draftFromOnline({ ...published, maxPerCustomer: 2 }).maxPerCustomer).toBe("2");
    expect(
      draftFromOnline({
        ...published,
        startsAt: "2026-06-01T04:30:00Z",
        maxDiscount: null,
        minOrder: "20.00",
        maxRedemptions: 3,
      }).startsAt,
    ).toContain("2026");
    expect(onlineDiscountLabel(published)).toContain("up to");
    expect(onlineDiscountLabel({ ...published, maxDiscount: null })).toContain("% OFF");
    expect(onlineDiscountLabel({ ...published, discountType: "flat" })).toContain("₹");
    expect(onlineWindowLabel(null, null)).toBe("Always");
    expect(onlineWindowLabel("2026-06-01T04:30:00Z", null)).toContain("No end");
    expect(onlineWindowLabel(null, "not-a-date")).toContain("Now");
    expect(onlineWindowLabel("2026-06-01T04:30:00Z", "2026-06-02T04:30:00Z")).toContain("–");

    for (const preset of EXPENSE_PRESETS)
      expect(expenseRange(preset.key, "2026-06-15").from).toBeTruthy();
    expect(expenseRange("prev-month", "2026-01-15").from).toBe("2025-12-01");
    expect(expenseRange("prev-quarter", "2026-01-15").from).toBe("2025-10-01");
    expect(expenseRange("prev-quarter", "2026-05-15").from).toBe("2026-01-01");
    expect(expenseRange("prev-fy", "2026-02-15").from).toBe("2024-04-01");
    expect(expenseRange("this-fy", "2026-02-15").from).toBe("2025-04-01");
    expect(expenseRange("custom", "2026-06-15").label).toContain("-");
    expect(expenseRange("custom", "2026-06-15", "2026-01-01", "2026-02-01").from).toBe(
      "2026-01-01",
    );
    expect(expenseRange("today", "2026").from).toBeTruthy();
    expect(expenseRange("today", "2026-01").from).toBeTruthy();
    expect(displayPartyName("   ")).toBe("");
    const expense: ExpenseRow = {
      number: "E1",
      spentOn: "2026-01-15",
      party: 'Ada, "Boss"',
      category: "Rent",
      paymentMode: "cash",
      amount: "10.00",
      gst: 0,
      note: null,
    };
    expect(expenseCsv([expense])).toContain('""');
    expect(expensePdf([])).toContain("obj");
    downloadExpense("expenses.csv", "a", "text/csv");

    const bare = product({
      composition: null,
      marketer: null,
      rack: null,
      rackAlt: null,
      batches: [],
    });
    expect(
      isExpired(
        product({
          batches: [{ batchNo: "B0", expiry: "2020-01", qty: 1, rate: "1", mrp: "1", gst: 0 }],
        }),
      ),
    ).toBe(true);
    expect(expiryTone("nope", today)).toBe("gray");
    expect(expiryTone("2020-01", today)).toBe("rose");
    expect(expiryLabel("2020-01", today)).toContain("exp");
    expect(expiryLabel("2027-01", today)).toContain("mo");
    expect(expiryLabel("2030-01", today)).toBe("2030-01");
    expect(matches(bare, "all", "missing", today)).toBe(false);
    expect(
      matches(
        product({
          reorderLevel: 100,
          batches: [{ batchNo: "B1", expiry: "2027-06", qty: 1, rate: "1", mrp: "1" }],
        }),
        "low",
        "",
        today,
      ),
    ).toBe(true);
    expect(matches(product({ batches: [] }), "out", "", today)).toBe(true);
    expect(matches(product(), "expiring", "", today)).toBe(false);
    expect(
      matches(
        product({ batches: [{ batchNo: "B0", expiry: "2020-01", qty: 1, rate: "1", mrp: "1" }] }),
        "expired",
        "",
        today,
      ),
    ).toBe(true);
    expect(matches(product(), "all", "", today)).toBe(true);
    expect(onlineAmounts("nope", "1")).toEqual({ onlineMrp: "nope", onlinePrice: "1.00" });
    expect(onlineAmounts("1.5", "nope").onlinePrice).toBe("nope");
    expect(onlineAmounts(`${"9".repeat(11)}`, "1").onlineMrp).toContain("9");
    expect(onlinePriceProblem("nope", "1")).toMatch(/MRP/);
    expect(onlinePriceProblem("10", "nope")).toMatch(/price/);
    expect(onlinePriceProblem("10", "12")).toMatch(/exceed/);
    expect(onlinePriceProblem("10", "8")).toBeNull();
    expect(
      inventoryCsv([
        product({ name: 'Ada "Plus"', type: null, onlineMrp: null, onlinePrice: null }),
      ]),
    ).toContain('""');

    const sale = (overrides: Partial<SaleLine> = {}): SaleLine => ({
      position: 0,
      productId: "p",
      name: "Crocin",
      composition: null,
      batchNo: "B1",
      expiry: "2027-06",
      qty: 2,
      returnedQty: null,
      mrp: "10",
      unitPrice: "8.00",
      gst: 12,
      amount: "16.00",
      ...overrides,
    });
    expect(payLabel("cash")).toBe("Cash");
    expect(payLabel("credit")).toBe("Credit");
    expect(payLabel(null)).toBe("—");
    expect(refundAmount([sale()], "0", [{ position: 9, qty: 1 }])).toBe("0.00");
    expect(refundAmount([sale()], "0", [{ position: 0, qty: 0 }])).toBe("0.00");
    const returned = returnDraft([sale()], { 0: "" }, "0");
    expect(returned.ready).toBe(false);
    expect(returnDraft([sale()], { 0: "1" }, "1.00").ready).toBe(true);
    expect(returnDraft([sale()], { 0: "x" }, "0").rows[0]?.ok).toBe(false);
    expect(returnBlockReason([sale()], { 0: "1" }, "0")).toBeNull();
    expect(returnBlockReason([sale()], { 0: "9" }, "0")).toMatch(/more than sold/);
    expect(returnBlockReason([sale()], {}, "0")).toMatch(/quantity/);

    const ward = {
      name: "General",
      code: "gen",
      floor: "",
      category: "General" as const,
      beds: "4",
      sister: "",
      dailyRate: "",
      bedsHeld: "",
      underMaintenance: false,
      maintenanceNote: "",
    };
    expect(wardPayload(ward).floor).toBeNull();
    expect(
      wardPayload({
        ...ward,
        floor: "1",
        sister: "Ada",
        dailyRate: "100",
        bedsHeld: "1",
        maintenanceNote: "Paint",
      }).floor,
    ).toBe("1");
    expect(daysIn("nope", Date.now())).toBe(1);
    const now = Date.parse("2026-06-15T12:00:00Z");
    expect(timeAgo("2026-06-15T12:00:00Z", now)).toBe("just now");
    expect(timeAgo("2026-06-15T11:30:00Z", now)).toContain("min");
    expect(timeAgo("2026-06-15T08:00:00Z", now)).toContain("hr");
    expect(timeAgo("2026-06-01T12:00:00Z", now)).toContain("d ago");
    expect(wardWhen("nope")).toBe("—");
    expect(suggestUhid(2)).toBe("UHID-100403");
  });

  it("covers departments, distributors, doctors, purchases, reports, and patients", () => {
    const parent: Department = {
      id: "med",
      name: "Medicine",
      code: "MED",
      description: null,
      isActive: true,
      displayOrder: 1,
      parent: null,
    };
    const child: Department = {
      id: "card",
      name: "Cardiology",
      code: "CARD",
      description: null,
      isActive: false,
      displayOrder: 2,
      parent: { id: "med", name: "Medicine", code: "MED" },
    };
    const back: Department = {
      ...parent,
      id: "echo",
      parent: { id: "card", name: "Cardiology", code: "CARD" },
    };
    const loopA: Department = { ...parent, id: "a", parent: { id: "b", name: "B", code: "B" } };
    const loopB: Department = { ...child, id: "b", parent: { id: "a", name: "A", code: "A" } };
    expect(
      filterDepartments([parent, child], { query: "", status: "active" }).map((row) => row.id),
    ).toEqual(["med"]);
    expect(
      departmentPayload({
        name: "ICU",
        code: "ICU",
        description: "",
        parentDepartmentId: "med",
        displayOrder: "1",
        isActive: true,
      }).parentDepartmentId,
    ).toBe("med");
    expect(
      departmentPayload({
        name: "ICU",
        code: "ICU",
        description: "",
        parentDepartmentId: "",
        displayOrder: "1",
        isActive: true,
      }).parentDepartmentId,
    ).toBeNull();
    expect(
      doctorDepartmentChoices([parent], { id: "old", name: "Old", code: "OLD", isActive: false }),
    ).toHaveLength(2);
    expect(doctorDepartmentChoices([child], child).map((row) => row.id)).toEqual(["card"]);
    expect(doctorDepartmentChoices([parent], null)).toHaveLength(1);
    expect(parentChoices([loopA, loopB], "a").map((row) => row.id)).not.toContain("a");
    expect(parentChoices([parent, child, back], null)).toHaveLength(3);

    const long = "x".repeat(400);
    const distributorDraft = {
      ...blankDistributor(),
      name: long,
      phone: long,
      email: "not-an-email",
      gstin: "BAD",
      contactPerson: long,
      drugLicenceNumber: long,
      address: long,
      city: long,
      state: long,
    };
    expect(draftErrors(distributorDraft).name).toMatch(/long/);
    expect(
      distributorPayload({
        ...blankDistributor(),
        name: "Med",
        phone: "9876543210",
        openingBalance: "nope",
      }).openingBalance,
    ).toBe(0);
    expect(
      distributorPayload({
        ...blankDistributor(),
        name: "Med",
        phone: "9876543210",
        contactPerson: "Ada",
        email: "a@b.co",
        gstin: "29abcde1234f1z5",
      }).gstin,
    ).toBe("29ABCDE1234F1Z5");
    const row: Distributor = {
      id: "d1",
      name: "MedSupply",
      contactPerson: null,
      phone: "9876543210",
      email: "a@b.co",
      gstin: null,
      drugLicenceNumber: null,
      address: null,
      city: null,
      state: null,
      paymentTerms: "30 days credit",
      openingBalance: 0,
      outstanding: -5,
      active: true,
      showInPurchases: true,
    };
    expect(draftFromDistributor(row).contactPerson).toBe("");
    expect(filterDistributors([row], "a@b.co")).toHaveLength(1);
    expect(filterDistributors([row], "   ")).toHaveLength(1);
    expect(outstandingTone(-1)).toBe("text-green");
    expect(distributorWhen("nope")).toBe("—");

    const photo = new File(["p"], "a.png", { type: "image/png" });
    const body = toFormData(
      { ...blankDoctor(), departmentId: "dep-1" },
      [{ id: "doc-1", documentType: "licence", fileName: "a.pdf", verificationStatus: "pending" }],
      photo,
      true,
      [{ documentType: " licence ", verificationStatus: "verified", file: photo }],
    );
    expect(body.get("photo")).toBeTruthy();
    expect(body.get("departmentId")).toBe("dep-1");
    expect(toFormData(blankDoctor(), [], null, false, []).get("departmentId")).toBe("");
    expect(doctorPayload(blankDoctor(), []).code).toBe("");

    const draftLine = (patch: Partial<DraftLine> = {}): DraftLine => ({
      key: "1",
      productId: "p",
      name: "Crocin",
      batchNo: "B1",
      expiry: "2027-06",
      qty: "1",
      freeQty: "",
      rate: "10",
      mrp: "12",
      gst: "12",
      ...patch,
    });
    expect(moneyTone(1)).toContain("b4232a");
    expect(moneyTone(-1)).toBe("text-green");
    expect(moneyTone(0)).toBe("text-dark");
    expect(purchaseWhen("nope")).toBe("—");
    expect(lineComplete(draftLine())).toBe(true);
    expect(lineComplete(draftLine({ rate: "nope" }))).toBe(false);
    expect(
      purchasePayload({
        distributorId: "d",
        invoiceNo: "INV",
        invoiceDate: "2026-01-15",
        lines: [draftLine()],
      }).lines[0]?.freeQty,
    ).toBe(0);
    expect(draftReady({ distributorId: "", invoiceNo: "", invoiceDate: "", lines: [] })).toBe(
      false,
    );
    expect(
      draftReady({
        distributorId: "d",
        invoiceNo: "INV",
        invoiceDate: "2026-01-15",
        lines: [draftLine()],
      }),
    ).toBe(true);

    expect(reportRange("today", "nope")).toBeNull();
    expect(reportRange("today", "2026-06-15")?.from).toBe("2026-06-15");
    expect(reportRange("year", "2026-06-15")?.from).toBe("2026-01-01");
    expect(reportRange("all", "2026-06-15")?.from).toBe("2000-01-01");
    expect(reportRange("custom", "2026-06-15", "", "")).toBeNull();
    expect(inr("nope")).toContain("0.00");
    expect(reportCell(12, false)).toBe("12");
    downloadReport("report.csv", "a", "text/csv");

    const patient: PatientRow = {
      phone: "9876543210",
      name: "Ada",
      orders: 1,
      spent: "nope",
      units: 1,
      lastAt: "2026-01-01",
      rx: false,
      points: 1,
      tier: "silver",
      segments: [],
      creditOutstanding: "0",
      daysSince: 1,
    };
    expect(rupee("nope")).toBe("₹nope");
    for (const segment of [
      "high-value",
      "lapsed",
      "new",
      "credit",
      "regular",
      "chronic",
      "other",
    ]) {
      expect(segmentLabel(segment)).toBeTruthy();
    }
    expect(messageHref("sms", "9876543210", "Hi")).toContain("sms:");
    expect(messageHref("whatsapp", "9876543210", "Hi")).toContain("wa.me");
    expect(exportCsv([patient])).toContain("Ada");
    expect(exportText([patient])).toContain("Ada");
    download("patients.csv", "a", "text/csv");

    for (const status of [
      "confirmation_pending",
      "CONFIRMATION_PENDING",
      "PRESCRIPTION_PENDING",
      "CANCELLED",
      "DELIVERED",
      "ASSIGNING_RIDER",
      "RIDER_ASSIGNED",
      "RIDER_ARRIVED_PHARMACY",
      "RIDER_ON_THE_WAY",
      "RIDER_ARRIVED_CUSTOMER",
      "OTHER",
    ]) {
      expect(statusTone(status)).toBeTruthy();
      expect(statusLabel(status)).toBeTruthy();
    }
    expect(deliveryLabel("home_delivery")).toBe("Home Delivery");
    expect(paymentLabel("cash_on_delivery")).toBe("Cash On Delivery");
    expect(orderWhen("nope")).toBe("nope");
    expect(orderWhen("2026-06-01T04:30:00Z")).toBeTruthy();
    expect(orderMoney(null)).toBe("—");
    expect(orderMoney("")).toBe("—");
    expect(orderMoney("10")).toBe("₹10");
  });
});

describe("setup, racks, purchases csv, and profile", () => {
  it("validates every setup step and patches a draft", () => {
    const stored = DOCUMENT_SLOTS.map((slot) => ({
      slot,
      contentType: "image/png",
      url: "https://files.example/doc",
    }));
    const valid = (): SetupDraft => ({
      ...emptyDraft(),
      pharmacyType: "pharmacy",
      name: "Care",
      tagline: "Late",
      businessTypes: ["Retail Pharmacy"],
      registrationType: "Proprietorship",
      industry: "Pharmacy & Healthcare",
      email: "a@b.co",
      address: "12 Road",
      city: "Bengaluru",
      pincode: "560001",
      state: "Karnataka",
      latitude: 12.9,
      longitude: 77.5,
      gstin: "29ABCDE1234F1Z5",
      pan: "ABCDE1234F",
      drugLicenceNo: "DL1",
      fssaiNo: "FS1",
      tradeLicenceNo: "TL1",
      pharmacistName: "Asha",
      invoicePrefix: "INV",
      terms: "Sold",
      stored,
    });
    for (const step of [1, 2, 3, 4, 5, 6, 7]) expect(stepIssue(valid(), step)).toBeNull();
    const base = valid();
    expect(stepIssue({ ...base, pharmacyType: "" }, 1)).toMatch(/type/);
    expect(stepIssue({ ...base, name: "" }, 1)).toMatch(/name/);
    expect(stepIssue({ ...base, name: "x".repeat(161) }, 1)).toMatch(/name/);
    expect(stepIssue({ ...base, tagline: "x".repeat(161) }, 1)).toMatch(/Tagline/);
    expect(stepIssue({ ...base, businessTypes: ["Nope"] }, 1)).toMatch(/Business/);
    expect(stepIssue({ ...base, registrationType: "" }, 1)).toMatch(/Registration/);
    expect(stepIssue({ ...base, industry: "" }, 1)).toMatch(/Industry/);
    expect(stepIssue({ ...base, email: "" }, 1)).toMatch(/Email/);
    expect(stepIssue({ ...base, latitude: null, longitude: null }, 2)).toMatch(/Pin/);
    expect(stepIssue({ ...base, latitude: 99, longitude: 77 }, 2)).toMatch(/Latitude/);
    expect(stepIssue({ ...base, latitude: 12, longitude: 200 }, 2)).toMatch(/Longitude/);
    expect(stepIssue({ ...base, address: "" }, 3)).toMatch(/address/);
    expect(stepIssue({ ...base, address: "x".repeat(301) }, 3)).toMatch(/address/);
    expect(stepIssue({ ...base, city: "" }, 3)).toMatch(/City/);
    expect(stepIssue({ ...base, city: "x".repeat(81) }, 3)).toMatch(/City/);
    expect(stepIssue({ ...base, pincode: "000" }, 3)).toMatch(/Pincode/);
    expect(stepIssue({ ...base, state: "Nope" }, 3)).toMatch(/State/);
    const without = (slot: string) => base.stored.filter((document) => document.slot !== slot);
    const gif = new File(["g"], "a.gif", { type: "image/gif" });
    const jpg = new File(["j"], "a.jpg", { type: "image/jpg" });
    const bigImage = new File([new Uint8Array(2 * 1024 * 1024 + 1)], "big.jpg", {
      type: "image/jpeg",
    });
    const bigPdf = new File([new Uint8Array(5 * 1024 * 1024 + 1)], "big.pdf", {
      type: "application/pdf",
    });
    expect(stepIssue({ ...base, gstin: "BAD" }, 4)).toMatch(/GSTIN/);
    expect(stepIssue({ ...base, stored: without("gst") }, 4)).toMatch(/GST/);
    expect(stepIssue({ ...base, files: { gst: gif } }, 4)).toMatch(/PDF/);
    expect(stepIssue({ ...base, files: { gst: bigPdf } }, 4)).toMatch(/large/);
    expect(stepIssue({ ...base, pan: "BAD" }, 4)).toMatch(/PAN/);
    expect(stepIssue({ ...base, stored: without("pan") }, 4)).toMatch(/PAN/);
    expect(stepIssue({ ...base, drugLicenceNo: "" }, 4)).toMatch(/Drug/);
    expect(stepIssue({ ...base, drugLicenceNo: "x".repeat(41) }, 4)).toMatch(/Drug/);
    expect(stepIssue({ ...base, stored: without("drug-licence") }, 4)).toMatch(/Drug/);
    expect(stepIssue({ ...base, fssaiNo: "" }, 4)).toMatch(/FSSAI/);
    expect(stepIssue({ ...base, stored: without("fssai") }, 4)).toMatch(/FSSAI/);
    expect(stepIssue({ ...base, tradeLicenceNo: "" }, 4)).toMatch(/Trade/);
    expect(stepIssue({ ...base, stored: without("trade-licence") }, 4)).toMatch(/Trade/);
    expect(stepIssue({ ...base, pharmacistName: "" }, 5)).toMatch(/pharmacist/);
    expect(stepIssue({ ...base, pharmacistName: "x".repeat(161) }, 5)).toMatch(/pharmacist/);
    expect(stepIssue({ ...base, stored: without("pharmacist-certificate") }, 5)).toMatch(
      /Pharmacist/,
    );
    expect(stepIssue({ ...base, invoicePrefix: "!!!" }, 6)).toMatch(/prefix/);
    expect(stepIssue({ ...base, stored: without("signature") }, 6)).toMatch(/Signature/);
    expect(stepIssue({ ...base, files: { signature: gif } }, 6)).toMatch(/image/);
    expect(stepIssue({ ...base, files: { signature: bigImage } }, 6)).toMatch(/large/);
    expect(stepIssue({ ...base, files: { signature: jpg }, terms: "x".repeat(4001) }, 6)).toMatch(
      /Terms/,
    );
    expect(stepIssue({ ...base, files: { logo: gif } }, 6)).toMatch(/Logo/);
    expect(stepIssue({ ...base, files: { logo: bigImage } }, 6)).toMatch(/large/);

    const logo = new File(["a"], "a.png", { type: "image/png" });
    const patched = applyPatch(emptyDraft(), { name: "Care", files: { logo } });
    expect(patched.files.logo).toBe(logo);
    expect(applyPatch(patched, { files: { logo: undefined } }).files.logo).toBeUndefined();
    const hours = openingHoursFrom([
      { day: "monday", closed: false, opensAt: "09:00", closesAt: null },
      { day: "tuesday", closed: true, opensAt: null, closesAt: null },
    ]);
    expect(
      applicationForm({
        ...emptyDraft(),
        name: "Care",
        tagline: "Hi",
        latitude: 1,
        longitude: 2,
        terms: "Sold",
        businessTypes: ["Retail Pharmacy"],
        openingHours: hours,
        files: { logo },
      }).get("openingHours"),
    ).toBeTruthy();
    expect(applicationForm(emptyDraft()).get("tagline")).toBeNull();
    const application: PharmacyApplication = {
      pharmacyId: "p1",
      status: "approved",
      rejection: null,
      phone: "9876543210",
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
      enableTcs: false,
      pharmacistName: null,
      invoicePrefix: null,
      terms: null,
      acceptOnlineOrders: false,
      selfOrderKiosk: false,
      eInvoicing: false,
      looseSelling: false,
      lowStockAlerts: false,
      submittedAt: null,
      documents: [],
    };
    expect(draftFromApplication(application).name).toBe("");
    expect(
      draftFromApplication({
        ...application,
        name: "Care",
        pharmacyType: "pharmacy",
        latitude: 1,
        longitude: 2,
        openingHours: [{ day: "monday", closed: false, opensAt: "09:00", closesAt: "18:00" }],
      }).name,
    ).toBe("Care");
    expect(
      draftFromApplication({
        ...application,
        documents: undefined as unknown as PharmacyApplication["documents"],
        businessTypes: undefined as unknown as string[],
      }).stored,
    ).toEqual([]);

    expect(openingHoursFrom(null)).toBeNull();
    expect(openingHoursFrom([])).toBeNull();
    expect(
      openingHoursFrom([{ day: "monday", closed: false, opensAt: null, closesAt: "18:00" }])?.[0]
        ?.opensAt,
    ).toBe("");
  });

  it("parses purchase csv and audits racks", () => {
    expect(parsePurchaseCsv("").issues[0]?.message).toMatch(/columns/);
    expect(parsePurchaseCsv("nope").issues[0]?.message).toMatch(/columns/);
    expect(parsePurchaseCsv("product_id,batch_no,expiry,qty,free,rate,mrp,gst\n").lines).toEqual(
      [],
    );
    const bad = [
      ",B,2027-06,1,0,1,2,12",
      "P,,2027-06,1,0,1,2,12",
      `P,${"B".repeat(41)},2027-06,1,0,1,2,12`,
      "P,B,2027-13,1,0,1,2,12",
      "P,B,2027-06,x,0,1,2,12",
      "P,B,2027-06,0,0,1,2,12",
      "P,B,2027-06,1,0,nope,2,12",
      "P,B,2027-06,1,0,1,nope,12",
      "P,B,2027-06,1,0,1,2,7",
      "P,B1,2027-06,1,0,1.50,2,12",
    ];
    const parsed = parsePurchaseCsv(
      ["product_id,batch_no,expiry,qty,free,rate,mrp,gst", ...bad].join("\n"),
    );
    expect(parsed.issues.length).toBeGreaterThan(5);
    expect(parsed.lines).toHaveLength(1);
    expect(draftFromCsv(parsed.lines[0], "Crocin").name).toBe("Crocin");
    downloadSample();

    const audited = auditCsv([
      product({
        composition: null,
        marketer: null,
        pack: null,
        form: null,
        type: null,
        rack: null,
        rackAlt: null,
        batches: [],
      }),
      product({
        name: 'Ada "Plus"',
        batches: [
          { batchNo: "B0", expiry: "", qty: 1, rate: "nope", mrp: "nope" },
          { batchNo: "B1", expiry: "nope", qty: 1, rate: "10", mrp: "12" },
          { batchNo: "B2", expiry: "2020-01", qty: 1, rate: "10", mrp: "12" },
          { batchNo: "B3", expiry: "2026-12", qty: 1, rate: "10", mrp: "12" },
          { batchNo: "B4", expiry: "2030-01", qty: 1, rate: "10", mrp: "12" },
        ],
      }),
    ]);
    expect(audited).toContain("Expired");
    expect(audited).toContain("OK");
    expect(matchesRack(product({ composition: null, marketer: null }), "")).toBe(true);
    expect(matchesRack(product({ composition: null, marketer: null, rack: null }), "crocin")).toBe(
      true,
    );
    expect(matchesRack(product(), "A1")).toBe(true);
  });

  it("marks a profile dirty and writes its form", () => {
    const application: ProfileApplication = {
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
      enableTcs: false,
      eInvoicing: false,
      pharmacistName: null,
      terms: null,
      documents: [],
    };
    const form = formFromApplication(application);
    expect(isDirty(form, { ...form, removeLogo: true })).toBe(true);
    expect(isDirty(form, { ...form, removeBanner: true })).toBe(true);
    const logo = new File(["a"], "logo.png", { type: "image/png" });
    const withFile = {
      ...form,
      includeOpeningHours: true,
      latitude: 12.9,
      longitude: 77.5,
      extraDetails: [
        { label: "", value: "x" },
        { label: "GST", value: "yes" },
      ],
      files: { logo },
    };
    expect(profileFormData(withFile).get("logo")).toBeTruthy();
    expect(
      profileFormData({ ...form, latitude: null, longitude: null }).get("latitude"),
    ).toBeNull();
  });
});
