import { configureStore } from "@reduxjs/toolkit";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Session } from "@/libs/types";
import type { ExpenseDraft } from "@/libs/utils/expensesUtils/model";
import type { DepartmentPayload } from "@/libs/utils/departmentsUtils/model";
import type { DistributorPayload, PaymentPayload } from "@/libs/utils/distributorsUtils/model";
import type { OfferPayload } from "@/libs/utils/offersUtils/model";
import type { WardPayload } from "@/libs/utils/wardsUtils/model";
import { injectStore } from "@/services/http";
import type { AdmitBody } from "@/services/wards";
import type { BillPayload } from "@/services/billing";
import { sessionStarted } from "@/store/slices/auth/authSlice";
import { billFailed, prescriptionSet } from "@/store/slices/billing/billingSlice";
import { postBill } from "@/store/slices/billing/billingThunks";
import { submitApplication } from "@/store/slices/application/applicationThunks";
import { pinLogin, setPin, signOutRequest, verifyOtp } from "@/store/slices/auth/authThunks";
import { createDepartment, updateDepartment } from "@/store/slices/departments/departmentsThunks";
import {
  createDistributorRequest,
  loadLedger,
  loadStatement,
  recordPaymentRequest,
  updateDistributorRequest,
} from "@/store/slices/distributors/distributorsThunks";
import { createDoctor, updateDoctor } from "@/store/slices/doctors/doctorsThunks";
import {
  createEmployee,
  loadEmployeeImage,
  updateEmployee,
} from "@/store/slices/employees/employeesThunks";
import {
  createExpenseRequest,
  exportExpensesRequest,
  loadExpenses,
} from "@/store/slices/expenses/expensesThunks";
import {
  clearPrice,
  findInventory,
  loadInventory,
  saveHsn,
  saveLocation,
  saveOnlinePrice,
  searchInventory,
} from "@/store/slices/inventory/inventoryThunks";
import { saveInvoiceSettings } from "@/store/slices/invoiceSettings/invoiceSettingsThunks";
import {
  createOfferRequest,
  deleteOfferRequest,
  loadOnlineOffers,
  saveOnlineOffer,
  updateOfferRequest,
} from "@/store/slices/offers/offersThunks";
import { decideOrder, loadOnlineOrder } from "@/store/slices/onlineOrders/onlineOrdersThunks";
import {
  exportPatientsRequest,
  loadPatients,
  readPatientDetail,
  repayPatientRequest,
} from "@/store/slices/patients/patientsThunks";
import { saveProfile } from "@/store/slices/profile/profileThunks";
import {
  createPurchaseRequest,
  createPurchaseReturn,
  loadPurchases,
  readPurchaseDetail,
  searchMedicinesRequest,
  validateMedicinesRequest,
} from "@/store/slices/purchases/purchasesThunks";
import { addRack, assignRacks, placeProduct } from "@/store/slices/racks/racksThunks";
import { exportReportRequest, loadReport } from "@/store/slices/reports/reportsThunks";
import {
  createSaleReturnRequest,
  loadSales,
  readSaleDetail,
} from "@/store/slices/sales/salesThunks";
import {
  createCaseRequest,
  loadCase,
  loadCases,
  resolveCaseRequest,
  sendCaseMessageRequest,
} from "@/store/slices/support/supportThunks";
import { createStaff, updateStaff } from "@/store/slices/users/usersThunks";
import {
  admitPatientRequest,
  createWardRequest,
  dischargePatientRequest,
  loadAdmissions,
  transferPatientRequest,
  updateWardRequest,
} from "@/store/slices/wards/wardsThunks";
import { rootReducer } from "@/store/rootReducer";

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "pharmacy",
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: "pharmacy-1",
    pharmacyRole: "owner",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

const expense = {
  spentOn: "2026-01-15",
  party: "Landlord",
  category: "Rent Expense",
  customCategory: "",
  paymentMode: "cash",
  amount: "118",
  gst: 18,
  note: "",
} satisfies ExpenseDraft;

