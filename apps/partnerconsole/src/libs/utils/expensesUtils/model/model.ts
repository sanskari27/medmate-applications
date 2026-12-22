import { DATE_PRESETS, dateRange, type DatePreset } from "@/libs/utils/dateRange";
import { inr as formatInr } from "@/libs/utils/moneyUtils";

export const inr = formatInr;

export type PaymentMode = "cash" | "upi" | "card" | "cod";

export type ExpenseRow = {
  number: string;
  spentOn: string;
  party: string;
  category: string;
  paymentMode: PaymentMode;
  amount: string;
  gst: number;
  note: string | null;
};

export type ExpenseSummary = {
  count: number;
  total: string;
  gst: string;
};

export type ExpenseList = {
  expenses: ExpenseRow[];
  summary: ExpenseSummary;
  categories: string[];
  page: number;
  size: number;
  total: number;
};

export type ExpenseDraft = {
  spentOn: string;
  party: string;
  category: string;
  customCategory: string;
  paymentMode: PaymentMode;
  amount: string;
  gst: number;
  note: string;
};

export const PAYMENT_MODES: { value: PaymentMode; label: string }[] = [
  { value: "cash", label: "Cash" },
  { value: "upi", label: "UPI" },
  { value: "card", label: "Card" },
  { value: "cod", label: "Cash on Delivery" },
];

export const GST_RATES = [0, 5, 12, 18, 28];

export const EXPENSE_PRESETS = DATE_PRESETS;

export type ExpensePreset = DatePreset;

export function canOpenExpenses(
  role: string | null | undefined,
  permissions: string[] | undefined,
) {
  return role === "owner" || (permissions ?? []).includes("expenses:read");
}

export function canCreateExpense(
  role: string | null | undefined,
  permissions: string[] | undefined,
) {
  return role === "owner" || (permissions ?? []).includes("expenses:create");
}

export function payLabel(mode: PaymentMode) {
  return PAYMENT_MODES.find((item) => item.value === mode)?.label ?? mode;
}

/** Display-only title case for party names; keeps short acronyms (QA, GST) and digit tokens. */
export function displayPartyName(value: string) {
  const trimmed = value.trim().replace(/\s+/g, " ");
  if (!trimmed) return trimmed;
  return trimmed
    .split(" ")
    .map((word) => {
      if (/^[A-Z0-9]+$/.test(word) && (word.length <= 3 || /\d/.test(word))) return word;
      return word.charAt(0).toUpperCase() + word.slice(1).toLowerCase();
    })
    .join(" ");
}

export function kolkataDate(now: Date) {
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Kolkata",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(now);
}

export function expenseDate(iso: string) {
  const [year, month, day] = iso.split("-").map(Number);
  return new Date(Date.UTC(year, (month ?? 1) - 1, day ?? 1)).toLocaleDateString("en-IN", {
    day: "2-digit",
    month: "short",
    year: "numeric",
    timeZone: "UTC",
  });
}

export function expenseRange(preset: ExpensePreset, today: string, customFrom = "", customTo = "") {
  return dateRange(preset, today, customFrom, customTo);
}

export function expenseTax(amount: string, gst: number) {
  const paise = toPaise(amount);
  if (paise <= 0 || gst <= 0) return { taxable: fromPaise(Math.max(paise, 0)), tax: "0.00" };
  const taxable = Math.round((paise * 100) / (100 + gst));
  return { taxable: fromPaise(taxable), tax: fromPaise(paise - taxable) };
}

export function expensesFromCsv(csv: string): ExpenseRow[] {
  const lines = csv
    .replace(/^\uFEFF/, "")
    .split(/\r?\n/)
    .filter((line) => line.length > 0);
  return lines.slice(1).map((line) => {
    const cells = splitCsv(line);
    const mode = cells[4] ?? "";
    const paymentMode: PaymentMode =
      mode === "upi" || mode === "card" || mode === "cod" ? mode : "cash";
    const note = cells[8] ?? "";
    return {
      number: cells[0],
      spentOn: cells[1] ?? "",
      party: cells[2] ?? "",
      category: cells[3] ?? "",
      paymentMode,
      amount: cells[5] ?? "0.00",
      gst: Number(cells[6] ?? 0),
      note: note.length > 0 ? note : null,
    };
  });
}

function splitCsv(line: string) {
  const cells: string[] = [];
  let current = "";
  let quoted = false;
  for (let index = 0; index < line.length; index += 1) {
    const char = line[index];
    if (quoted) {
      if (char === '"' && line[index + 1] === '"') {
        current += '"';
        index += 1;
      } else if (char === '"') quoted = false;
      else current += char;
    } else if (char === '"') quoted = true;
    else if (char === ",") {
      cells.push(current);
      current = "";
    } else current += char;
  }
  cells.push(current);
  return cells;
}

