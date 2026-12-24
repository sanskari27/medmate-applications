import { inr as formatInr } from "@/libs/utils/moneyUtils";

export const inr = formatInr;

export type DashboardRange = "today" | "month" | "7d" | "30d" | "12m" | "custom";

export type DashboardQuery = {
  range: DashboardRange;
  from?: string;
  to?: string;
};

export const DASHBOARD_PRESETS: { key: DashboardRange; label: string }[] = [
  { key: "today", label: "Today" },
  { key: "month", label: "This Month" },
  { key: "7d", label: "Last 7 Days" },
  { key: "30d", label: "Last 30 Days" },
  { key: "12m", label: "Last 12 Months" },
  { key: "custom", label: "Custom" },
];

export function shiftDay(day: string, delta: number) {
  const [year, month, date] = day.split("-").map(Number);
  return new Date(Date.UTC(year, month - 1, date + delta)).toISOString().slice(0, 10);
}

export function dashboardWindow(preset: DashboardRange, today: string) {
  if (preset === "today") return { from: today, to: today };
  if (preset === "month") {
    const [year, month] = today.split("-").map(Number);
    const from = new Date(Date.UTC(year, month - 1, 1)).toISOString().slice(0, 10);
    const to = new Date(Date.UTC(year, month, 0)).toISOString().slice(0, 10);
    return { from, to };
  }
  if (preset === "30d") return { from: shiftDay(today, -29), to: today };
  if (preset === "12m") {
    const [year, month] = today.split("-").map(Number);
    const from = new Date(Date.UTC(year, month - 12, 1)).toISOString().slice(0, 10);
    const to = new Date(Date.UTC(year, month, 0)).toISOString().slice(0, 10);
    return { from, to };
  }
  return { from: shiftDay(today, -6), to: today };
}

export type DashboardSales = {
  taxable: string;
  cgst: string;
  sgst: string;
  tax: string;
  inclusive: string;
  /** Null for staff who cannot read the reports. */
  cogs: string | null;
  qty: number;
};

export type DashboardPurchases = {
  taxable: string;
  cgst: string;
  sgst: string;
  tax: string;
  total: string;
  qty: number;
};

export type DashboardPeriod = {
  sales: DashboardSales;
  purchases: DashboardPurchases;
  expenses: string;
};

export type DashboardProfit = {
  gross: string;
  net: string;
  margin: string;
};

export type DashboardCollected = {
  cash: string;
  upi: string;
  card: string;
  other: string;
  udhaar: string;
};

export type DashboardExpenseLine = {
  category: string;
  amount: string;
};

export type DashboardBucket = {
  label: string;
  cash: string;
  udhaar: string;
  cashBills: number;
  udhaarBills: number;
  sales: string;
  purchases: string;
};

export type DashboardBill = {
  number: string;
  patient: string;
  tender: string;
  payable: string;
};

export type DashboardSeller = {
  name: string;
  qty: number;
  amount: string;
};

export type DashboardSnapshot = {
  worksheet: boolean;
  disclaimer: string;
  range: string;
  from: string;
  to: string;
  today: DashboardPeriod & {
    netSales?: string;
    counterSales?: string;
    onlineSales?: string;
    cash?: string;
    udhaar?: string;
    averageBill?: string;
    returns?: string;
  };
  window: DashboardPeriod & {
    buckets?: DashboardBucket[];
    returns?: string;
    profit?: DashboardProfit | null;
    collected: DashboardCollected;
    expenseLines?: DashboardExpenseLine[];
  };
  month?: { netSales: string; purchases: string; expenses: string };
  dues: { patients: string; hospitals: string; distributors: number };
  stock: { low: number; out: number; expiring: number; expired: number };
  recent?: DashboardBill[];
  topSellers?: DashboardSeller[];
};

export function moneyNumber(amount: string | null) {
  const parsed = Number(amount);
  return Number.isFinite(parsed) ? parsed : 0;
}

function dayNumber(day: string) {
  return Date.parse(`${day}T00:00:00Z`) / 86_400_000;
}

/** Drops the empty days or months after today, so "This Month" ends at today. */
export function elapsedBuckets(
  buckets: DashboardBucket[],
  from: string,
  to: string,
  today: string,
): DashboardBucket[] {
  const daily = buckets.length === dayNumber(to) - dayNumber(from) + 1;
  const [fromYear, fromMonth] = from.split("-").map(Number);
  const [year, month] = today.split("-").map(Number);
  const elapsed = daily
    ? dayNumber(today) - dayNumber(from) + 1
    : (year - fromYear) * 12 + month - fromMonth + 1;
  // A bucket after today that holds money stays, so the chart still adds up to the totals.
  return buckets.filter(
    (_, index) =>
      index < elapsed ||
      buckets
        .slice(index)
        .some((later) => moneyNumber(later.sales) !== 0 || moneyNumber(later.purchases) !== 0),
  );
}

/** Axis labels only: ₹950, ₹12.5K, ₹1.4L, ₹2Cr. */
export function inrShort(amount: number) {
  const size = Math.abs(amount);
  const [unit, suffix] =
    size >= 1e7 ? [1e7, "Cr"] : size >= 1e5 ? [1e5, "L"] : size >= 1e3 ? [1e3, "K"] : [1, ""];
  return `${amount < 0 ? "-" : ""}₹${Number((size / unit).toFixed(1))}${suffix}`;
}

/** Round axis values that cover the range from min to max, lowest first. */
export function moneyTicks(min: number, max: number) {
  const rough = Math.max((max - min) / 4, 1);
  const power = 10 ** Math.floor(Math.log10(rough));
  const step = power * (rough <= power ? 1 : rough <= 2 * power ? 2 : rough <= 5 * power ? 5 : 10);
  const first = Math.floor(min / step);
  const last = Math.ceil(max / step);
  return Array.from({ length: last - first + 1 }, (_, index) => (first + index) * step);
}

export function payLabel(mode: string) {
  if (mode === "cash") return "Cash";
  if (mode === "credit") return "Credit";
  if (mode === "udhaar") return "Udhaar";
  return mode;
}

export function greeting(now: Date, name: string) {
  const hour = Number(
    new Intl.DateTimeFormat("en-GB", {
      timeZone: "Asia/Kolkata",
      hour: "2-digit",
      hourCycle: "h23",
    }).format(now),
  );
  const hello = hour < 12 ? "Good morning" : hour < 17 ? "Good afternoon" : "Good evening";
  const who = name.trim() || "there";
  return `${hello}, ${who}`;
}

export function gross(sales: DashboardSales) {
  return moneyNumber(sales.taxable) - moneyNumber(sales.cogs);
}

export function margin(sales: DashboardSales) {
  const taxable = moneyNumber(sales.taxable);
  if (taxable <= 0) return 0;
  return (gross(sales) / taxable) * 100;
}

export function percent(amount: string | number) {
  const value = typeof amount === "number" ? amount : moneyNumber(amount);
  return `${value.toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}%`;
}

export function kolkataDate(now: Date) {
  return new Intl.DateTimeFormat("en-IN", {
    timeZone: "Asia/Kolkata",
    weekday: "long",
    day: "numeric",
    month: "long",
  }).format(now);
}
