import { describe, expect, it } from "vitest";
import {
  addProduct,
  canCharge,
  hintBatch,
  priceAfterOffer,
  setLineDiscount,
  setQuantity,
  winningOffer,
  type CartLine,
} from "@/libs/utils/billingUtils/model";
import type { Offer } from "@/libs/utils/offersUtils/model";
import { canOpenDepartments, departmentAccess } from "@/libs/utils/departmentsUtils/model";
import {
  distributorAccess,
  draftFromDistributor,
  ledgerTotals,
  statementRows,
  type Distributor,
} from "@/libs/utils/distributorsUtils/model";
import {
  blankDraft,
  canOpenDoctors,
  doctorAccess,
  draftFromDoctor,
  draftIsValid,
  relationshipLabel,
  type Doctor,
} from "@/libs/utils/doctorsUtils/model";
import {
  canCreateExpense,
  expenseCsv,
  expenseDate,
  expenseRange,
  inr as expenseInr,
  payLabel,
  type ExpensePreset,
} from "@/libs/utils/expensesUtils/model";
import {
  inventoryAccess,
  inventoryCsv,
  type InventoryProduct,
} from "@/libs/utils/inventoryUtils/model";
import { offerAccess } from "@/libs/utils/offersUtils/model";
import { blankOnlineDraft, onlineProblem } from "@/libs/utils/offersUtils/online";
import {
  formFromApplication,
  toFormData,
  type ProfileApplication,
} from "@/libs/utils/profileUtils/model";
import { purchaseAccess, typeLabel } from "@/libs/utils/purchasesUtils/model";
import { canExportReports, inr as reportInr } from "@/libs/utils/reportsUtils/model";
import {
  canReturnSale,
  inr2,
  refundAmount,
  returnBlockReason,
} from "@/libs/utils/salesUtils/model";
import { canOpenWards, inr as wardInr, wardAccess } from "@/libs/utils/wardsUtils/model";
import { groupByLocation, rackZone, racksAccess } from "@/screens/racks/model/model";
import { parsePurchaseCsv } from "@/screens/purchases/model/csv";
import { applyPatch, emptyDraft } from "@/screens/setup/model/draft";

const product = {
  productId: "med-a",
  name: "Crocin",
  marketer: null,
  composition: null,
  form: null,
  pack: null,
  type: null,
  reorderLevel: 1,
  rack: null,
  rackAlt: null,
  batches: [] as InventoryProduct["batches"],
} satisfies InventoryProduct;

const line = (key: string): CartLine => ({
  key,
  productId: "med-a",
  batchNo: "B1",
  qty: 1,
  discountType: "none",
  discountValue: 0,
});

const doctor = {
  id: "doc-1",
  code: "DR",
  firstName: "Anu",
  lastName: "Rao",
  displayName: "Dr Anu",
  gender: "female",
  status: "active",
  registrationNumber: "KMC",
  registrationCouncil: "KMC",
  registrationState: "Karnataka",
  qualification: "MBBS",
  specialization: "Medicine",
  subSpecialization: "Heart",
  yearsExperience: 12,
  primaryMobile: "9886011111",
  alternateMobile: "9886011112",
  email: "a@b.co",
  whatsapp: "9886011111",
  relationshipStatus: null,
  notes: "Note",
  workplaceName: "City",
  workplaceType: "Hospital",
  address: "Road",
  city: "Bengaluru",
  state: "Karnataka",
  pinCode: "560001",
  workplacePhone: "080",
  photo: null,
  windows: [{ type: "offline", days: ["monday"], start: "09:00", end: "13:00", fee: "0" }],
  documents: [],
  department: { id: "med", name: "Medicine", code: "MED", isActive: true },
} satisfies Doctor;