export function expenseCsv(rows: ExpenseRow[]) {
  const lines = [["Expense no", "Date", "Paid to", "Category", "Mode", "Amount"].join(",")];
  let total = 0;
  for (const row of rows) {
    total += toPaise(row.amount);
    lines.push(
      [
        row.number,
        row.spentOn,
        cell(row.party),
        cell(row.category),
        payLabel(row.paymentMode),
        row.amount,
      ].join(","),
    );
  }
  lines.push(["TOTAL", "", "", "", "", fromPaise(total)].join(","));
  return lines.join("\n");
}

export function expensePdf(rows: ExpenseRow[]) {
  const lines = ["Expense no | Date | Paid to | Category | Mode | Amount"];
  let total = 0;
  for (const row of rows) {
    total += toPaise(row.amount);
    lines.push(
      [
        row.number,
        row.spentOn,
        row.party,
        row.category,
        payLabel(row.paymentMode),
        row.amount,
      ].join(" | "),
    );
  }
  lines.push(`TOTAL | | | | | ${fromPaise(total)}`);
  return pdfDocument(lines);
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

export function savedCategory(draft: ExpenseDraft) {
  const custom = draft.customCategory.trim();
  return custom || draft.category;
}

export function expenseProblem(draft: ExpenseDraft): string | null {
  if (!draft.party.trim()) return "Enter who was paid, such as the vendor or landlord.";
  if (!(toPaise(draft.amount) > 0)) return "Enter an amount greater than zero.";
  return null;
}

export function canSaveExpense(draft: ExpenseDraft) {
  return expenseProblem(draft) == null;
}

function toPaise(amount: string) {
  const negative = amount.trim().startsWith("-");
  const [whole, fraction = ""] = amount.trim().replace("-", "").split(".");
  const paise = Number(whole || "0") * 100 + Number(fraction.padEnd(2, "0").slice(0, 2));
  return negative ? -paise : paise;
}

function fromPaise(paise: number) {
  const negative = paise < 0;
  const absolute = Math.abs(paise);
  const text = `${Math.floor(absolute / 100)}.${String(absolute % 100).padStart(2, "0")}`;
  return negative ? `-${text}` : text;
}

function cell(value: string) {
  if (/[",\n]/.test(value)) return `"${value.replaceAll('"', '""')}"`;
  return value;
}

function pdfDocument(lines: string[]) {
  const pageSize = 46;
  const pages: string[][] = [];
  for (let index = 0; index < lines.length; index += pageSize) {
    pages.push(lines.slice(index, index + pageSize));
  }
  const objects: string[] = [];
  const pageIds: number[] = [];
  let next = 3;
  const fontId = 3 + pages.length * 2;
  for (const page of pages) {
    const contentId = next;
    const pageId = next + 1;
    next += 2;
    pageIds.push(pageId);
    const commands = ["BT", "/F1 10 Tf", "40 760 Td"];
    page.forEach((line, index) => {
      if (index > 0) commands.push("0 -14 Td");
      commands.push(`(${pdfText(line)}) Tj`);
    });
    commands.push("ET");
    const stream = commands.join("\n");
    objects.push(
      `${contentId} 0 obj << /Length ${stream.length} >> stream\n${stream}\nendstream endobj\n`,
    );
    objects.push(
      `${pageId} 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents ${contentId} 0 R /Resources << /Font << /F1 ${fontId} 0 R >> >> >> endobj\n`,
    );
  }
  const kids = pageIds.map((id) => `${id} 0 R`).join(" ");
  const body = [
    "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n",
    `2 0 obj << /Type /Pages /Kids [${kids}] /Count ${pages.length} >> endobj\n`,
    ...objects,
    `${fontId} 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n`,
  ];
  let offset = "%PDF-1.4\n".length;
  const xref = ["0000000000 65535 f \n"];
  const chunks = body.map((object) => {
    xref.push(`${String(offset).padStart(10, "0")} 00000 n \n`);
    offset += object.length;
    return object;
  });
  const xrefAt = offset;
  return `%PDF-1.4\n${chunks.join("")}xref\n0 ${xref.length}\n${xref.join("")}trailer << /Size ${xref.length} /Root 1 0 R >>\nstartxref\n${xrefAt}\n%%EOF`;
}

function pdfText(value: string) {
  return value.replaceAll("\\", "\\\\").replaceAll("(", "\\(").replaceAll(")", "\\)");
}
