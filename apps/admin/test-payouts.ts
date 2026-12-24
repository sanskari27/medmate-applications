import type {
  BankAccount,
  BankChange,
  DueShop,
  Entry,
  OrderRow,
  Parts,
  PaymentDetail,
  PaymentRow,
  PayoutHold,
  ShopDetail,
} from "@/libs/types/payouts";

/** Records of payouts as the server sends them, for the tests of the pages. */
export const parts = (amount: string, more: Partial<Parts> = {}): Parts => ({
  goods: amount,
  discount: "0.00",
  returned: "0.00",
  commission: "0.00",
  correction: "0.00",
  amount,
  ...more,
});

export const dueShop = (id: string, more: Partial<DueShop> = {}): DueShop => ({
  pharmacyId: id,
  pharmacy: `Shop ${id}`,
  orders: 2,
  parts: parts("150.00"),
  held: "20.00",
  waiting: "30.00",
  toPay: "100.00",
  bank: "ready",
  onHold: false,
  owesSince: null,
  owes: null,
  ...more,
});

export const payment = (more: Partial<PaymentRow> = {}): PaymentRow => ({
  id: "pay-1",
  pharmacyId: "a",
  pharmacy: "Shop a",
  status: "prepared",
  total: "1000.00",
  reference: null,
  approval: "none",
  preparedBy: "Asha",
  preparedAt: "2026-12-24T04:00:00Z",
  approvedBy: null,
  sentAt: null,
  paidAt: null,
  paidOn: null,
  newBank: null,
  ...more,
});

export const account: BankAccount = {
  id: "bank-1",
  kind: "bank",
  holder: "Shop A",
  number: "•••• 9012",
  ifsc: "HDFC0001234",
};

export const upi: BankAccount = {
  id: "bank-2",
  kind: "upi",
  holder: null,
  number: "sh•••@okaxis",
  ifsc: null,
};

export const entry = (more: Partial<Entry> = {}): Entry => ({
  id: "payout-1",
  kind: "order",
  payoutId: "payout-1",
  orderId: "abcdef00-0000-4000-8000-000000000001",
  deliveredAt: "2026-12-10T04:00:00Z",
  at: "2026-12-10T04:00:00Z",
  parts: parts("1000.00"),
  medmateDiscount: "0.00",
  reason: null,
  note: null,
  approvalId: null,
  ...more,
});

export const paymentDetail = (
  row: Partial<PaymentRow> = {},
  more: Partial<PaymentDetail> = {},
): PaymentDetail => ({
  payment: payment(row),
  account,
  entries: [entry()],
  sum: parts("1000.00"),
  warnings: [],
  history: [
    { step: "prepared", at: "2026-12-24T04:00:00Z", by: "Asha", note: null, approvalId: null },
  ],
  request: null,
  failRequest: null,
  secondToFail: null,
  ...more,
});

export const bankChange = (more: Partial<BankChange> = {}): BankChange => ({
  account,
  state: "confirmed",
  before: null,
  phone: "+919800011122",
  recordedBy: "Asha",
  recordedAt: "2026-12-01T04:00:00Z",
  decidedAt: "2026-12-02T04:00:00Z",
  request: null,
  ...more,
});

export const hold = (more: Partial<PayoutHold> = {}): PayoutHold => ({
  id: "hold-1",
  payoutId: "payout-1",
  orderId: "abcdef00-0000-4000-8000-000000000001",
  source: "staff",
  reason: "A complaint is open",
  note: null,
  strict: false,
  setBy: "Asha",
  setAt: "2026-12-20T04:00:00Z",
  releasedAt: null,
  releasedBy: null,
  releaseReason: null,
  request: null,
  ...more,
});

export const shop = (more: Partial<ShopDetail> = {}): ShopDetail => ({
  pharmacyId: "a",
  pharmacy: "Shop a",
  balance: "1150.00",
  locked: false,
  due: dueShop("a"),
  bank: [bankChange()],
  holds: [],
  live: [],
  ...more,
});

export const orderRow = (more: Partial<OrderRow> = {}): OrderRow => ({
  id: "payout-1",
  orderId: "abcdef00-0000-4000-8000-000000000001",
  pharmacyId: "a",
  pharmacy: "Shop a",
  deliveredAt: "2026-12-10T04:00:00Z",
  payableFrom: "2026-12-17T04:00:00Z",
  parts: parts("1000.00"),
  medmateDiscount: "0.00",
  later: "0.00",
  state: "due",
  paymentId: null,
  paidAt: null,
  reference: null,
  paymentStatus: null,
  ...more,
});
