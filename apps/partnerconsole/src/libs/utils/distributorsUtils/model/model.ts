import { displayDateTime } from "@/libs/utils/dateUtils";
import { inr as formatInr } from "@/libs/utils/moneyUtils";

export const inr = formatInr;

export const PAYMENT_TERMS = [
  "Advance",
  "On delivery",
  "7 days credit",
  "15 days credit",
  "30 days credit",
  "45 days credit",
] as const;

export const PAYMENT_MODES = [
  { value: "cash", label: "Cash" },
  { value: "upi", label: "UPI" },
  { value: "card", label: "Card" },
  { value: "bank_transfer", label: "Bank transfer" },
] as const;

const GSTIN = /^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$/;
const EMAIL = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;
const MOBILE = /^[6-9]\d{9}$/;
const NAME_MAX = 120;
const CONTACT_MAX = 100;
const PHONE_MAX = 20;
const EMAIL_MAX = 160;
const LICENCE_MIN = 5;
const LICENCE_MAX = 40;
const ADDRESS_MAX = 300;
const PLACE_MAX = 80;
const OPENING_MAX = 2147483647;

export type PaymentMode = (typeof PAYMENT_MODES)[number]["value"];
export type TransactionType = "purchase" | "payment" | "return" | "reversal";

export type DistributorTransaction = {
  id: string;
  type: TransactionType;
  amountRupees: number;
  reference: string | null;
  note: string | null;
  mode: PaymentMode | null;
  recordedAt: string;
  runningBalanceRupees: number;
};

export type Distributor = {
  id: string;
  name: string;
  contactPerson: string | null;
  phone: string;
  email: string | null;
  gstin: string | null;
  drugLicenceNumber: string | null;
  address: string | null;
  city: string | null;
  state: string | null;
  paymentTerms: string;
  openingBalanceRupees: number;
  outstandingRupees: number;
  active: boolean;
  showInPurchases: boolean;
  transactions?: DistributorTransaction[];
};

export type PaymentList = {
  payments: DistributorTransaction[];
  page: number;
  size: number;
  total: number;
  openingBalanceRupees?: number;
  purchaseTotalRupees?: number;
  paymentTotalRupees?: number;
  returnTotalRupees?: number;
};

export type DistributorList = { distributors: Distributor[] };
export type DistributorOne = { distributor: Distributor };

export type DistributorDraft = {
  name: string;
  contactPerson: string;
  phone: string;
  email: string;
  gstin: string;
  drugLicenceNumber: string;
  address: string;
  city: string;
  state: string;
  paymentTerms: string;
  openingBalance: string;
  active: boolean;
  showInPurchases: boolean;
};

export type DistributorPayload = {
  name: string;
  contactPerson: string | null;
  phone: string;
  email: string | null;
  gstin: string | null;
  drugLicenceNumber: string | null;
  address: string | null;
  city: string | null;
  state: string | null;
  paymentTerms: string;
  openingBalanceRupees: number;
  active: boolean;
  showInPurchases: boolean;
};

export type PaymentPayload = {
  amountRupees: number;
  mode: PaymentMode;
  note: string | null;
  // The server refuses a payment above the outstanding unless this is true.
  advance?: true;
};

export type DistributorAccess = {
  create: boolean;
  update: boolean;
  inactivate: boolean;
  pay: boolean;
};

export function canOpenDistributors(
  role: string | null | undefined,
  permissions: string[] | undefined,
): boolean {
  return role === "owner" || (permissions ?? []).includes("distributors:read");
}

export function distributorAccess(
  role: string | null | undefined,
  permissions: string[] | undefined,
): DistributorAccess {
  const owner = role === "owner";
  const keys = permissions ?? [];
  return {
    create: owner || keys.includes("distributors:create"),
    update: owner || keys.includes("distributors:update"),
    inactivate: owner || keys.includes("distributors:delete"),
    pay: owner || keys.includes("distributors:pay"),
  };
}

/** The server's rule: a GSTIN starts with its state code, and tax between two states is IGST. */
export function otherState(one: string | null | undefined, two: string | null | undefined) {
  return Boolean(one && two && one.slice(0, 2) !== two.slice(0, 2));
}

export function isValidGstin(value: string): boolean {
  const code = value.trim().toUpperCase();
  if (!GSTIN.test(code)) return false;
  const state = Number(code.slice(0, 2));
  return (state >= 1 && state <= 38) || state === 97;
}

