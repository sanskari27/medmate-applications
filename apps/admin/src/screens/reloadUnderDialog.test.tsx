import { cleanup, fireEvent, screen, within } from "@testing-library/react";
import type { ReactNode } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { json, openPage, reasonCodes, reconnect, serve, totalWhy } from "../../test-page";
import { CashoutDetailPage } from "./cashout-detail";
import { CatalogEditorPage } from "./catalog-editor";
import { MedicineRequestDetailPage } from "./medicine-request-detail";
import { OrderDetailPage } from "./order-detail";
import { OrderPrescriptionDetailPage } from "./order-prescription-detail";
import { PaymentDetailPage } from "./payment-detail";
import { PayoutsPage } from "./payouts";
import { ShopPayoutsPage } from "./shop-payouts";
import { bankChange as shopBank, dueShop, paymentDetail, shop, upi } from "../../test-payouts";
import { cashAccount, cashoutDetail } from "../../test-cash";
import { PharmacyDetailPage } from "./pharmacy-detail";
import { PrescriptionDetailPage } from "./prescription-detail";
import { RequestDetailPage } from "./request-detail";
import { ReviewDetailPage } from "./review-detail";
import { RiderAccountPage } from "./rider-account";
import { RiderDetailPage } from "./rider-detail";
import { RiderWorkRatesCard } from "./riders/components/RiderWorkRatesCard/RiderWorkRatesCard";
import { AccountPage } from "./account";
import { UserDetailPage } from "./user-detail";

const at = "2026-12-24T04:00:00Z";
const onePerson = { amount: "4000.00", hours: 12 };

type Case = {
  search?: string;
  page: ReactNode;
  /** The name of the id in the address. */
  id?: string;
  role?: string;
  /** The answer of the server, before and after somebody changed the record. */
  before: Record<string, unknown> | unknown[];
  after: Record<string, unknown> | unknown[];
  /** Presses before the dialog opens. The last one opens it. */
  press: (string | RegExp)[];
};

const rider = {
  accountId: "x",
  phone: "919800000001",
  name: "Ria",
  payoutKind: "bank",
  documents: {},
  photos: [],
  verificationStatus: "pending",
  submittedAt: at,
};
const bankChange = {
  id: "change-1",
  changedAt: at,
  phone: "919800000009",
  first: false,
  sameLook: false,
  payoutKind: "upi",
  upiId: "ra•••@okaxis",
};
const application = {
  pharmacyId: "x",
  phone: "919800000001",
  name: "Care",
  status: "pending_compliance",
  submittedAt: at,
  businessTypes: [],
  documents: [],
};
const request = {
  request: {
    id: "x",
    type: "rider.rates",
    title: "Change the rider rates",
    state: "waiting",
    amount: null,
    reason: "New year",
    askedById: "other",
    askedAt: at,
    expiresAt: at,
  },
  why: { ...totalWhy, reason: "always", counted: [] },
  sheet: {
    facts: [],
    changes: [{ label: "Per order", kind: "money", before: "20.00", after: "30.00" }],
    items: [],
    warnings: [],
  },
  earlier: [],
};
const order = {
  id: "x",
  status: "CONFIRMED",
  lines: [],
  pharmacies: [],
  events: [],
  payable: "58.00",
  paymentMethod: "UPI",
  deliveryType: "INSTANT",
  createdAt: at,
  updatedAt: at,
  payment: { status: "PAID" },
};
const upload = {
  id: "x",
  customerPhone: "919800000001",
  fileName: "rx.png",
  contentType: "image/png",
  status: "pending",
  createdAt: at,
  lines: [],
  pages: [],
};
const wanted = {
  id: "x",
  customerPhone: "919800000001",
  name: "Crocin",
  qty: 1,
  prescription: "unsure",
  timing: "asap",
  status: "pending",
  createdAt: at,
};
const due = (toPay: string) => ({
  rows: [dueShop("a", { toPay })],
  toPay,
  waitDays: 7,
  page: 1,
  size: 25,
  total: 1,
  onePerson,
});
const rates = {
  perOrderRupees: "10.00",
  perKmRupees: null,
  approvalId: null,
  mine: false,
  dailyBonuses: [],
};
const nia = {
  person: {
    id: "x",
    phone: "••••••0001",
    displayName: "Nia",
    accountType: "staff",
    roles: ["support"],
    state: "active",
    createdAt: at,
  },
  work: { cases: [], sheets: [] },
  devices: [],
  suspension: null,
  removalId: null,
  registration: null,
};
const drug = (names: string[]) => ({
  drug: [{ productId: "x", productName: "Crocin", ingredients: names.map((name) => ({ name })) }],
  fmcg: [],
});