const department = {
  name: "ICU",
  code: "ICU",
  description: "",
  parentDepartmentId: null,
  displayOrder: 1,
  isActive: true,
} satisfies DepartmentPayload;

const distributor = {
  name: "MedSupply",
  contactPerson: null,
  phone: "9876543210",
  email: null,
  gstin: null,
  drugLicenceNumber: null,
  address: null,
  city: null,
  state: null,
  paymentTerms: "30 days",
  openingBalance: 0,
  active: true,
  showInPurchases: true,
} satisfies DistributorPayload;

const offer = {
  title: "Ten",
  code: "TEN",
  type: "pct",
  value: 10,
  scope: "all",
  target: null,
} satisfies OfferPayload;

const ward = {
  name: "General",
  code: "GEN",
  floor: null,
  category: "General",
  beds: 4,
  sister: null,
  dailyRate: "100.00",
  bedsHeld: 0,
  underMaintenance: false,
  maintenanceNote: null,
} satisfies WardPayload;

const admit = {
  name: "Ada",
  uhid: "UH1",
  phone: null,
  age: null,
  gender: "Female",
  wardId: "w1",
  bed: "1",
  doctor: null,
  diagnosis: null,
  payerType: "self",
  insurer: null,
  policyNo: null,
} satisfies AdmitBody;

const payment = { amount: 10, mode: "cash", note: null } satisfies PaymentPayload;

const bill = {
  patientName: "Ada",
  patientPhone: "9876543210",
  prescribedBy: "",
  prescriptionNumber: "",
  payMode: "cash",
  discount: { type: "none", value: 0 },
  lines: [],
} satisfies BillPayload;

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function respond(mode: "ok" | "fail" | "read-fail") {
  vi.stubGlobal(
    "fetch",
    vi.fn(async (_input: RequestInfo | URL, init?: RequestInit) => {
      const method = (init?.method ?? "GET").toUpperCase();
      if (mode === "fail" || (mode === "read-fail" && method === "GET")) {
        return json({ detail: "The pharmacy server rejected this request. Try again." }, 400);
      }
      return json({ ok: true });
    }),
  );
}

function boot() {
  const next = configureStore({
    reducer: rootReducer,
    middleware: (getDefault) => getDefault({ serializableCheck: false }),
  });
  next.dispatch(sessionStarted({ session, pinReset: false }));
  injectStore(next);
  return next;
}

async function flush() {
  await new Promise((resolve) => setTimeout(resolve, 0));
}

