export type DashboardRange = "7d" | "30d" | "12m";

export type DashboardSales = {
  taxable: string;
  cgst: string;
  sgst: string;
  tax: string;
  inclusive: string;
  cogs: string;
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
  range: DashboardRange;
  from: string;
  to: string;
  today: DashboardPeriod & {
    netSales?: string;
    cash?: string;
    udhaar?: string;
    averageBill?: string;
    returns?: string;
  };
  window: DashboardPeriod & { buckets?: DashboardBucket[] };
  month?: { netSales: string; purchases: string; expenses: string };
  dues: { patients: string; distributors: number };
  stock: { low: number; out: number; expiring: number; expired: number };
  recent?: DashboardBill[];
  topSellers?: DashboardSeller[];
};

export function moneyNumber(amount: string) {
  const parsed = Number(amount);
  return Number.isFinite(parsed) ? parsed : 0;
}

export function inr(amount: string | number) {
  const text = typeof amount === "number" ? amount.toFixed(2) : amount;
  const negative = text.startsWith("-");
  const body = Math.abs(moneyNumber(text)).toLocaleString("en-IN", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  });
  return negative ? `-₹${body}` : `₹${body}`;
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

export function kolkataDate(now: Date) {
  return new Intl.DateTimeFormat("en-IN", {
    timeZone: "Asia/Kolkata",
    weekday: "long",
    day: "numeric",
    month: "long",
  }).format(now);
}
