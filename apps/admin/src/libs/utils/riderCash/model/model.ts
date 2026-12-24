import type {
  CashHolding,
  CashLine,
  Cashout,
  CashoutDetail,
  CashoutStatus,
} from "@/libs/types/riderCash";
import type { Tone } from "@/libs/types/tone";
import { ageText } from "@/libs/utils/dateUtils";
import { money } from "@/libs/utils/orders/model";
import { sumRupees } from "@/libs/utils/rupees";

type View = { label: string; tone: Tone };

export function riderName({ name, phone }: { name: string | null; phone?: string | null }): string {
  return name ?? phone ?? "Rider";
}

const KINDS: Record<CashLine["kind"], string> = {
  collected: "Collected from a customer",
  deposited: "Deposit",
  shortage: "Missing cash",
  repaid: "Repayment",
  correction: "Correction",
};

const METHODS = { cash: "in cash", bank: "by bank transfer", upi: "by UPI" };

/** For example "Deposit by UPI". */
export function cashWhat({ kind, method }: CashLine): string {
  return method ? `${KINDS[kind]} ${METHODS[method]}` : KINDS[kind];
}

const RECENT = 30 * 60_000;

/** Two people at the cash desk can count the same money, so the form names the last entry. */
export function recentHandIn(
  what: "deposit" | "repayment",
  { lastDepositAt, lastRepaymentAt }: CashHolding,
  entries: CashLine[],
  now = Date.now(),
): string | null {
  const deposit = what === "deposit";
  const at = deposit ? lastDepositAt : lastRepaymentAt;
  if (!at || now - new Date(at).getTime() > RECENT) return null;
  const last = entries.find(
    (row) => row.kind === (deposit ? "deposited" : "repaid") && row.at === at,
  );
  const size = last && (deposit ? last.amount : last.owed).replace("-", "");
  return `A ${what}${size ? ` of ${money(size)}` : ""} was recorded ${ageText(at, now).toLowerCase()} ago. Record another one only for other money.`;
}

/** What a step changed. Nothing changed reads better as a dash. */
export function signed(value: string): string {
  if (Number(value) === 0) return "—";
  return value.startsWith("-") ? money(value) : `+${money(value)}`;
}

/** What the rider holds and owes when this much of an entry is taken back. */
export function afterCorrection(
  { held, owed }: CashHolding,
  { amount, owed: debt }: CashLine,
  back: string,
): { held: string; owed: string } {
  const undo = (sum: string, change: string) =>
    Number(change) === 0 ? sum : sumRupees([sum, change.startsWith("-") ? back : `-${back}`]);
  return { held: undo(held, amount), owed: undo(owed, debt) };
}

const STATES: Record<Exclude<CashoutStatus, "requested">, View> = {
  sent: { label: "Sent to the bank", tone: "warn" },
  paid: { label: "Paid", tone: "good" },
  rejected: { label: "Rejected", tone: "quiet" },
  failed: { label: "Transfer failed", tone: "bad" },
};

export const CASHOUT_TABS = [
  { value: "requested", label: "Waiting" },
  ...Object.entries(STATES).map(([value, { label }]) => ({
    value,
    label: value === "failed" ? "Failed or returned" : label,
  })),
  { value: "", label: "All" },
];

/** What must happen before a new cash-out can go out. */
export function cashoutStep(row: Cashout): "call" | "refused" | "wait" | "pay" | "ask" {
  if (row.bankHold) return row.bankHold === "waiting" ? "call" : "refused";
  if (row.approval === "waiting") return "wait";
  return row.approval || row.alone ? "pay" : "ask";
}

const STEPS: Record<ReturnType<typeof cashoutStep>, View> = {
  call: { label: "New bank details", tone: "warn" },
  refused: { label: "Bank details refused", tone: "bad" },
  wait: { label: "Waits for approval", tone: "warn" },
  pay: { label: "Ready to pay", tone: "info" },
  ask: { label: "Needs approval", tone: "warn" },
};

export function cashoutView(row: Cashout): View {
  if (row.status === "requested") return STEPS[cashoutStep(row)];
  return row.status === "failed" && row.wasPaid
    ? { label: "Paid, then returned", tone: "bad" }
    : STATES[row.status];
}

/** Cash-outs from before the reference was asked for have none. */
export function referenceText({ reference, wasPaid }: Cashout): string | null {
  return reference ?? (wasPaid ? "No reference was stored" : null);
}

const HISTORY: Record<CashoutDetail["steps"][number]["step"], string> = {
  requested: "Asked for by the rider",
  approved: "Approved",
  sent: "Marked as sent",
  paid: "Marked as paid",
  rejected: "Rejected",
  failed: "Money returned to the wallet",
  agreed: "Return approved",
};

export function stepLabel(step: keyof typeof HISTORY): string {
  return HISTORY[step];
}
