import type { OnePerson, SecondToFail } from "../approvals";
import type { Paged, PageQuery } from "../paged";

/** What one rider holds for MedMate, and what the rider owes after missing cash. */
export type CashHolding = {
  accountId: string;
  name: string | null;
  phone: string | null;
  held: string;
  owed: string;
  /** The oldest collection that no deposit has settled. */
  oldestAt: string | null;
  lastDepositAt: string | null;
  lastRepaymentAt: string | null;
  late: boolean;
};

export type CashQuery = PageQuery & { q: string; show: string };

export type CashPage = Paged & {
  riders: CashHolding[];
  /** Of all riders, also when the list shows only some. */
  held: string;
  owed: string;
  late: number;
  lateHours: number;
};

export type CashKind = "collected" | "deposited" | "shortage" | "repaid" | "correction";

/** One entry, with both sums after it. `amount` changes the cash held, `owed` the debt. */
export type CashLine = {
  id: string;
  receipt: string;
  kind: CashKind;
  amount: string;
  owed: string;
  heldAfter: string;
  owedAfter: string;
  orderId: string | null;
  at: string;
  by: string | null;
  method: "cash" | "bank" | "upi" | null;
  reference: string | null;
  photo: boolean;
  correctsId: string | null;
  /** What can still be taken back. Empty for a collection. */
  left: string | null;
  reason: string | null;
  note: string | null;
  approvalId: string | null;
  /** This person recorded it, or asked the second person for it. */
  mine: boolean;
};

/** A request that a second person has not decided. The sums do not contain it. */
export type CashWaiting = {
  id: string;
  kind: "shortage" | "correction";
  amount: string;
  mine: boolean;
};

export type CashAccount = Paged & {
  rider: CashHolding;
  wallet: string;
  entries: CashLine[];
  waiting: CashWaiting[];
};

export type CashDeposit = {
  accountId: string;
  entryId: string;
  receipt: string;
  amount: string;
  held: string;
  owed: string;
};

export type CashoutStatus = "requested" | "sent" | "paid" | "rejected" | "failed";

export type Cashout = {
  id: string;
  accountId: string;
  name: string | null;
  amount: string;
  status: CashoutStatus;
  payoutKind: string;
  accountHolder: string | null;
  accountNumber: string | null;
  ifsc: string | null;
  upiId: string | null;
  createdAt: string;
  /** The rider changed the bank details before this request, and nobody confirmed them. */
  bankHold: "waiting" | "refused" | null;
  approval: "waiting" | "approved" | null;
  approvalId: string | null;
  /** This person asked for the approval. */
  mine: boolean;
  /** One person can pay it without a second one. */
  alone: boolean;
  /** It was marked as paid once, also when the money came back later. */
  wasPaid: boolean;
  reference: string | null;
  paidOn: string | null;
  /** When it came into its state, and who did that. */
  at: string;
  by: string | null;
};

export type CashoutQuery = PageQuery & { status: string; q: string };

export type CashoutPage = Paged & { cashouts: Cashout[]; onePerson: OnePerson };

export type CashoutDetail = {
  cashout: Cashout;
  steps: { step: CashoutStatus | "approved" | "agreed"; at: string; by: string | null }[];
  walletBefore: string | null;
  walletAfter: string | null;
  wallet: string;
  held: string;
  owed: string;
  reason: string | null;
  note: string | null;
  /** What the rider reads about a rejected one. */
  told: string | null;
  /** Other riders who are paid to the same account now. */
  sameAccount: string[];
  /** The open request to return the money. */
  failing: string | null;
  /** This person asked for it. */
  failingMine: boolean;
  /** This person marked it as sent, so this person makes the transfer. */
  sentByMe: boolean;
  secondToFail: SecondToFail;
  /** What the rider owes more than at the request. */
  newDebt: string | null;
  earlier: Cashout[];
  onePerson: OnePerson;
};

export type StatementDay = { accountId: string; day: string };

/** One rider and one day in India time. */
export type RiderStatement = {
  accountId: string;
  name: string | null;
  day: string;
  pay: string;
  bonus: string;
  paidOut: string;
  returned: string;
  collected: string;
  deposited: string;
  shortage: string;
  repaid: string;
  correctedHeld: string;
  correctedOwed: string;
  heldAfter: string;
  owedAfter: string;
  credits: { at: string; kind: "earn" | "bonus"; amount: string; orderId: string }[];
  cashouts: Cashout[];
  cash: CashLine[];
};