export function nationalPhone(value: string): string | null {
  const trimmed = value.trim();
  if (!trimmed || trimmed.length > PHONE_MAX) return null;
  let compact = trimmed.replace(/[\s()-]/g, "");
  if (compact.startsWith("+91")) compact = compact.slice(3);
  else if (compact.startsWith("91") && compact.length === 12) compact = compact.slice(2);
  else if (compact.startsWith("0") && compact.length === 11) compact = compact.slice(1);
  return MOBILE.test(compact) ? compact : null;
}

export function isValidPhone(value: string): boolean {
  return nationalPhone(value) != null;
}

export function isValidEmail(value: string): boolean {
  const trimmed = value.trim();
  return trimmed.length <= EMAIL_MAX && EMAIL.test(trimmed);
}

export type DistributorField = keyof DistributorDraft;

export function draftErrors(draft: DistributorDraft): Partial<Record<DistributorField, string>> {
  const errors: Partial<Record<DistributorField, string>> = {};
  const name = draft.name.trim();
  if (name.length > NAME_MAX) errors.name = `Shorten the name to ${NAME_MAX} characters or fewer.`;
  if (draft.phone.trim().length > PHONE_MAX) {
    errors.phone = `Shorten the phone number to ${PHONE_MAX} characters or fewer.`;
  } else if (draft.phone.trim() && !isValidPhone(draft.phone)) {
    errors.phone = "Enter a valid phone number, including the country code if you use one.";
  }
  if (draft.email.trim() && !isValidEmail(draft.email)) {
    errors.email = "Enter a valid email address, or leave it blank.";
  }
  if (draft.gstin.trim() && !isValidGstin(draft.gstin)) {
    errors.gstin = "Enter a 15-character GSTIN, or leave it blank.";
  }
  if (draft.contactPerson.trim().length > CONTACT_MAX) {
    errors.contactPerson = `Shorten the contact name to ${CONTACT_MAX} characters or fewer.`;
  }
  const licence = draft.drugLicenceNumber.trim();
  if (licence.length > LICENCE_MAX) {
    errors.drugLicenceNumber = `Shorten the drug licence to ${LICENCE_MAX} characters or fewer.`;
  } else if (licence && licence.length < LICENCE_MIN) {
    errors.drugLicenceNumber = "Enter a drug licence of at least 5 characters, or leave it blank.";
  }
  if (draft.address.trim().length > ADDRESS_MAX) {
    errors.address = `Shorten the address to ${ADDRESS_MAX} characters or fewer.`;
  }
  if (draft.city.trim().length > PLACE_MAX) {
    errors.city = `Shorten the city to ${PLACE_MAX} characters or fewer.`;
  }
  if (draft.state.trim().length > PLACE_MAX) {
    errors.state = `Shorten the state to ${PLACE_MAX} characters or fewer.`;
  }
  const opening = draft.openingBalance.trim();
  if (opening && (!/^\d+$/.test(opening) || Number(opening) > OPENING_MAX)) {
    errors.openingBalance = "Enter outstanding rupees as a whole number of 0 or more.";
  }
  return errors;
}

export function draftProblem(draft: DistributorDraft): string | null {
  if (!draft.name.trim()) return "Enter the distributor's name.";
  if (!draft.phone.trim()) return "Enter the distributor's phone number.";
  return Object.values(draftErrors(draft))[0] ?? null;
}

export function blankDraft(): DistributorDraft {
  return {
    name: "",
    contactPerson: "",
    phone: "",
    email: "",
    gstin: "",
    drugLicenceNumber: "",
    address: "",
    city: "",
    state: "",
    paymentTerms: "30 days credit",
    openingBalance: "0",
    active: true,
    showInPurchases: true,
  };
}

export function draftFromDistributor(distributor: Distributor): DistributorDraft {
  return {
    name: distributor.name,
    contactPerson: distributor.contactPerson ?? "",
    phone: distributor.phone,
    email: distributor.email ?? "",
    gstin: distributor.gstin ?? "",
    drugLicenceNumber: distributor.drugLicenceNumber ?? "",
    address: distributor.address ?? "",
    city: distributor.city ?? "",
    state: distributor.state ?? "",
    paymentTerms: distributor.paymentTerms,
    openingBalance: String(distributor.openingBalanceRupees),
    active: distributor.active,
    showInPurchases: distributor.showInPurchases,
  };
}

