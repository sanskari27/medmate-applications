export type ReportCat = "favourite" | "gst" | "transaction" | "item" | "party";

export type ReportAudience = "CA" | "Accounts" | "Investigation" | "Operations";

export type ReportMeta = {
  id: string;
  name: string;
  cat: ReportCat;
  fav?: boolean;
  desc: string;
  audience: ReportAudience;
};

export const REPORT_CATALOG: ReportMeta[] = [
  {
    id: "gstr1",
    name: "GSTR-1 (sales)",
    cat: "favourite",
    fav: true,
    desc: "Outward supplies by HSN, slab-wise",
    audience: "CA",
  },
  {
    id: "pnl",
    name: "Profit and loss report",
    cat: "favourite",
    fav: true,
    desc: "Income, COGS & gross profit",
    audience: "Accounts",
  },
  {
    id: "sales-summary",
    name: "Sales summary",
    cat: "favourite",
    fav: true,
    desc: "Cash, UPI, card, credit, and online sales",
    audience: "Accounts",
  },
  {
    id: "sales-register",
    name: "Sales register",
    cat: "favourite",
    fav: true,
    desc: "Invoice-wise outward supplies for the CA",
    audience: "CA",
  },
  {
    id: "gstr2",
    name: "GSTR-2 (purchase)",
    cat: "gst",
    desc: "Inward supplies, slab-wise",
    audience: "CA",
  },
  { id: "gstr3b", name: "GSTR-3B", cat: "gst", desc: "Output vs input — net GST", audience: "CA" },
  {
    id: "purchase-register",
    name: "Purchase register",
    cat: "gst",
    desc: "Invoice-wise inward supplies with supplier GSTIN",
    audience: "CA",
  },
  {
    id: "credit-notes",
    name: "Credit notes",
    cat: "gst",
    desc: "Sale returns with original invoice",
    audience: "CA",
  },
  {
    id: "debit-notes",
    name: "Debit notes",
    cat: "gst",
    desc: "Purchase returns with original GRN",
    audience: "CA",
  },
  {
    id: "audit-trail",
    name: "Audit trail",
    cat: "transaction",
    desc: "Every document, time-stamped",
    audience: "Investigation",
  },
  {
    id: "bill-wise-profit",
    name: "Bill wise profit",
    cat: "transaction",
    desc: "Profit & margin per invoice",
    audience: "Accounts",
  },
  {
    id: "cash-bank",
    name: "Cash and bank report (all payments)",
    cat: "transaction",
    desc: "Collections, refunds, expenses, and supplier payments",
    audience: "Accounts",
  },
  {
    id: "daybook",
    name: "Daybook",
    cat: "transaction",
    desc: "Daily sales, returns, purchases, expenses, and cash movement",
    audience: "Accounts",
  },
  {
    id: "expense-category",
    name: "Expense category report",
    cat: "transaction",
    desc: "Expenses grouped by head",
    audience: "Accounts",
  },
  {
    id: "expense-transaction",
    name: "Expense transaction report",
    cat: "transaction",
    desc: "Every expense entry",
    audience: "Accounts",
  },
  {
    id: "purchase-summary",
    name: "Purchase summary",
    cat: "transaction",
    desc: "GRN-wise inward purchases",
    audience: "Accounts",
  },
  {
    id: "item-by-party",
    name: "Item report by party",
    cat: "item",
    desc: "Who bought each item",
    audience: "Operations",
  },
  {
    id: "item-sales-purchase",
    name: "Item sales and purchase summary",
    cat: "item",
    desc: "Sold vs purchased per item",
    audience: "Operations",
  },
  {
    id: "low-stock",
    name: "Low stock summary",
    cat: "item",
    desc: "Items at/under reorder level",
    audience: "Operations",
  },
  {
    id: "rate-list",
    name: "Rate list",
    cat: "item",
    desc: "MRP & sale price per item",
    audience: "Operations",
  },
  {
    id: "stock-detail",
    name: "Stock detail report",
    cat: "item",
    desc: "Batch-wise stock & expiry",
    audience: "Accounts",
  },
  {
    id: "stock-summary",
    name: "Stock summary",
    cat: "item",
    desc: "Stock & value per item",
    audience: "Accounts",
  },
  {
    id: "receivable-ageing",
    name: "Receivable ageing report",
    cat: "party",
    desc: "Outstanding by age bucket",
    audience: "Accounts",
  },
  {
    id: "party-by-item",
    name: "Party report by item",
    cat: "party",
    desc: "What each party bought",
    audience: "Operations",
  },
  {
    id: "party-ledger",
    name: "Party statement (ledger)",
    cat: "party",
    desc: "Billed, paid & outstanding",
    audience: "Accounts",
  },
  {
    id: "party-outstanding",
    name: "Party wise outstanding",
    cat: "party",
    desc: "Dues per party",
    audience: "Accounts",
  },
  {
    id: "payable-outstanding",
    name: "Supplier outstanding",
    cat: "party",
    desc: "Amount owed to each distributor",
    audience: "Accounts",
  },
  {
    id: "sales-category-wise",
    name: "Sales summary - category wise",
    cat: "party",
    desc: "Sales grouped by category",
    audience: "Operations",
  },
  {
    id: "cash-book",
    name: "Cash book",
    cat: "transaction",
    desc: "Collections, refunds, expenses, and supplier payments",
    audience: "Accounts",
  },
  {
    id: "gst-liability",
    name: "GST liability worksheet",
    cat: "gst",
    desc: "Output GST, ITC, notes, and net",
    audience: "CA",
  },
  {
    id: "gstr1-pack",
    name: "GSTR-1 pack",
    cat: "gst",
    desc: "HSN, B2CS, and credit notes",
    audience: "CA",
  },
  {
    id: "expiry",
    name: "Expiry stock",
    cat: "item",
    desc: "Batch qty, cost, and days to expiry",
    audience: "Operations",
  },
  {
    id: "stock-ledger",
    name: "Stock ledger",
    cat: "item",
    desc: "Inventory movements by document",
    audience: "Operations",
  },
  {
    id: "dead-stock",
    name: "Dead and slow stock",
    cat: "item",
    desc: "On-hand with no sale in 90 or 180 days",
    audience: "Operations",
  },
  {
    id: "supplier-ageing",
    name: "Supplier ageing",
    cat: "party",
    desc: "GRN outstanding by age bucket",
    audience: "Accounts",
  },
  {
    id: "credit-sales",
    name: "Credit sales register",
    cat: "party",
    desc: "Unpaid and partial bills",
    audience: "Accounts",
  },
  {
    id: "till",
    name: "Till collections",
    cat: "transaction",
    desc: "Sale paid by day and tender",
    audience: "Accounts",
  },
  {
    id: "trading-pnl",
    name: "Trading P&L",
    cat: "transaction",
    desc: "Opening stock, purchases, closing stock, and profit",
    audience: "Accounts",
  },
  {
    id: "discount-analysis",
    name: "Discount analysis",
    cat: "transaction",
    desc: "Line discounts, offers, and bill extra discount",
    audience: "Accounts",
  },
  {
    id: "hospital-split",
    name: "Hospital vs retail",
    cat: "transaction",
    desc: "Sales, profit, and dues by channel",
    audience: "Accounts",
  },
  {
    id: "purchase-hsn",
    name: "Purchase HSN summary",
    cat: "gst",
    desc: "Inward supplies by HSN",
    audience: "CA",
  },
  {
    id: "hourly-sales",
    name: "Hourly sales",
    cat: "transaction",
    desc: "Bills by hour of sale",
    audience: "Operations",
  },
  {
    id: "doctor-sales",
    name: "Doctor and Rx sales",
    cat: "transaction",
    desc: "Sales grouped by prescribed by",
    audience: "Operations",
  },
  {
    id: "prescription-register",
    name: "Prescription register",
    cat: "transaction",
    desc: "Each prescription medicine sold, with patient, doctor and batch",
    audience: "Operations",
  },
];

