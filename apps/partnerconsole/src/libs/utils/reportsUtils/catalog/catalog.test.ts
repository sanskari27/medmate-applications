import { describe, expect, it } from "vitest";
import {
  REPORT_CATALOG,
  REPORT_COLUMNS,
  columnReports,
  matchingReports,
  type ReportFilter,
} from "./catalog";

function ids(filter: ReportFilter | null, query = "") {
  return matchingReports(query, filter).map((report) => report.id);
}

describe("report catalog", () => {
  it("lists the pharmacy names and keeps favourites in their own column", () => {
    expect(REPORT_CATALOG.map((report) => report.name)).toEqual([
      "GSTR-1 (sales)",
      "Profit and loss report",
      "Sales summary",
      "Sales register",
      "GSTR-2 (purchase)",
      "GSTR-3B",
      "Purchase register",
      "Credit notes",
      "Debit notes",
      "Audit trail",
      "Bill wise profit",
      "Cash and bank report (all payments)",
      "Daybook",
      "Expense category report",
      "Expense transaction report",
      "Purchase summary",
      "Item report by party",
      "Item sales and purchase summary",
      "Low stock summary",
      "Rate list",
      "Stock detail report",
      "Stock summary",
      "Receivable ageing report",
      "Party report by item",
      "Party statement (ledger)",
      "Party wise outstanding",
      "Supplier outstanding",
      "Sales summary - category wise",
      "Cash book",
      "GST liability worksheet",
      "GSTR-1 pack",
      "Expiry stock",
      "Stock ledger",
      "Dead and slow stock",
      "Supplier ageing",
      "Credit sales register",
      "Till collections",
      "Trading P&L",
      "Discount analysis",
      "Hospital vs retail",
      "Purchase HSN summary",
      "Hourly sales",
      "Doctor and Rx sales",
      "Prescription register",
    ]);
    expect(REPORT_COLUMNS).toEqual(["favourite", "gst", "transaction", "item", "party"]);
    const favourite = columnReports(REPORT_CATALOG, "favourite").map((report) => report.name);
    expect(favourite).toEqual([
      "GSTR-1 (sales)",
      "Profit and loss report",
      "Sales summary",
      "Sales register",
    ]);
    expect(columnReports(REPORT_CATALOG, "gst").map((report) => report.id)).not.toContain("gstr1");
  });

  it("filters by party, category, payment, item, invoice, summary, and CA pack", () => {
    expect(ids("Party")).toEqual([
      "receivable-ageing",
      "party-by-item",
      "party-ledger",
      "party-outstanding",
      "payable-outstanding",
      "sales-category-wise",
      "supplier-ageing",
      "credit-sales",
    ]);
    expect(ids("Category")).toEqual([
      "expense-category",
      "item-by-party",
      "item-sales-purchase",
      "low-stock",
      "rate-list",
      "stock-detail",
      "stock-summary",
      "sales-category-wise",
      "expiry",
      "stock-ledger",
      "dead-stock",
    ]);
    expect(ids("Payment Collection")).toEqual([
      "cash-bank",
      "receivable-ageing",
      "party-ledger",
      "party-outstanding",
      "payable-outstanding",
      "cash-book",
      "supplier-ageing",
      "credit-sales",
      "till",
    ]);
    expect(ids("Item")).toEqual([
      "item-by-party",
      "item-sales-purchase",
      "low-stock",
      "rate-list",
      "stock-detail",
      "stock-summary",
      "expiry",
      "stock-ledger",
      "dead-stock",
    ]);
    expect(ids("Invoice Details")).toEqual([
      "gstr1",
      "sales-summary",
      "sales-register",
      "purchase-register",
      "credit-notes",
      "debit-notes",
      "audit-trail",
      "bill-wise-profit",
      "purchase-summary",
    ]);
    expect(ids("Summary")).toEqual([
      "gstr1",
      "pnl",
      "sales-summary",
      "sales-register",
      "purchase-summary",
      "item-sales-purchase",
      "low-stock",
      "stock-summary",
      "sales-category-wise",
      "purchase-hsn",
    ]);
    expect(ids("CA pack")).toEqual([
      "gstr1",
      "sales-register",
      "gstr2",
      "gstr3b",
      "purchase-register",
      "credit-notes",
      "debit-notes",
      "gst-liability",
      "gstr1-pack",
      "purchase-hsn",
    ]);
    expect(ids(null, "slab-wise")).toEqual(["gstr1", "gstr2"]);
  });
});