export function draftIsValid(draft: DistributorDraft): boolean {
  return draftProblem(draft) === null;
}

function emptyToNull(value: string): string | null {
  const trimmed = value.trim();
  return trimmed ? trimmed : null;
}

export function payload(draft: DistributorDraft): DistributorPayload {
  const opening = Number(draft.openingBalance);
  return {
    name: draft.name.trim(),
    contactPerson: emptyToNull(draft.contactPerson),
    phone: nationalPhone(draft.phone) ?? draft.phone.trim(),
    email: emptyToNull(draft.email),
    gstin: emptyToNull(draft.gstin)?.toUpperCase() ?? null,
    drugLicenceNumber: emptyToNull(draft.drugLicenceNumber)?.toUpperCase() ?? null,
    address: emptyToNull(draft.address),
    city: emptyToNull(draft.city),
    state: emptyToNull(draft.state),
    paymentTerms: draft.paymentTerms,
    openingBalanceRupees: Number.isInteger(opening) && opening >= 0 ? opening : 0,
    active: draft.active,
    showInPurchases: draft.showInPurchases,
  };
}

export function filterDistributors(rows: Distributor[], query: string): Distributor[] {
  const needle = query.trim().toLowerCase();
  if (!needle) return rows;
  return rows.filter((row) =>
    [row.name, row.gstin, row.phone, row.contactPerson, row.city, row.email]
      .filter(Boolean)
      .some((value) => value!.toLowerCase().includes(needle)),
  );
}

export function activeCount(rows: Distributor[]): number {
  return rows.filter((row) => row.active).length;
}

export function totalOutstanding(rows: Distributor[]): number {
  return rows.reduce((sum, row) => sum + row.outstandingRupees, 0);
}

export function creditCount(rows: Distributor[]): number {
  return rows.filter((row) => row.paymentTerms.toLowerCase().includes("credit")).length;
}

export function outstandingTone(amount: number): string {
  if (amount > 0) return "text-[#b4232a]";
  if (amount < 0) return "text-green";
  return "text-dark";
}

export function formatWhen(value: string): string {
  return displayDateTime(value);
}

export function modeLabel(mode: string | null): string {
  return PAYMENT_MODES.find((item) => item.value === mode)?.label ?? "";
}

export function typeLabel(type: TransactionType): string {
  if (type === "purchase") return "Purchase bill";
  if (type === "return") return "Return";
  if (type === "reversal") return "Payment reversed";
  return "Payment";
}

export type StatementRow = {
  id: string;
  when: string;
  type: string;
  reference: string;
  details: string;
  amount: string;
  balance: string;
  href?: string;
  reversible?: boolean;
};

export function statementRows(distributor: Distributor): StatementRow[] {
  const lines = distributor.transactions ?? [];
  const rows: StatementRow[] = [
    {
      id: "opening",
      when: "—",
      type: "Opening balance",
      reference: "—",
      details: "—",
      amount: inr(distributor.openingBalanceRupees),
      balance: inr(distributor.openingBalanceRupees),
    },
  ];
  for (const line of lines) {
    const increase = line.type === "purchase" || line.type === "reversal";
    const detail = [modeLabel(line.mode), line.note].filter(Boolean).join(" · ");
    rows.push({
      id: line.id,
      when: formatWhen(line.recordedAt),
      type: typeLabel(line.type),
      reference: line.reference || "—",
      details: detail || "—",
      amount: `${increase ? "+" : "−"}${inr(line.amountRupees)}`,
      balance: inr(line.runningBalanceRupees),
      href:
        (line.type === "purchase" || line.type === "return") && line.reference
          ? `/purchases?id=${encodeURIComponent(line.reference)}`
          : undefined,
      reversible:
        line.type === "payment" &&
        !lines.some((item) => item.type === "reversal" && item.reference === line.id),
    });
  }
  return rows;
}

export function ledgerTotals(distributor: Distributor) {
  const lines = distributor.transactions ?? [];
  const purchases = lines
    .filter((line) => line.type === "purchase")
    .reduce((sum, line) => sum + line.amountRupees, 0);
  const payments = lines
    .filter((line) => line.type === "payment")
    .reduce((sum, line) => sum + line.amountRupees, 0);
  const returns = lines
    .filter((line) => line.type === "return")
    .reduce((sum, line) => sum + line.amountRupees, 0);
  return { opening: distributor.openingBalanceRupees, purchases, payments, returns };
}