export const REPORT_COLUMNS: ReportCat[] = ["favourite", "gst", "transaction", "item", "party"];

export const COLUMN_LABEL: Record<ReportCat, string> = {
  favourite: "Favourite",
  gst: "GST",
  transaction: "Transaction",
  item: "Item",
  party: "Party",
};

export const REPORT_FILTERS = [
  "Party",
  "Category",
  "Payment Collection",
  "Item",
  "Invoice Details",
  "Summary",
  "CA pack",
] as const;

export type ReportFilter = (typeof REPORT_FILTERS)[number];

const PAYMENT_IDS = new Set([
  "cash-bank",
  "receivable-ageing",
  "party-outstanding",
  "party-ledger",
  "payable-outstanding",
  "cash-book",
  "supplier-ageing",
  "credit-sales",
  "till",
]);

const INVOICE_IDS = new Set([
  "audit-trail",
  "bill-wise-profit",
  "gstr1",
  "sales-summary",
  "purchase-summary",
  "sales-register",
  "purchase-register",
  "credit-notes",
  "debit-notes",
]);

export function matchesFilter(report: ReportMeta, filter: ReportFilter | null) {
  if (!filter) return true;
  if (filter === "Party") return report.cat === "party";
  if (filter === "Category") return /categor/i.test(report.name) || report.cat === "item";
  if (filter === "Payment Collection") return PAYMENT_IDS.has(report.id);
  if (filter === "Item") return report.cat === "item";
  if (filter === "Invoice Details") return INVOICE_IDS.has(report.id);
  if (filter === "CA pack") return report.audience === "CA";
  return /summary/i.test(report.name) || report.fav === true;
}

export function matchingReports(query: string, filter: ReportFilter | null) {
  const needle = query.trim().toLowerCase();
  return REPORT_CATALOG.filter((report) => {
    const text =
      !needle ||
      report.name.toLowerCase().includes(needle) ||
      report.desc.toLowerCase().includes(needle) ||
      report.audience.toLowerCase().includes(needle);
    return text && matchesFilter(report, filter);
  });
}

export function columnReports(reports: ReportMeta[], cat: ReportCat) {
  if (cat === "favourite") return reports.filter((report) => report.fav);
  return reports.filter((report) => report.cat === cat && !report.fav);
}
