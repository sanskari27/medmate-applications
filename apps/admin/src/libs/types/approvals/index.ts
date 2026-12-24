import type { Paged, PageQuery } from "@/libs/types/paged";

export type ApprovalState =
  "waiting" | "approved" | "rejected" | "withdrawn" | "expired" | "failed";

/** An action that waits for a second person, or what became of it. */
export type ApprovalRequest = {
  id: string;
  type: string;
  /** What happens, in words of the server, such as "Pay a cash-out". */
  title: string;
  state: ApprovalState;
  targetType: string;
  targetId: string;
  /** Empty when the action pays nobody. */
  amount: string | null;
  receiverType: string | null;
  receiverId: string | null;
  /** Empty also when this person has lost the right to read it. */
  receiver: string | null;
  reason: string;
  askedById: string;
  askedBy: string | null;
  askedAt: string;
  decidedBy: string | null;
  decidedAt: string | null;
  /** Why it was rejected, or why it failed. */
  note: string | null;
  singleAdmin: boolean;
  /** Only while the only active admin waits: the action then runs by itself. */
  runsAt: string | null;
  expiresAt: string;
};

export type ApprovalPage = Paged & {
  rows: ApprovalRequest[];
  /** Hours until a request ends that nobody decides. */
  expiresAfter: number;
};

/** Why only a second person can say that a transfer failed, or null when one person can. */
export type SecondToFail = "paid" | "approved" | "amount" | null;

/** What one person can pay to one receiver, and within how many hours. */
export type OnePerson = { amount: string; hours: number };

/** Why an action needs a second person, as it was when somebody asked. */
export type WhySecondPerson = {
  /** The amount alone, the total with the counted payments, always, or not at all. */
  reason: "amount" | "total" | "always" | "none";
  onePerson: OnePerson;
  /** Hours until the action of the only active admin runs. */
  onlyAdminWaits: number;
  /** Of the counted payments, without this one. */
  total: string;
  counted: CountedPayment[];
};

export type CountedPayment = {
  state: "waiting" | "prepared" | "approved" | "sent" | "paid" | "failed";
  amount: string;
  at: string;
  /** Who asked for it, approved it or paid it. */
  by: string | null;
  /** Empty when one person paid it alone. */
  approvalId: string | null;
};

/** Without a receiver for an action that pays nobody. */
export type WhyQuery = { type: string; receiverId?: string; amount?: string };

export type ApprovalQuery = PageQuery & { state: ApprovalState | "" };

/** A number is masked, and it can be shown in full with a reason. */
type ValueKind = "text" | "money" | "time" | "number";

export type ApprovalSheet = {
  facts: {
    label: string;
    kind: ValueKind | "pharmacy" | "rider";
    value: string | null;
    /** The pharmacy, the rider, or the bank details that hold the number. */
    recordId?: string | null;
  }[];
  changes: { label: string; kind: ValueKind; before: string | null; after: string | null }[];
  /** The records inside one payment. */
  items: { recordType: string; recordId: string; at: string; amount: string }[];
  /** Facts that the approver must know, with their date. */
  warnings: { text: string; at: string | null }[];
};

export type ApprovalDetail = {
  request: ApprovalRequest;
  why: WhySecondPerson;
  sheet: ApprovalSheet;
  earlier: ApprovalRequest[];
  /** The reader cannot approve before `until`, or never without it. Rejecting stays possible. */
  held?: { until: string | null; why: string } | null;
};

/** The answer to the person who asked. */
export type ApprovalReceipt = {
  id: string;
  title: string;
  expiresAt: string;
  runsAt: string | null;
};

export type ReasonCode = {
  code: string;
  label: string;
  /** What the customer reads about a cancelled order, or the rider about a rejected cash-out. */
  told: string | null;
};

export type ReasonArea =
  | "order_cancel"
  | "pharmacy_stop"
  | "rider_stop"
  | "staff_removal"
  | "money_correction"
  | "cashout_reject"
  | "payout_hold";

export type ReasonCodes = { area: string; codes: ReasonCode[] }[];

/** What the server takes for a coded reason. */
export type CodedReason = { reasonCode: string; note: string };
