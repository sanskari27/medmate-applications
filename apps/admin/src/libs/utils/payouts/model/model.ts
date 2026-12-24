import type {
  BankAccount,
  BankChange,
  BankState,
  DueShop,
  Entry,
  Movement,
  OrderState,
  PaymentRow,
  PaymentStatus,
  PayoutHold,
} from "@/libs/types/payouts";
import type { Tone } from "@/libs/types/tone";
import { formatWhen, money, shortId } from "@/libs/utils/orders/model";

type View = { label: string; tone: Tone };

const ORDER_STATES: Record<OrderState, View> = {
  waiting: { label: "In the waiting time", tone: "quiet" },
  held: { label: "On hold", tone: "bad" },
  due: { label: "Due", tone: "warn" },
  in_payment: { label: "In a payment", tone: "info" },
  paid: { label: "Paid", tone: "good" },
};

export function orderView(state: OrderState): View {
  return ORDER_STATES[state];
}

const FILES: Record<string, string> = {
  due: "can-be-paid-or-waits",
  unpaid: "not-paid",
  paid: "paid",
};

/** The name says what is inside, because somebody can make transfers from this file. */
export function ordersFile(status: string): string {
  return `payout-orders-${FILES[status] ?? "all"}.csv`;
}

const PAYMENT_STATES: Record<PaymentStatus, View> = {
  prepared: { label: "Prepared", tone: "info" },
  approved: { label: "Approved", tone: "info" },
  sent: { label: "Sent to the bank", tone: "warn" },
  paid: { label: "Paid", tone: "good" },
  withdrawn: { label: "Withdrawn", tone: "quiet" },
  failed: { label: "Failed", tone: "bad" },
};

export const PAYMENT_TABS = [
  { value: "", label: "All" },
  ...Object.entries(PAYMENT_STATES).map(([value, { label }]) => ({ value, label })),
];

export function stepLabel(step: PaymentStatus): string {
  return PAYMENT_STATES[step].label;
}

export function paymentView({ status, approval }: PaymentRow): View {
  if (status !== "prepared" || approval === "none") return PAYMENT_STATES[status];
  return approval === "waiting"
    ? { label: "Waits for approval", tone: "warn" }
    : { label: "Needs approval", tone: "warn" };
}

/** The payment has not left MedMate and nobody has to decide about it first. */
export function canSend({ status, approval }: PaymentRow): boolean {
  return status === "approved" || (status === "prepared" && approval === "none");
}

/** The one rule for "failed", because the orders can be paid a second time after it. */
export const FAILED_WHEN =
  "Look at the bank first. Mark a payment as failed only when no transfer was made, or when the bank confirms that the money did not arrive or came back.";

/** What to do when the bank details changed after the payment was sent. */
export function newBankText({ newBank }: PaymentRow): string | null {
  if (!newBank) return null;
  const waits = newBank.state === "waiting";
  return [
    `This payment was made for the account ${newBank.madeFor}.`,
    `Other bank details were recorded on ${formatWhen(newBank.recordedAt)}${
      waits ? ", and no admin has confirmed them yet." : " and are in use now."
    }`,
    "If no transfer was made, do not make it now.",
    FAILED_WHEN,
    `After that, prepare it again${
      waits ? " when the new details are confirmed" : ""
    }. In every other case, finish this payment as usual.`,
  ].join(" ");
}

const BANKS: Record<BankState, View> = {
  missing: { label: "Bank details missing", tone: "bad" },
  waiting: { label: "New bank details on hold", tone: "warn" },
  ready: { label: "Confirmed", tone: "good" },
};

export function bankView(state: BankState): View {
  return BANKS[state];
}

const CHANGES: Record<BankChange["state"], View> = {
  waiting: { label: "On hold", tone: "warn" },
  confirmed: { label: "Confirmed", tone: "good" },
  refused: { label: "Refused", tone: "bad" },
  replaced: { label: "Replaced before the call", tone: "quiet" },
};

export function changeView(state: BankChange["state"]): View {
  return CHANGES[state];
}

export function accountText({ kind, holder, number, ifsc }: BankAccount): string {
  return kind === "upi" ? `UPI ${number}` : [holder, number, ifsc].join(", ");
}

/** An amount that lowers the payout, written with the sign that it has in the sum. */
export function less(value: string): string {
  if (Number(value) === 0) return money(value);
  return money(value.startsWith("-") ? value.slice(1) : `-${value}`);
}

export function shopName(name: string | null): string {
  return name || "Pharmacy without a name";
}

export function canPrepare({ bank, onHold, toPay }: DueShop): boolean {
  return bank === "ready" && !onHold && Number(toPay) > 0;
}

const ENTRIES: Record<Entry["kind"], string> = {
  order: "Order",
  return: "Goods returned",
  manual: "Correction",
};

export function entryLabel(kind: Entry["kind"]): string {
  return ENTRIES[kind];
}

const MOVEMENTS: Record<Movement["kind"], string> = {
  order: "Order delivered",
  return: "Goods returned",
  manual: "Correction",
  payment: "Paid to the pharmacy",
  payment_failed: "Payment came back",
};

export function movementLabel(kind: Movement["kind"]): string {
  return MOVEMENTS[kind];
}

/** What is on hold and why, in one line. */
export function holdText({ orderId, reason, note }: PayoutHold): string {
  const what = orderId ? `Order ${shortId(orderId)}` : "The whole pharmacy";
  return [what, reason, note].filter(Boolean).join(". ");
}