const CASES: Record<string, Case> = {
  "new bank details of a rider": {
    page: <RiderDetailPage />,
    id: "accountId",
    role: "finance",
    before: { ...rider, bankChange },
    after: { ...rider, bankChange: { ...bankChange, id: "change-2" } },
    press: ["Confirm bank details"],
  },
  "bank details that somebody else decided": {
    page: <RiderDetailPage />,
    id: "accountId",
    role: "finance",
    before: { ...rider, bankChange },
    after: { ...rider, bankChange: null },
    press: ["Refuse bank details"],
  },
  "a rider who sent the documents again": {
    page: <RiderDetailPage />,
    id: "accountId",
    before: rider,
    after: { ...rider, submittedAt: "2026-12-24T05:00:00Z" },
    press: ["Approve"],
  },
  "an application at its next stage": {
    page: <ReviewDetailPage />,
    id: "pharmacyId",
    before: application,
    after: { ...application, status: "pending_admin" },
    press: ["Approve"],
  },
  "an application that was sent again": {
    page: <ReviewDetailPage />,
    id: "pharmacyId",
    before: application,
    after: { ...application, submittedAt: "2026-12-24T05:00:00Z" },
    press: ["Reject"],
  },
  "a request whose values changed": {
    page: <RequestDetailPage />,
    id: "requestId",
    before: request,
    after: {
      ...request,
      sheet: { ...request.sheet, changes: [{ ...request.sheet.changes[0], before: "25.00" }] },
    },
    press: ["Approve"],
  },
  "a request that somebody decided": {
    page: <RequestDetailPage />,
    id: "requestId",
    before: request,
    after: { ...request, request: { ...request.request, state: "expired" } },
    press: ["Reject"],
  },
  "an order that moved on": {
    page: <OrderDetailPage />,
    id: "orderId",
    before: { order, rider: null, bills: [] },
    after: { order: { ...order, status: "PACKED" }, rider: null, bills: [] },
    press: ["Cancel order"],
  },
  "another block request": {
    page: <PharmacyDetailPage />,
    id: "pharmacyId",
    before: {
      ...application,
      status: "approved",
      blockState: "requested",
      request: { id: "one", reason: "Licence", requestedAt: at },
    },
    after: {
      ...application,
      status: "approved",
      blockState: "requested",
      request: { id: "two", reason: "Fraud", requestedAt: at },
    },
    press: ["Approve block"],
  },
  "an order prescription that was decided": {
    page: <OrderPrescriptionDetailPage />,
    id: "orderId",
    before: { ...order, status: "PRESCRIPTION_PENDING" },
    after: { ...order, status: "CANCELLED" },
    press: ["Verify prescription"],
  },
  "a prescription that was decided": {
    page: <PrescriptionDetailPage />,
    id: "prescriptionId",
    before: upload,
    after: { ...upload, status: "approved" },
    press: ["Reject"],
  },
  "a medicine request that was decided": {
    page: <MedicineRequestDetailPage />,
    id: "requestId",
    before: wanted,
    after: { ...wanted, status: "completed" },
    press: ["Reject"],
  },
  "a cash-out whose bank details are now on hold": {
    page: <CashoutDetailPage />,
    id: "cashoutId",
    before: cashoutDetail(),
    after: cashoutDetail({ bankHold: "waiting" }),
    press: ["Mark as sent"],
  },
  "a cash-out that somebody else marked as sent": {
    page: <CashoutDetailPage />,
    id: "cashoutId",
    before: cashoutDetail(),
    after: cashoutDetail({ status: "sent" }),
    press: ["Reject"],
  },
  "a rider whose cash somebody else took": {
    page: <RiderAccountPage />,
    id: "accountId",
    before: cashAccount(),
    after: cashAccount({ held: "10.00", lastDepositAt: at }),
    press: ["Record missing cash"],
  },
  "payouts with another amount": {
    page: <PayoutsPage />,
    before: due("6000.00"),
    after: due("5500.00"),
    press: [/^Choose Shop a/, "Prepare payments"],
  },
  "a payment that somebody else marked as sent": {
    page: <PaymentDetailPage />,
    id: "paymentId",
    before: paymentDetail(),
    after: paymentDetail({ status: "sent" }),
    press: ["Mark as sent"],
  },
  "bank details of a pharmacy that were replaced": {
    page: <ShopPayoutsPage />,
    id: "pharmacyId",
    search: "?tab=bank",
    before: shop({ bank: [shopBank({ state: "waiting" })] }),
    after: shop({ bank: [shopBank({ state: "waiting", account: upi })] }),
    press: ["Confirm bank details"],
  },
  "rates that changed": {
    page: <RiderWorkRatesCard />,
    before: rates,
    after: { ...rates, perKmRupees: "3.00" },
    press: ["Send for approval"],
  },
  "a person with other roles": {
    page: <UserDetailPage />,
    id: "staffId",
    before: nia,
    after: { ...nia, person: { ...nia.person, roles: ["finance"] } },
    press: ["Change roles"],
  },
  "a person who has other work now": {
    page: <UserDetailPage />,
    id: "staffId",
    before: nia,
    after: { ...nia, work: { cases: [{ id: "c", ticket: "TKT-1", subject: "Late" }], sheets: [] } },
    press: ["Disable"],
  },
  "recovery codes that were replaced in another window": {
    page: <AccountPage />,
    before: { email: null, waiting: null, left: 3, createdAt: at },
    after: { email: null, waiting: null, left: 10, createdAt: "2026-12-24T05:00:00Z" },
    press: ["Create new codes"],
  },
  "a product row at another place": {
    page: <CatalogEditorPage kind="drug" />,
    id: "productId",
    before: drug(["Paracetamol", "Caffeine"]),
    after: drug(["Caffeine", "Paracetamol"]),
    press: ["Edit Paracetamol"],
  },
};

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