describe("access and leftover branches", () => {
  it("reads staff permissions and owner shortcuts", () => {
    expect(canCharge("owner", undefined)).toBe(true);
    expect(canCharge("staff", undefined)).toBe(false);
    expect(canCharge("staff", ["billing:create"])).toBe(true);
    expect(canOpenDepartments("staff", undefined, "pharmacy")).toBe(false);
    expect(canOpenDepartments("staff", undefined, "hospital")).toBe(false);
    expect(canOpenDepartments("owner", undefined, "hospital")).toBe(true);
    expect(canOpenDepartments("staff", ["departments:read"], "hospital")).toBe(true);
    expect(canOpenDoctors("staff", undefined, "hospital")).toBe(false);
    expect(canOpenDoctors("owner", undefined, "hospital")).toBe(true);
    expect(canOpenDoctors("staff", ["doctors:read"], "hospital")).toBe(true);
    expect(departmentAccess("staff", undefined).create).toBe(false);
    expect(departmentAccess("owner", undefined).create).toBe(true);
    expect(distributorAccess("staff", undefined).pay).toBe(false);
    expect(canOpenDoctors("staff", undefined, undefined)).toBe(false);
    expect(doctorAccess("staff", undefined).update).toBe(false);
    expect(canCreateExpense("staff", undefined)).toBe(false);
    expect(inventoryAccess("staff", undefined).purchase).toBe(false);
    expect(inventoryAccess("staff", ["purchases:read", "purchases:create"]).purchase).toBe(true);
    expect(offerAccess("staff", undefined).create).toBe(false);
    expect(purchaseAccess("staff", undefined).create).toBe(false);
    expect(canExportReports("staff", undefined)).toBe(false);
    expect(canReturnSale("staff", undefined)).toBe(false);
    expect(canOpenWards("staff", undefined, "hospital")).toBe(false);
    expect(wardAccess("staff", undefined).admit).toBe(false);
    expect(racksAccess("staff", undefined).export).toBe(false);
    expect(hintBatch(product)).toBeNull();
    expect(priceAfterOffer([], "med-a", 30)).toBe(30);
    const pricedOffer: Offer = {
      id: "PLAIN",
      title: "Ten",
      code: "TEN",
      type: "pct",
      value: 10,
      scope: "all",
      target: null,
      active: true,
      itemCount: 1,
    };
    expect(
      priceAfterOffer([pricedOffer, { ...pricedOffer, id: "OFR-001" }], "med-a", 30),
    ).toBeLessThan(30);
    expect(winningOffer([pricedOffer, { ...pricedOffer, id: "OFR-009" }], "med-a", 30)?.id).toBe(
      "OFR-009",
    );
    const lines = [line("line-1"), line("other")];
    expect(setQuantity(lines, "line-1", 3)[1]?.qty).toBe(1);
    expect(setLineDiscount(lines, "line-1", "percent", 10)[1]?.discountType).toBe("none");
    expect(
      addProduct([line("nope")], {
        ...product,
        prescriptionRequired: false,
        batches: [{ batchNo: "B1", expiry: "2027-06", qty: 4, rate: "1", mrp: "2", gst: 12 }],
      }).lines[0]?.key,
    ).toBeTruthy();
  });

  it("fills the remaining pure helpers", () => {
    const filled = {
      ...blankDraft(),
      code: "DR",
      firstName: "Anu",
      lastName: "Rao",
      displayName: "Dr Anu",
      gender: "female",
      primaryMobile: "9886011111",
      registrationNumber: "KMC",
      qualification: "MBBS",
      specialization: "Medicine",
      workplaceName: "City",
      city: "Bengaluru",
      state: "Karnataka",
      pinCode: "560001",
    };
    expect(draftIsValid({ ...filled, yearsExperience: "12", email: "a@b.co" })).toBe(true);
    expect(draftIsValid({ ...filled, yearsExperience: "100" })).toBe(false);
    expect(draftIsValid({ ...filled, yearsExperience: "no" })).toBe(false);
    expect(draftIsValid({ ...filled, email: "bad" })).toBe(false);
    expect(draftFromDoctor(doctor).departmentId).toBe("med");
    expect(
      draftFromDoctor({
        ...doctor,
        windows: [],
        yearsExperience: null,
        department: null,
        relationshipStatus: "visiting",
      }).windows,
    ).toHaveLength(1);
    expect(relationshipLabel("visiting")).toBe("Visiting");
    expect(relationshipLabel("nope")).toBe("");
    expect(relationshipLabel(null)).toBe("");

    const distributor: Distributor = {
      id: "d1",
      name: "Med",
      contactPerson: "Ada",
      phone: "9876543210",
      email: null,
      gstin: "GST",
      drugLicenceNumber: null,
      address: "Road",
      city: "Bengaluru",
      state: "Karnataka",
      paymentTerms: "Advance",
      openingBalance: 10,
      outstanding: 10,
      active: true,
      showInPurchases: true,
    };
    expect(draftFromDistributor(distributor).email).toBe("");
    expect(statementRows(distributor)[0]?.type).toBe("Opening balance");
    expect(ledgerTotals(distributor).purchases).toBe(0);
    const withLines: Distributor = {
      ...distributor,
      transactions: [
        {
          id: "t1",
          type: "purchase",
          amount: 20,
          reference: "P1",
          note: null,
          mode: null,
          recordedAt: "2026-01-01T00:00:00Z",
        },
        {
          id: "t2",
          type: "payment",
          amount: 5,
          reference: "",
          note: "upi",
          mode: "upi",
          recordedAt: "2026-01-02T00:00:00Z",
        },
        {
          id: "t3",
          type: "return",
          amount: 2,
          reference: "R1",
          note: "",
          mode: "cash",
          recordedAt: "nope",
        },
      ],
    };
    expect(statementRows(withLines)).toHaveLength(4);
    expect(ledgerTotals(withLines).payments).toBe(5);

    expect(payLabel("cheque" as "cash")).toBe("cheque");
    expect(expenseInr("-10.50")).toContain("-");
    expect(
      expenseCsv([
        {
          number: "E1",
          spentOn: "2026-01-15",
          party: "Ada",
          category: "Rent",
          paymentMode: "cash",
          amount: "-10.00",
          gst: 0,
          note: null,
        },
      ]),
    ).toContain("-10.00");
    expect(expenseRange("nope" as ExpensePreset, "2026-06-15")).toBeUndefined();
    expect(
      expenseCsv([
        {
          number: "E1",
          spentOn: "2026-01-15",
          party: "Ada",
          category: "Rent",
          paymentMode: "cash",
          amount: "-10.00",
          gst: 0,
          note: null,
        },
      ]),
    ).toContain("-10.00");
    expect(expenseRange("nope" as ExpensePreset, "2026-06-15")).toBeUndefined();
    expect(expenseInr(".50")).toContain("0.50");
    expect(expenseDate("2026")).toBeTruthy();
    expect(expenseDate("2026-01")).toBeTruthy();
    expect(reportInr("-2")).toContain("-");
    expect(reportInr("")).toContain("0.00");
    expect(typeLabel("return")).toBe("Return");
    expect(typeLabel("purchase")).toBe("Purchase");
    expect(inr2("-4.00")).toContain("-");
    expect(
      refundAmount([{ position: 0, qty: 2, unitPrice: null, returnedQty: 0 }], "-1.00", [
        { position: 0, qty: 1 },
      ]),
    ).toBeTruthy();
    expect(
      refundAmount(
        [
          { position: 0, qty: 1, unitPrice: "1.00", returnedQty: 0 },
          { position: 1, qty: 1, unitPrice: "1.00", returnedQty: 0 },
        ],
        "0.01",
        [
          { position: 0, qty: 1 },
          { position: 1, qty: 1 },
        ],
      ),
    ).toBeTruthy();
    expect(
      refundAmount(
        [
          { position: 0, qty: 1, unitPrice: "1.00", returnedQty: 0 },
          { position: 1, qty: 1, unitPrice: "1.00", returnedQty: 0 },
        ],
        "-1.00",
        [{ position: 0, qty: 1 }],
      ),
    ).toBeTruthy();
    expect(
      refundAmount([{ position: 0, qty: 1, unitPrice: "-4.00", returnedQty: 0 }], "0", [
        { position: 0, qty: 1 },
      ]),
    ).toContain("-");
    expect(
      returnBlockReason(
        [
          {
            position: 0,
            productId: "p",
            name: "Crocin",
            composition: null,
            batchNo: "B",
            expiry: "2027-06",
            qty: 2,
            returnedQty: null,
            mrp: "10",
            unitPrice: "8.00",
            gst: 12,
            amount: "16.00",
          },
        ],
        { 0: "  " },
        "0",
      ),
    ).toMatch(/quantity/);
    expect(
      refundAmount(
        [
          { position: 0, qty: 3, unitPrice: "10.00", returnedQty: 0 },
          { position: 1, qty: 1, unitPrice: "-2.00", returnedQty: 0 },
        ],
        "1.00",
        [
          { position: 0, qty: 1 },
          { position: 1, qty: 1 },
        ],
      ),
    ).toBeTruthy();
    expect(wardInr("nope")).toBe("₹0");
    expect(wardInr("12")).toBe("₹12");

    const online = { ...blankOnlineDraft(), code: "SAVE10", title: "Save", discountValue: "10" };
    expect(onlineProblem({ ...online, maxDiscount: "abc" }, false)?.id).toBe("online-max");
    expect(onlineProblem({ ...online, minOrder: "10.999" }, false)?.id).toBe("online-min");

    expect(rackZone("A1")).toBe("A");
    expect(rackZone("12-b")).toBe("12");
    expect(rackZone("...")).toBe("...");
    expect(groupByLocation([product], ["a1", "A1", ""]).map((group) => group.code)).toEqual(["A1"]);
    expect(applyPatch(emptyDraft(), { name: "Only" }).name).toBe("Only");
    expect(
      parsePurchaseCsv("product_id,batch_no,expiry,qty,free,rate,mrp,gst\nP").issues[0]?.message,
    ).toBeTruthy();
    expect(
      inventoryCsv([
        { ...product, batches: [{ batchNo: "B", expiry: "2027-06", qty: 0, rate: "1", mrp: "" }] },
      ]),
    ).toContain("Crocin");

    const application: ProfileApplication = {
      name: "Care",
      tagline: "Hi",
      email: "a@b.co",
      address: "Road",
      city: "Bengaluru",
      state: "Karnataka",
      pincode: "560001",
      latitude: 1,
      longitude: 2,
      businessTypes: [],
      industry: "Pharmacy & Healthcare",
      registrationType: "Proprietorship",
      pharmacyType: "pharmacy",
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
      extraDetails: [{ label: "Desk", value: "1" }],
      documents: [],
    };
    const form = formFromApplication(application);
    const logo = new File(["a"], "a.png", { type: "image/png" });
    expect(toFormData({ ...form, removeLogo: true, removeBanner: true }).get("removeLogo")).toBe(
      "true",
    );
    expect(
      toFormData({
        ...form,
        removeLogo: true,
        removeBanner: true,
        files: { logo, banner: logo },
      }).get("removeLogo"),
    ).toBe("false");
  });
});
