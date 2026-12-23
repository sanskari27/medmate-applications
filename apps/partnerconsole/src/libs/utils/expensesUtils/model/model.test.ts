import { describe, expect, it } from "vitest";
import {
  canCreateExpense,
  canOpenExpenses,
  canSaveExpense,
  displayPartyName,
  expenseCsv,
  expensePdf,
  expenseProblem,
  expensesFromCsv,
  expenseRange,
  expenseTax,
  type ExpenseDraft,
  type ExpenseRow,
} from "./model";

const row: ExpenseRow = {
  number: "EXP-1001",
  spentOn: "2026-01-15",
  party: "Landlord",
  category: "Rent Expense",
  paymentMode: "cash",
  amount: "118.00",
  gst: 18,
  note: null,
};

describe("expense access", () => {
  it("lets the owner and a reader open the page", () => {
    expect(canOpenExpenses("owner", [])).toBe(true);
    expect(canOpenExpenses("staff", ["expenses:read"])).toBe(true);
    expect(canOpenExpenses("staff", ["expenses:create"])).toBe(false);
  });

  it("lets the owner and a creator open the dialog", () => {
    expect(canCreateExpense("owner", [])).toBe(true);
    expect(canCreateExpense("staff", ["expenses:create"])).toBe(true);
    expect(canCreateExpense("staff", ["expenses:read"])).toBe(false);
  });
});

describe("expense range", () => {
  it("uses the last 365 Asia/Kolkata dates by default", () => {
    const range = expenseRange("last-365", "2026-11-13");
    expect(range.label).toBe("Last 365 Days");
    expect(range.to).toBe("2026-11-13");
    expect(range.from).toBe("2025-11-14");
  });

  it("starts the week on Monday and the fiscal year on 1 April", () => {
    expect(expenseRange("this-week", "2026-11-13")).toEqual({
      from: "2026-11-09",
      to: "2026-11-15",
      label: "This Week",
    });
    expect(expenseRange("this-fy", "2026-11-13")).toEqual({
      from: "2026-04-01",
      to: "2027-03-31",
      label: "Current Fiscal Year",
    });
    expect(expenseRange("this-quarter", "2026-11-13").from).toBe("2026-10-01");
  });
});

describe("expense register", () => {
  it("splits inclusive GST and totals the download", () => {
    expect(expenseTax("118.00", 18)).toEqual({ taxable: "100.00", tax: "18.00" });
    expect(expenseCsv([row])).toContain("TOTAL,,,,,118.00");
    expect(expensePdf([row]).startsWith("%PDF-1.4")).toBe(true);
    expect(
      expensesFromCsv(
        'number,spentOn,party,category,paymentMode,amount,gst,gstAmount,note\nEXP-1,2026-01-01,"A, B",Rent,upi,10.00,18,1.53,"say ""hi"""\n',
      ),
    ).toEqual([
      {
        number: "EXP-1",
        spentOn: "2026-01-01",
        party: "A, B",
        category: "Rent",
        paymentMode: "upi",
        amount: "10.00",
        gst: 18,
        note: 'say "hi"',
        voidReason: null,
      },
    ]);
    expect(expensesFromCsv("\uFEFFh\nonly").map((row) => row.paymentMode)).toEqual(["cash"]);
    expect(
      expensesFromCsv("h\n1,2026-01-01,P,C,card,1.00,0,,\n2,2026-01-02,Q,C,cod,2.00,0,,").length,
    ).toBe(2);
    expect(expensePdf([row])).toContain("TOTAL");
    const [voided] = expensesFromCsv("h\n1,2026-01-01,P,C,card,1.00,0,0.00,,Typed twice");
    expect(voided!.voidReason).toBe("Typed twice");
    const pdf = expensePdf([row, voided!]);
    expect(pdf).toContain("1.00 \\(voided\\)");
    expect(pdf).toContain("| 118.00");
    expect(pdf).not.toContain("| 119.00");
  });
});

describe("expenseProblem", () => {
  it("names party then amount", () => {
    const draft: ExpenseDraft = {
      spentOn: "2026-01-15",
      party: "",
      category: "Rent Expense",
      customCategory: "",
      paymentMode: "cash",
      amount: "",
      gst: 0,
      note: "",
    };
    expect(expenseProblem(draft)).toBe("Enter who was paid, such as the vendor or landlord.");
    expect(canSaveExpense(draft)).toBe(false);
    expect(expenseProblem({ ...draft, party: "Landlord" })).toBe(
      "Enter an amount greater than zero.",
    );
    expect(canSaveExpense({ ...draft, party: "Landlord", amount: "10" })).toBe(true);
  });
});

describe("displayPartyName", () => {
  it("title-cases mixed casing and keeps short acronyms", () => {
    expect(displayPartyName("owner")).toBe("Owner");
    expect(displayPartyName("QA TEST")).toBe("QA Test");
    expect(displayPartyName("BESCOM")).toBe("Bescom");
    expect(displayPartyName("city printers")).toBe("City Printers");
  });
});