// fix round 2, N-1: a press must never decide about something that nobody checked.
describe("a dialog whose record loads again", () => {
  it.each(Object.entries(CASES))("closes for %s", async (_name, item) => {
    let body = item.before;
    const calls = serve((url, sent) => {
      if (url.pathname.endsWith("/approvals/why")) return json(request.why);
      if (url.pathname.endsWith("/reason-codes")) return json(reasonCodes);
      if (url.pathname.endsWith("/staff/role-guide")) return json({ roles: [], rights: [] });
      return sent.method === "GET" ? json(body) : undefined;
    });
    openPage(`/x${item.search ?? ""}`, { [`/:${item.id}`]: item.page }, item.role ?? "admin");
    for (const name of item.press) {
      const found = await screen.findAllByRole(
        name.toString().includes("Choose Shop") ? "checkbox" : "button",
        { name },
      );
      fireEvent.click(found[0]!);
    }
    const dialog = await screen.findByRole("dialog");
    const field = within(dialog).queryAllByRole("textbox").at(-1);
    if (field) fireEvent.change(field, { target: { value: "Typed before" } });

    // The same record again: nothing is lost.
    const loads = calls.length;
    reconnect();
    await vi.waitFor(() => expect(calls.length).toBeGreaterThan(loads));
    await vi.waitFor(() => expect(screen.queryByText(/^You are offline/)).toBeNull());
    expect(screen.getByRole("dialog")).toBe(dialog);

    body = item.after;
    reconnect();
    await vi.waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    expect(
      screen.getByText(
        /^(This changed while the question was open|The rider changed the bank details again\.)/,
      ),
    ).toBeTruthy();
    // The text of the email is asked for with a POST. Nothing else may go out.
    expect(calls.filter(([line]) => !/^GET|preview$/.test(line))).toEqual([]);
  });
});
