import type { Right } from "@/libs/types";
import type {
  ApprovalReceipt,
  ApprovalRequest,
  ApprovalState,
  OnePerson,
  SecondToFail,
  WhySecondPerson,
} from "@/libs/types/approvals";
import type { Tone } from "@/libs/types/tone";
import { displayDateTime } from "@/libs/utils/dateUtils";
import { rupees } from "@/libs/utils/rupees";

const STATES: Record<ApprovalState, { label: string; tone: Tone }> = {
  waiting: { label: "Waiting", tone: "warn" },
  approved: { label: "Approved", tone: "good" },
  rejected: { label: "Rejected", tone: "bad" },
  withdrawn: { label: "Withdrawn", tone: "quiet" },
  expired: { label: "Expired", tone: "quiet" },
  failed: { label: "Failed", tone: "bad" },
};

export const STATE_TABS: { value: ApprovalState | "all"; label: string }[] = [
  ...Object.entries(STATES).map(([value, { label }]) => ({
    value: value as ApprovalState,
    label,
  })),
  { value: "all", label: "All" },
];

export function stateView(state: ApprovalState) {
  return STATES[state];
}

type Place = {
  path: string;
  right: Right;
  pay: (row: ApprovalRequest) => string;
  page: string;
};

/** The page of who gets the money, and the page where finance marks it as paid. */
const RECEIVERS: Record<string, Place> = {
  pharmacy: {
    path: "/pharmacies",
    right: "pharmacies:read",
    // A request from before payments existed names orders, so it opens the list.
    pay: (row) =>
      row.targetType === "payment"
        ? `/payouts/payments/${row.targetId}`
        : `/payouts/payments?pharmacyId=${row.receiverId}`,
    page: "Pharmacy payments",
  },
  rider: {
    path: "/riders",
    right: "rider-bank:read",
    pay: (row) => `/cash-outs/${row.targetId}`,
    page: "Cash-outs",
  },
};

export function receiverTarget(row: ApprovalRequest): { to: string; right: Right } | null {
  const place = RECEIVERS[row.receiverType ?? ""];
  return place ? { to: `${place.path}/${row.receiverId}`, right: place.right } : null;
}

/** Where an approved payment is marked as paid. */
export function paidOn(row: ApprovalRequest): { to: string; page: string } | null {
  const place = RECEIVERS[row.receiverType ?? ""];
  return place ? { to: place.pay(row), page: place.page } : null;
}

/** Tells the person who asked what happens now and until when. */
export function sentNotice({ title, expiresAt, runsAt }: ApprovalReceipt): string {
  return runsAt
    ? `"${title}" waits. You are the only active admin, so it runs by itself on ${displayDateTime(runsAt)}. An email went to you. You can stop it until then on the page My requests.`
    : `"${title}" was sent for approval. If nobody decides it by ${displayDateTime(expiresAt)}, it expires. The state is on the page My requests.`;
}

/** For example "₹5,000 within 24 hours". */
export function limitText({ amount, hours }: OnePerson): string {
  return `${rupees(amount).replace(/\.00$/, "")} within ${hours} hours`;
}

export function whyText({ reason, onePerson }: WhySecondPerson): string {
  if (reason === "always") return "This action needs a second person.";
  const rule = `One person can pay one receiver up to ${limitText(onePerson)}.`;
  if (reason === "amount") return `${rule} This amount is more than that.`;
  if (reason === "total") {
    return `${rule} This amount and the payments below are together more than that.`;
  }
  return `${rule} This amount is not more than that, so it does not need a second person.`;
}

const FAIL: Record<NonNullable<SecondToFail>, string> = {
  paid: "It was marked as paid",
  approved: "A second person approved this transfer",
  amount: "The amount is above the limit of one person",
};

/** For the dialog that says that a transfer failed. Empty when one person can do it. */
export function failText(why: SecondToFail): string | undefined {
  return why ? `${FAIL[why]}, so an admin decides this. Nothing changes before that.` : undefined;
}

export function sheetValue(kind: string, value: string | null): string {
  if (value === null || value === "") return "—";
  if (kind === "money") return rupees(value);
  return kind === "time" ? displayDateTime(value) : value;
}
