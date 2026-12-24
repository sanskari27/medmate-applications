import { inr as formatInr } from "@/libs/utils/moneyUtils";

export const inr = formatInr;

export function canOpenReports(role: string | null | undefined, permissions: string[] | undefined) {
  return role === "owner" || (permissions ?? []).includes("reports:read");
}

export function canExportReports(
  role: string | null | undefined,
  permissions: string[] | undefined,
) {
  return role === "owner" || (permissions ?? []).includes("reports:export");
}

export const SNAPSHOT_REPORTS = new Set([
  "low-stock",
  "rate-list",
  "stock-detail",
  "stock-summary",
  "receivable-ageing",
  "party-outstanding",
  "payable-outstanding",
  "expiry",
  "dead-stock",
  "supplier-ageing",
  "credit-sales",
]);

export type ReportPreset =
  "today" | "month" | "year" | "prev-year" | "fy" | "prev-fy" | "custom" | "all";

export const REPORT_PRESETS: { key: ReportPreset; label: string }[] = [
  { key: "today", label: "Today" },
  { key: "month", label: "This month" },
  { key: "year", label: "This year" },
  { key: "prev-year", label: "Previous year" },
  { key: "fy", label: "This FY" },
  { key: "prev-fy", label: "Previous FY" },
  { key: "custom", label: "Custom" },
  { key: "all", label: "All" },
];

export type PayoutPage = {
  payouts: {
    id: string;
    orderId: string;
    deliveredAt: string;
    /** The sale before the discount of the shop, as in the statement. */
    goods: string;
    discount: string;
    returned: string;
    commission: string;
    net: string;
    status: "due" | "paid";
    paidAt: string | null;
    reference: string | null;
    correction: string;
    later: string;
    medmateDiscount: string;
    state: "waiting" | "held" | "due" | "in_payment" | "paid";
    payableFrom: string;
  }[];
  due: string;
  page: number;
  size: number;
  total: number;
  waitDays: number;
  bank: {
    state: "missing" | "waiting" | "ready";
    account: { number: string } | null;
    changing: boolean;
  };
  onHold: boolean;
};

export type PayoutStatement = {
  pharmacy: string;
  from: string;
  to: string;
  opening: string;
  closing: string;
  movements: {
    id: string;
    at: string;
    kind: "order" | "return" | "manual" | "payment" | "payment_failed";
    orderId: string | null;
    parts: {
      goods: string;
      discount: string;
      returned: string;
      commission: string;
      correction: string;
      amount: string;
    };
    balance: string;
    reference: string | null;
    paidOn: string | null;
  }[];
  taxes: { name: string; amount: string | null }[];
};

/** An amount that MedMate takes off, with the sign that it has in the sum. */
export function takenOff(value: string): string {
  if (Number(value) === 0) return value;
  return value.startsWith("-") ? value.slice(1) : `-${value}`;
}

export type ReportCell = string | number;

export type ReportColumn = {
  key: string;
  label: string;
  money: boolean;
  num: boolean;
};

export type ReportFirm = {
  name: string | null;
  gstin: string | null;
  pan: string | null;
  address: string | null;
  drugLicenceNo: string | null;
};

export type ReportKpi = {
  label: string;
  value: string;
  money: boolean;
};

export type ReportBody = {
  id: string;
  name: string;
  description: string;
  from: string;
  to: string;
  label: string;
  columns: ReportColumn[];
  rows: ReportCell[][];
  totals: ReportCell[] | null;
  note: string | null;
  disclaimer?: string | null;
  firm?: ReportFirm | null;
  generatedAt?: string | null;
  kpis?: ReportKpi[] | null;
};

type ReportRecord = Record<string, unknown>;

export function normalizeReport<
  T extends { columns: ReportColumn[]; rows: unknown[]; totals?: unknown },
>(body: T): T {
  const rows = body.rows.map((row) => reportLine(body.columns, row));
  if (body.totals == null) return { ...body, rows };
  return { ...body, rows, totals: reportLine(body.columns, body.totals) };
}

function reportLine(columns: ReportColumn[], row: unknown): ReportCell[] {
  if (Array.isArray(row)) return row as ReportCell[];
  const record = row as ReportRecord;
  return columns.map((column) => reportValue(record[column.key]));
}

function reportValue(value: unknown): ReportCell {
  if (typeof value === "number") return value;
  if (typeof value === "string") return value;
  return "";
}

export function kolkataDate(now: Date) {
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Kolkata",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(now);
}

export function reportRange(
  preset: ReportPreset,
  today: string,
  customFrom = "",
  customTo = "",
): { from: string; to: string } | null {
  const [year, month] = today.split("-").map(Number);
  if (!year || !month) return null;
  if (preset === "today") return { from: today, to: today };
  if (preset === "month") {
    return { from: iso(year, month, 1), to: iso(year, month, lastDay(year, month)) };
  }
  if (preset === "year") return { from: iso(year, 1, 1), to: iso(year, 12, 31) };
  if (preset === "prev-year") return { from: iso(year - 1, 1, 1), to: iso(year - 1, 12, 31) };
  if (preset === "fy") {
    const startYear = month >= 4 ? year : year - 1;
    return { from: iso(startYear, 4, 1), to: iso(startYear + 1, 3, 31) };
  }
  if (preset === "prev-fy") {
    const startYear = (month >= 4 ? year : year - 1) - 1;
    return { from: iso(startYear, 4, 1), to: iso(startYear + 1, 3, 31) };
  }
  if (preset === "all") return { from: "2000-01-01", to: today };
  if (!customFrom || !customTo) return null;
  return { from: customFrom, to: customTo };
}

export function reportCell(value: ReportCell, money: boolean) {
  if (typeof value === "number") return value.toLocaleString("en-IN");
  if (money && value !== "") return inr(value);
  return value;
}

export function downloadFile(filename: string, contents: string, type: string) {
  const blob = new Blob([contents], { type });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  link.click();
  URL.revokeObjectURL(url);
}

function iso(year: number, month: number, day: number) {
  return `${year}-${String(month).padStart(2, "0")}-${String(day).padStart(2, "0")}`;
}

function lastDay(year: number, month: number) {
  return new Date(Date.UTC(year, month, 0)).getUTCDate();
}