type Ran = { meta: { requestStatus: string }; payload?: unknown };

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("thunk branches", () => {
  it("saves writes, reloads the list, and keeps a null list when the reload fails", async () => {
    respond("ok");
    const next = boot();
    expect((await next.dispatch(createDoctor(new FormData()))).meta.requestStatus).toBe(
      "fulfilled",
    );
    expect(
      (await next.dispatch(updateDoctor({ id: "d1", body: new FormData() }))).meta.requestStatus,
    ).toBe("fulfilled");
    expect((await next.dispatch(createDepartment(department))).meta.requestStatus).toBe(
      "fulfilled",
    );
    expect(
      (await next.dispatch(updateDepartment({ id: "dep", body: department }))).meta.requestStatus,
    ).toBe("fulfilled");
    expect((await next.dispatch(createDistributorRequest(distributor))).meta.requestStatus).toBe(
      "fulfilled",
    );
    expect(
      (await next.dispatch(updateDistributorRequest({ code: "MED", body: { active: false } }))).meta
        .requestStatus,
    ).toBe("fulfilled");
    expect((await next.dispatch(createEmployee(new FormData()))).meta.requestStatus).toBe(
      "fulfilled",
    );
    expect(
      (await next.dispatch(updateEmployee({ code: "E1", body: { status: "inactive" } }))).meta
        .requestStatus,
    ).toBe("fulfilled");
    expect(
      (
        await next.dispatch(
          createStaff({ displayName: "Ada", phone: "9876543210", pin: "1234", permissions: [] }),
        )
      ).meta.requestStatus,
    ).toBe("fulfilled");
    expect(
      (await next.dispatch(updateStaff({ id: "u1", body: { disabled: true } }))).meta.requestStatus,
    ).toBe("fulfilled");
    expect((await next.dispatch(createOfferRequest(offer))).meta.requestStatus).toBe("fulfilled");
    expect(
      (await next.dispatch(updateOfferRequest({ id: "o1", body: { active: false } }))).meta
        .requestStatus,
    ).toBe("fulfilled");
    expect((await next.dispatch(deleteOfferRequest("o1"))).meta.requestStatus).toBe("fulfilled");
    expect(
      (await next.dispatch(saveOnlineOffer({ body: new FormData() }))).meta.requestStatus,
    ).toBe("fulfilled");
    expect(
      (await next.dispatch(saveOnlineOffer({ id: "c1", body: new FormData() }))).meta.requestStatus,
    ).toBe("fulfilled");
    expect((await next.dispatch(loadOnlineOffers())).meta.requestStatus).toBe("fulfilled");
    expect((await next.dispatch(addRack({ rack: "A1" }))).meta.requestStatus).toBe("fulfilled");
    expect((await next.dispatch(assignRacks({ ids: ["p1"], rack: "A1" }))).meta.requestStatus).toBe(
      "fulfilled",
    );
    const created = (await next.dispatch(createPurchaseRequest({}))) as Ran;
    expect(created.meta.requestStatus).toBe("fulfilled");
    expect(created.payload).toBeNull();
    await next.dispatch(loadPurchases({ page: 1, size: 25 }));
    expect((await next.dispatch(createPurchaseRequest({}))).meta.requestStatus).toBe("fulfilled");
    expect(
      (await next.dispatch(createPurchaseReturn({ id: "p1", body: {} }))).meta.requestStatus,
    ).toBe("fulfilled");
    const returned = (await next.dispatch(createSaleReturnRequest({ id: "s1", body: {} }))) as Ran;
    expect(returned.payload).toBeNull();
    await next.dispatch(loadSales({ page: 1, size: 25 }));
    await next.dispatch(readSaleDetail("sale-1"));
    await next.dispatch(readSaleDetail("sale-1"));
    await next.dispatch(readSaleDetail("sale-2"));
    expect(
      (await next.dispatch(createSaleReturnRequest({ id: "s1", body: {} }))).meta.requestStatus,
    ).toBe("fulfilled");
    const expensed = (await next.dispatch(createExpenseRequest(expense))) as Ran;
    expect(expensed.payload).toBeNull();
    await next.dispatch(loadExpenses({ page: 1, size: 25, from: "2026-01-01", to: "2026-01-31" }));
    await next.dispatch(
      loadExpenses({
        page: 1,
        size: 25,
        from: "2026-01-01",
        to: "2026-01-31",
        category: "all",
        q: "",
      }),
    );
    await next.dispatch(
      loadExpenses({
        page: 1,
        size: 25,
        from: "2026-01-01",
        to: "2026-01-31",
        category: "Rent Expense",
        q: "rent",
      }),
    );
    expect(
      (
        await next.dispatch(
          createExpenseRequest({ ...expense, note: "January rent", customCategory: "Tea" }),
        )
      ).meta.requestStatus,
    ).toBe("fulfilled");
    expect(
      (
        await next.dispatch(
          exportExpensesRequest({ from: "2026-01-01", to: "2026-01-31", category: "all" }),
        )
      ).meta.requestStatus,
    ).toBe("fulfilled");
    expect(
      (
        await next.dispatch(
          exportExpensesRequest({ from: "2026-01-01", to: "2026-01-31", category: "Rent Expense" }),
        )
      ).meta.requestStatus,
    ).toBe("fulfilled");
    await next.dispatch(loadInventory());
    await next.dispatch(loadInventory({ page: 1, q: "crocin" }));
    expect(
      (await next.dispatch(saveLocation({ productId: "p1", rack: "A1" }))).meta.requestStatus,
    ).toBe("fulfilled");
    expect(
      (await next.dispatch(saveHsn({ productId: "p1", hsn: "3004" }))).meta.requestStatus,
    ).toBe("fulfilled");
    expect(
      (
        await next.dispatch(
          saveOnlinePrice({ productId: "p1", onlineMrp: "30", onlinePrice: "28" }),
        )
      ).meta.requestStatus,
    ).toBe("fulfilled");
    expect((await next.dispatch(clearPrice("p1"))).meta.requestStatus).toBe("fulfilled");
    expect((await next.dispatch(searchInventory({ q: "crocin" }))).meta.requestStatus).toBe(
      "fulfilled",
    );
    expect((await next.dispatch(findInventory({ q: "crocin" }))).meta.requestStatus).toBe(
      "fulfilled",
    );
    await next.dispatch(loadPatients({ page: 1, segment: "all" }));
    await next.dispatch(loadPatients({ page: 1, size: 10, segment: "credit", sort: "spent" }));
    await next.dispatch(readPatientDetail("9876543210"));
    await next.dispatch(readPatientDetail("9876543210"));
    await next.dispatch(readPatientDetail("9123456780"));
    expect(
      (await next.dispatch(repayPatientRequest({ phone: "9876543210", body: { amount: 10 } }))).meta
        .requestStatus,
    ).toBe("fulfilled");
    expect(
      (await next.dispatch(exportPatientsRequest({ segment: "all" }))).meta.requestStatus,
    ).toBe("fulfilled");
    expect(
      (await next.dispatch(exportPatientsRequest({ segment: "credit", q: "ada" }))).meta
        .requestStatus,
    ).toBe("fulfilled");
    const placed = (await next.dispatch(placeProduct({ productId: "p1" }))) as Ran;
    expect(placed.meta.requestStatus).toBe("fulfilled");
    respond("read-fail");
    const reloaded = (await next.dispatch(createDoctor(new FormData()))) as Ran;
    expect(reloaded.meta.requestStatus).toBe("fulfilled");
    expect(reloaded.payload).toBeNull();
    const purchaseReload = (await next.dispatch(createPurchaseRequest({}))) as Ran;
    expect(purchaseReload.payload).toBeNull();
    const saleReload = (await next.dispatch(
      createSaleReturnRequest({ id: "s1", body: {} }),
    )) as Ran;
    expect(saleReload.payload).toBeNull();
    const expenseReload = (await next.dispatch(createExpenseRequest(expense))) as Ran;
    expect(expenseReload.payload).toBeNull();
    const locationReload = (await next.dispatch(saveLocation({ productId: "p1" }))) as Ran;
    expect(locationReload.payload).toBeNull();
    const placeReload = (await next.dispatch(placeProduct({ productId: "p1", rack: "B2" }))) as Ran;
    expect(placeReload.payload).toBeNull();
    expect(
      (await next.dispatch(updateDoctor({ id: "d1", body: new FormData() }))).payload,
    ).toBeNull();
    expect((await next.dispatch(createDepartment(department))).payload).toBeNull();
    expect(
      (await next.dispatch(updateDepartment({ id: "dep", body: department }))).payload,
    ).toBeNull();
    expect((await next.dispatch(createDistributorRequest(distributor))).payload).toBeNull();
    expect(
      (await next.dispatch(updateDistributorRequest({ code: "MED", body: distributor }))).payload,
    ).toBeNull();
    expect((await next.dispatch(createEmployee(new FormData()))).payload).toBeNull();
    expect(
      (await next.dispatch(updateEmployee({ code: "E1", body: new FormData() }))).payload,
    ).toBeNull();
    expect(
      (
        await next.dispatch(
          createStaff({ displayName: "Ada", phone: "9876543210", pin: "1234", permissions: [] }),
        )
      ).payload,
    ).toBeNull();
    expect(
      (await next.dispatch(updateStaff({ id: "u1", body: { disabled: true } }))).payload,
    ).toBeNull();
    expect((await next.dispatch(createOfferRequest(offer))).payload).toBeNull();
    expect(
      (await next.dispatch(updateOfferRequest({ id: "o1", body: { active: false } }))).payload,
    ).toBeNull();
    expect((await next.dispatch(deleteOfferRequest("o1"))).payload).toBeNull();
    expect(
      (await next.dispatch(saveOnlineOffer({ id: "c1", body: new FormData() }))).payload,
    ).toBeNull();
    expect((await next.dispatch(createPurchaseReturn({ id: "p1", body: {} }))).payload).toBeNull();
    await flush();
  });

  it("records a rejected write and still runs the tasks that do not reload a list", async () => {
    respond("ok");
    const next = boot();
    next.dispatch(prescriptionSet({ doctor: "Rao", number: "RX1" }));
    next.dispatch(billFailed("Could not post this bill"));
    expect(next.getState().billing.prescribedBy).toBe("Rao");
    expect(next.getState().billing.error).toBe("Could not post this bill");
    expect((await next.dispatch(postBill(bill))).meta.requestStatus).toBe("fulfilled");
    await next.dispatch(loadInventory({ page: 1 }));
    expect((await next.dispatch(postBill(bill))).meta.requestStatus).toBe("fulfilled");
    expect(
      (
        await next.dispatch(
          verifyOtp({
            phone: "+919876543210",
            accountType: "pharmacy",
            purpose: "login",
            code: "123456",
          }),
        )
      ).meta.requestStatus,
    ).toBe("fulfilled");
    expect(
      (
        await next.dispatch(
          pinLogin({ phone: "+919876543210", accountType: "pharmacy", pin: "1234" }),
        )
      ).meta.requestStatus,
    ).toBe("fulfilled");
    expect((await next.dispatch(setPin({ pin: "1234" }))).meta.requestStatus).toBe("fulfilled");
    expect(
      (await next.dispatch(signOutRequest({ refreshToken: "refresh" }))).meta.requestStatus,
    ).toBe("fulfilled");
    expect(
      (await next.dispatch(loadEmployeeImage("/pharmacy/employees/E1/photo"))).meta.requestStatus,
    ).toBe("fulfilled");
    expect((await next.dispatch(submitApplication(new FormData()))).meta.requestStatus).toBe(
      "fulfilled",
    );
    expect((await next.dispatch(saveProfile(new FormData()))).meta.requestStatus).toBe("fulfilled");
    expect((await next.dispatch(saveInvoiceSettings(new FormData()))).meta.requestStatus).toBe(
      "fulfilled",
    );
    expect((await next.dispatch(loadAdmissions())).meta.requestStatus).toBe("fulfilled");
    expect((await next.dispatch(createWardRequest(ward))).meta.requestStatus).toBe("fulfilled");
    expect(
      (await next.dispatch(updateWardRequest({ id: "w1", body: { name: "ICU" } }))).meta
        .requestStatus,
    ).toBe("fulfilled");
    expect((await next.dispatch(admitPatientRequest(admit))).meta.requestStatus).toBe("fulfilled");
    expect(
      (await next.dispatch(transferPatientRequest({ id: "a1", wardId: "w1", bed: "2" }))).meta
        .requestStatus,
    ).toBe("fulfilled");
    expect(
      (await next.dispatch(dischargePatientRequest({ id: "a1", payMode: null }))).meta
        .requestStatus,
    ).toBe("fulfilled");
    expect(
      (await next.dispatch(dischargePatientRequest({ id: "a1", payMode: "cash" }))).meta
        .requestStatus,
    ).toBe("fulfilled");
    expect(
      (await next.dispatch(recordPaymentRequest({ code: "MED", body: payment }))).meta
        .requestStatus,
    ).toBe("fulfilled");
    await next.dispatch(loadStatement({ code: "MED", page: 1, size: 25 }));
    await next.dispatch(loadLedger({ code: "MED", page: 1, size: 25, from: "2026-01-01" }));
    expect(
      (await next.dispatch(recordPaymentRequest({ code: "MED", body: payment }))).meta
        .requestStatus,
    ).toBe("fulfilled");
    expect((await next.dispatch(searchMedicinesRequest("crocin"))).meta.requestStatus).toBe(
      "fulfilled",
    );
    expect(
      (await next.dispatch(validateMedicinesRequest({ ids: ["p1"] }))).meta.requestStatus,
    ).toBe("fulfilled");
    await next.dispatch(readPurchaseDetail("pur-1"));
    await next.dispatch(readPurchaseDetail("pur-1"));
    await next.dispatch(readPurchaseDetail("pur-2"));
    expect((await next.dispatch(loadOnlineOrder("ord-1"))).meta.requestStatus).toBe("fulfilled");
    await next.dispatch(loadOnlineOrder("ord-1"));
    await next.dispatch(loadOnlineOrder("ord-2"));
    expect(
      (
        await next.dispatch(
          decideOrder({ id: "ord-1", body: { decision: "accept" }, fallback: "Could not accept" }),
        )
      ).meta.requestStatus,
    ).toBe("fulfilled");
    expect(
      (
        await next.dispatch(
          decideOrder({
            id: "ord-1",
            body: { decision: "reject", reason: "Out of stock" },
            fallback: "Could not reject",
          }),
        )
      ).meta.requestStatus,
    ).toBe("fulfilled");
    expect(
      (await next.dispatch(createCaseRequest({ kind: "chat", subject: "Help" }))).meta
        .requestStatus,
    ).toBe("fulfilled");
    await next.dispatch(loadCases({ page: 1, size: 20 }));
    await next.dispatch(loadCase("case-1"));
    await next.dispatch(loadCase("case-1"));
    await next.dispatch(loadCase("case-2"));
    expect(
      (
        await next.dispatch(
          createCaseRequest({
            kind: "ticket",
            subject: "Bill",
            category: "Billing",
            details: "Wrong total",
          }),
        )
      ).meta.requestStatus,
    ).toBe("fulfilled");
    expect(
      (await next.dispatch(sendCaseMessageRequest({ id: "case-1", text: "Hello" }))).meta
        .requestStatus,
    ).toBe("fulfilled");
    expect((await next.dispatch(resolveCaseRequest("case-1"))).meta.requestStatus).toBe(
      "fulfilled",
    );
    expect(
      (await next.dispatch(repayPatientRequest({ phone: "9000000000", body: {} }))).meta
        .requestStatus,
    ).toBe("fulfilled");
    const fresh = boot();
    expect((await fresh.dispatch(saveLocation({ productId: "p1" }))).payload).toBeNull();
    expect((await fresh.dispatch(saveHsn({ productId: "p1", hsn: "3004" }))).payload).toBeNull();
    expect(
      (await fresh.dispatch(saveOnlinePrice({ productId: "p1", onlineMrp: "1", onlinePrice: "1" })))
        .payload,
    ).toBeNull();
    expect((await fresh.dispatch(clearPrice("p1"))).payload).toBeNull();
    await next.dispatch(loadReport({ id: "sales", from: "2026-01-01" }));
    await next.dispatch(loadReport({ id: "sales", to: "2026-01-31" }));
    await next.dispatch(loadReport({ id: "gst" }));
    expect((await next.dispatch(exportReportRequest({ id: "sales" }))).meta.requestStatus).toBe(
      "fulfilled",
    );
    await flush();

    respond("fail");
    const failed = boot();
    expect((await failed.dispatch(createDoctor(new FormData()))).meta.requestStatus).toBe(
      "rejected",
    );
    expect(
      (await failed.dispatch(updateDoctor({ id: "d1", body: new FormData() }))).meta.requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(createDepartment(department))).meta.requestStatus).toBe(
      "rejected",
    );
    expect(
      (await failed.dispatch(updateDepartment({ id: "dep", body: department }))).meta.requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(createDistributorRequest(distributor))).meta.requestStatus).toBe(
      "rejected",
    );
    expect(
      (await failed.dispatch(updateDistributorRequest({ code: "MED", body: distributor }))).meta
        .requestStatus,
    ).toBe("rejected");
    expect(
      (await failed.dispatch(recordPaymentRequest({ code: "MED", body: payment }))).meta
        .requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(createEmployee(new FormData()))).meta.requestStatus).toBe(
      "rejected",
    );
    expect(
      (await failed.dispatch(updateEmployee({ code: "E1", body: new FormData() }))).meta
        .requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(loadEmployeeImage("/photo"))).meta.requestStatus).toBe(
      "rejected",
    );
    expect(
      (
        await failed.dispatch(
          createStaff({ displayName: "Ada", phone: "9876543210", pin: "1234", permissions: [] }),
        )
      ).meta.requestStatus,
    ).toBe("rejected");
    expect(
      (await failed.dispatch(updateStaff({ id: "u1", body: { displayName: "Bea" } }))).meta
        .requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(createOfferRequest(offer))).meta.requestStatus).toBe("rejected");
    expect(
      (await failed.dispatch(updateOfferRequest({ id: "o1", body: offer }))).meta.requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(deleteOfferRequest("o1"))).meta.requestStatus).toBe("rejected");
    expect(
      (await failed.dispatch(saveOnlineOffer({ body: new FormData() }))).meta.requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(loadOnlineOffers())).meta.requestStatus).toBe("rejected");
    expect((await failed.dispatch(addRack({ rack: "A1" }))).meta.requestStatus).toBe("rejected");
    expect(
      (await failed.dispatch(assignRacks({ ids: ["p1"], rack: "A1" }))).meta.requestStatus,
    ).toBe("rejected");
    expect(
      (await failed.dispatch(placeProduct({ productId: "p1", rackAlt: "C3" }))).meta.requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(createPurchaseRequest({}))).meta.requestStatus).toBe("rejected");
    expect(
      (await failed.dispatch(createPurchaseReturn({ id: "p1", body: {} }))).meta.requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(readPurchaseDetail("pur-1"))).meta.requestStatus).toBe(
      "rejected",
    );
    expect((await failed.dispatch(searchMedicinesRequest("crocin"))).meta.requestStatus).toBe(
      "rejected",
    );
    expect((await failed.dispatch(validateMedicinesRequest({ ids: [] }))).meta.requestStatus).toBe(
      "rejected",
    );
    expect((await failed.dispatch(loadSales({ page: 1, size: 25 }))).meta.requestStatus).toBe(
      "rejected",
    );
    expect((await failed.dispatch(readSaleDetail("sale-1"))).meta.requestStatus).toBe("rejected");
    expect(
      (await failed.dispatch(createSaleReturnRequest({ id: "s1", body: {} }))).meta.requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(createExpenseRequest(expense))).meta.requestStatus).toBe(
      "rejected",
    );
    expect(
      (await failed.dispatch(exportExpensesRequest({ from: "2026-01-01", to: "2026-01-31" }))).meta
        .requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(loadInventory({ page: 1 }))).meta.requestStatus).toBe("rejected");
    expect((await failed.dispatch(searchInventory({ q: "x" }))).meta.requestStatus).toBe(
      "rejected",
    );
    expect((await failed.dispatch(findInventory({ filter: "low" }))).meta.requestStatus).toBe(
      "rejected",
    );
    expect((await failed.dispatch(saveLocation({ productId: "p1" }))).meta.requestStatus).toBe(
      "rejected",
    );
    expect((await failed.dispatch(saveHsn({ productId: "p1", hsn: "1" }))).meta.requestStatus).toBe(
      "rejected",
    );
    expect(
      (
        await failed.dispatch(
          saveOnlinePrice({ productId: "p1", onlineMrp: "1", onlinePrice: "1" }),
        )
      ).meta.requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(clearPrice("p1"))).meta.requestStatus).toBe("rejected");
    expect((await failed.dispatch(loadPatients({ page: 1 }))).meta.requestStatus).toBe("rejected");
    expect((await failed.dispatch(readPatientDetail("1"))).meta.requestStatus).toBe("rejected");
    expect(
      (await failed.dispatch(repayPatientRequest({ phone: "1", body: {} }))).meta.requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(exportPatientsRequest({}))).meta.requestStatus).toBe("rejected");
    expect((await failed.dispatch(postBill(bill))).meta.requestStatus).toBe("rejected");
    expect(
      (
        await failed.dispatch(
          verifyOtp({
            phone: "+919876543210",
            accountType: "pharmacy",
            purpose: "login",
            code: "000000",
          }),
        )
      ).meta.requestStatus,
    ).toBe("rejected");
    expect(
      (
        await failed.dispatch(
          pinLogin({ phone: "+919876543210", accountType: "pharmacy", pin: "0000" }),
        )
      ).meta.requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(setPin({ pin: "0000" }))).meta.requestStatus).toBe("rejected");
    expect(
      (await failed.dispatch(signOutRequest({ refreshToken: "refresh" }))).meta.requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(submitApplication(new FormData()))).meta.requestStatus).toBe(
      "rejected",
    );
    expect((await failed.dispatch(saveProfile(new FormData()))).meta.requestStatus).toBe(
      "rejected",
    );
    expect((await failed.dispatch(saveInvoiceSettings(new FormData()))).meta.requestStatus).toBe(
      "rejected",
    );
    expect((await failed.dispatch(loadAdmissions())).meta.requestStatus).toBe("rejected");
    expect((await failed.dispatch(createWardRequest(ward))).meta.requestStatus).toBe("rejected");
    expect(
      (await failed.dispatch(updateWardRequest({ id: "w1", body: ward }))).meta.requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(admitPatientRequest(admit))).meta.requestStatus).toBe("rejected");
    expect(
      (await failed.dispatch(transferPatientRequest({ id: "a1", wardId: "w1", bed: "2" }))).meta
        .requestStatus,
    ).toBe("rejected");
    expect(
      (await failed.dispatch(dischargePatientRequest({ id: "a1", payMode: "upi" }))).meta
        .requestStatus,
    ).toBe("rejected");
    expect(
      (await failed.dispatch(loadStatement({ code: "MED", page: 1, size: 25 }))).meta.requestStatus,
    ).toBe("rejected");
    expect(
      (await failed.dispatch(loadLedger({ code: "MED", page: 1, size: 25 }))).meta.requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(loadOnlineOrder("ord-1"))).meta.requestStatus).toBe("rejected");
    expect(
      (
        await failed.dispatch(
          decideOrder({ id: "ord-1", body: { decision: "accept" }, fallback: "Could not accept" }),
        )
      ).meta.requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(loadCases({ page: 2, size: 10 }))).meta.requestStatus).toBe(
      "rejected",
    );
    expect((await failed.dispatch(loadCase("case-1"))).meta.requestStatus).toBe("rejected");
    expect(
      (await failed.dispatch(createCaseRequest({ kind: "chat", subject: "Help" }))).meta
        .requestStatus,
    ).toBe("rejected");
    expect(
      (await failed.dispatch(sendCaseMessageRequest({ id: "case-1", text: "Hello" }))).meta
        .requestStatus,
    ).toBe("rejected");
    expect((await failed.dispatch(resolveCaseRequest("case-1"))).meta.requestStatus).toBe(
      "rejected",
    );
    expect((await failed.dispatch(loadReport({ id: "sales" }))).meta.requestStatus).toBe(
      "rejected",
    );
    expect((await failed.dispatch(exportReportRequest({ id: "sales" }))).meta.requestStatus).toBe(
      "rejected",
    );
    await flush();
  });
});
