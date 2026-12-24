import type {
  ApprovalReceipt,
  ApprovalRequest,
  ApprovalSheet,
  OnePerson,
  SecondToFail,
} from "../approvals";
import type { Paged, PageQuery } from "../paged";

/** Goods, less the discount that the shop bears, less returns and commission, plus corrections. */
export type Parts = {
  goods: string;
  discount: string;
  returned: string;
  commission: string;
  correction: string;
  amount: string;
};

/** Of the pharmacy: no details, new details on hold, or details that can be used. */
export type BankState = "missing" | "waiting" | "ready";

/** Everything that MedMate owes one pharmacy and that is in no payment. */
export type DueShop = {
  pharmacyId: string;
  pharmacy: string | null;
  orders: number;
  parts: Parts;
  held: string;
  /** Of orders that were delivered less than `waitDays` ago. */
  waiting: string;
  /** Below zero when the pharmacy owes MedMate. */
  toPay: string;
  bank: BankState;
  onHold: boolean;
  owesSince: string | null;
  /** How much the pharmacy owes MedMate then, with what is on hold and what waits. */
  owes: string | null;
};

export type DuePage = Paged & {
  rows: DueShop[];
  /** Of all pharmacies that can be paid now, also those that a search leaves out. */
  toPay: string;
  waitDays: number;
  onePerson: OnePerson;
};

export type DueQuery = PageQuery & { q: string; show: string };

export type OrderState = "waiting" | "held" | "due" | "in_payment" | "paid";

export type OrderRow = {
  /** Of the payout. The order has its own id. */
  id: string;
  orderId: string;
  pharmacyId: string;
  pharmacy: string | null;
  deliveredAt: string;
  payableFrom: string;
  parts: Parts;
  medmateDiscount: string;
  /** Returns and corrections that are settled in another payment. */
  later: string;
  state: OrderState;
  paymentId: string | null;
  paidAt: string | null;
  reference: string | null;
  /** Of the payment with this order. */
  paymentStatus: PaymentStatus | null;
};

export type OrderPage = Paged & { rows: OrderRow[] };

/**
 * The status "due" is only what can be paid now or after the waiting time. "unpaid" is everything
 * without "paid", so also what is on hold or in a payment on its way.
 */
export type OrderFilters = { pharmacyId: string; status: string; from: string; to: string };

export type PaymentStatus = "prepared" | "approved" | "sent" | "paid" | "withdrawn" | "failed";

export type PaymentRow = {
  id: string;
  pharmacyId: string;
  pharmacy: string | null;
  status: PaymentStatus;
  total: string;
  reference: string | null;
  /** "missing": it needs a second person, and the last request was not approved. */
  approval: "none" | "waiting" | "approved" | "missing";
  preparedBy: string | null;
  preparedAt: string;
  approvedBy: string | null;
  sentAt: string | null;
  paidAt: string | null;
  /** The day in the statement of the bank. */
  paidOn: string | null;
  /** Bank details that were recorded after this payment was sent to its own ones. */
  newBank: {
    /** The masked account of this payment. */
    madeFor: string;
    state: "waiting" | "confirmed";
    recordedAt: string;
  } | null;
};

export type PaymentPage = Paged & { rows: PaymentRow[] };

export type PaymentFilters = { pharmacyId: string; status: string; reference: string };

/** The number is masked. */
export type BankAccount = {
  id: string;
  kind: "bank" | "upi";
  holder: string | null;
  number: string;
  ifsc: string | null;
};

export type Entry = {
  id: string;
  kind: "order" | "return" | "manual";
  payoutId: string;
  orderId: string;
  deliveredAt: string;
  at: string;
  parts: Parts;
  medmateDiscount: string;
  reason: string | null;
  note: string | null;
  approvalId: string | null;
};

export type PaymentStep = {
  step: PaymentStatus;
  at: string;
  by: string | null;
  note: string | null;
  approvalId: string | null;
};

export type PaymentDetail = {
  payment: PaymentRow;
  /** Empty for a payment from before the bank details were stored. */
  account: BankAccount | null;
  entries: Entry[];
  sum: Parts;
  warnings: ApprovalSheet["warnings"];
  history: PaymentStep[];
  request: ApprovalRequest | null;
  /** The open request to mark it as failed. */
  failRequest: string | null;
  secondToFail: SecondToFail;
};

export type BankChange = {
  account: BankAccount;
  state: "waiting" | "confirmed" | "refused" | "replaced";
  before: BankAccount | null;
  /** The number to call: the one from before the change. */
  phone: string | null;
  recordedBy: string | null;
  recordedAt: string;
  decidedAt: string | null;
  request: string | null;
};

export type PayoutHold = {
  id: string;
  /** Empty when the whole pharmacy is on hold. */
  payoutId: string | null;
  orderId: string | null;
  source: "staff" | "lock";
  reason: string | null;
  note: string | null;
  /** Only a second person ends it. */
  strict: boolean;
  setBy: string | null;
  setAt: string;
  releasedAt: string | null;
  releasedBy: string | null;
  releaseReason: string | null;
  request: string | null;
};

export type ShopDetail = {
  pharmacyId: string;
  pharmacy: string | null;
  /** Everything that is not paid, also what is in a payment. */
  balance: string;
  /** Nobody can release the hold of the lock while it is true. */
  locked: boolean;
  due: DueShop | null;
  /** The newest first. */
  bank: BankChange[];
  holds: PayoutHold[];
  /** Payments that are not finished. */
  live: PaymentRow[];
};

export type OrderPayout = {
  order: OrderRow;
  entries: Entry[];
  sum: Parts;
  request: string | null;
  /** The open hold that staff put on this order. */
  hold: PayoutHold | null;
};

export type Movement = {
  id: string;
  at: string;
  kind: "order" | "return" | "manual" | "payment" | "payment_failed";
  orderId: string | null;
  paymentId: string | null;
  parts: Parts;
  balance: string;
  reference: string | null;
  paidOn: string | null;
  reason: string | null;
};

export type Statement = {
  pharmacyId: string;
  pharmacy: string | null;
  from: string;
  to: string;
  opening: string;
  movements: Movement[];
  /** Without an amount until the rules for them are known. */
  taxes: { name: string; amount: string | null }[];
  closing: string;
};

export type StatementQuery = { pharmacyId: string; from: string; to: string };

/** What came of one pharmacy when payments were prepared. */
export type Prepared = {
  pharmacyId: string;
  pharmacy: string | null;
  paymentId: string | null;
  total: string | null;
  problem: string | null;
  approval: ApprovalReceipt | null;
};
