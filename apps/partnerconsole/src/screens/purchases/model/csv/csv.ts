import type { DraftLine } from "@/libs/utils/purchasesUtils/model";

export const SAMPLE_CSV = `product_id,batch_no,expiry,qty,free,rate,mrp,gst,loose,units_per_pack
DR100,BATCH1,2027-06,10,1,12.50,18.00,12,false,
`;

const COLUMNS = ["product_id", "batch_no", "expiry", "qty", "free", "rate", "mrp", "gst"] as const;
type Column = (typeof COLUMNS)[number] | "loose" | "units_per_pack";
const GST = new Set(["0", "5", "12", "18"]);

const COLUMN_ALIASES: Record<string, Column> = {
  productid: "product_id",
  medicineid: "product_id",
  itemid: "product_id",
  batchno: "batch_no",
  batchnumber: "batch_no",
  batch: "batch_no",
  lot: "batch_no",
  lotno: "batch_no",
  expiry: "expiry",
  expirydate: "expiry",
  exp: "expiry",
  expdate: "expiry",
  qty: "qty",
  quantity: "qty",
  billedqty: "qty",
  free: "free",
  freeqty: "free",
  freequantity: "free",
  freegoods: "free",
  rate: "rate",
  purchaserate: "rate",
  ptr: "rate",
  mrp: "mrp",
  maxretailprice: "mrp",
  gst: "gst",
  gstpercent: "gst",
  gstrate: "gst",
  loose: "loose",
  sellloose: "loose",
  unitsperpack: "units_per_pack",
  tabletsperstrip: "units_per_pack",
};

export type CsvLine = {
  line: number;
  productId: string;
  batchNo: string;
  expiry: string;
  qty: number;
  freeQty: number;
  rate: string;
  mrp: string;
  gst: string;
  sellLoose: boolean;
  unitsPerPack: string;
};

export type CsvIssue = { line: number; message: string };

export function parsePurchaseCsv(text: string): { lines: CsvLine[]; issues: CsvIssue[] } {
  const rows = text.replace(/^\uFEFF/, "").split(/\r?\n/);
  const headerIndex = rows.findIndex((row) => row.trim().length > 0);
  if (headerIndex < 0)
    return {
      lines: [],
      issues: [
        {
          line: 1,
          message: "Use the sample CSV headers so each column can be read.",
        },
      ],
    };
  const columns = columnIndex(split(rows[headerIndex]).map(normalize));
  const missing = COLUMNS.filter((column) => columns[column] < 0);
  if (missing.length > 0) {
    return {
      lines: [],
      issues: [
        {
          line: headerIndex + 1,
          message: "Use the sample CSV headers so each column can be read.",
        },
      ],
    };
  }
  const lines: CsvLine[] = [];
  const issues: CsvIssue[] = [];
  for (let index = headerIndex + 1; index < rows.length; index += 1) {
    if (!rows[index].trim()) continue;
    const cells = split(rows[index]);
    const value = (name: Column) => cells[columns[name]]?.trim() ?? "";
    const line = index + 1;
    const problem = problemFor(value, columns);
    if (problem) {
      issues.push({ line, message: problem });
      continue;
    }
    lines.push({
      line,
      productId: value("product_id"),
      batchNo: value("batch_no"),
      expiry: value("expiry"),
      qty: Number(value("qty")),
      freeQty: Number(value("free")),
      rate: value("rate"),
      mrp: value("mrp"),
      gst: value("gst"),
      sellLoose: columns.loose >= 0 && looseOn(value("loose")),
      unitsPerPack: columns.units_per_pack >= 0 ? value("units_per_pack") : "",
    });
  }
  return { lines, issues };
}

export function draftFromCsv(line: CsvLine, name: string): DraftLine {
  return {
    key: `csv-${line.line}-${line.productId}`,
    productId: line.productId,
    name,
    batchNo: line.batchNo,
    expiry: line.expiry,
    qty: String(line.qty),
    freeQty: String(line.freeQty),
    rate: line.rate,
    mrp: line.mrp,
    gst: line.gst,
    sellLoose: line.sellLoose,
    unitsPerPack: line.sellLoose ? line.unitsPerPack : "",
  };
}

export function downloadSample() {
  const blob = new Blob([SAMPLE_CSV], { type: "text/csv" });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = "purchase-sample.csv";
  link.click();
  URL.revokeObjectURL(url);
}

function problemFor(
  value: (name: Column) => string,
  columns: Record<Column, number>,
): string | null {
  if (!value("product_id")) return "Enter a product ID for this row.";
  if (!value("batch_no") || value("batch_no").length > 40) {
    return "Enter a batch number of 40 characters or fewer.";
  }
  if (!/^\d{4}-(0[1-9]|1[0-2])$/.test(value("expiry"))) {
    return "Enter expiry as YYYY-MM, such as 2027-06.";
  }
  if (!whole(value("qty")) || !whole(value("free"))) {
    return "Enter qty and free as whole numbers.";
  }
  if (Number(value("qty")) + Number(value("free")) <= 0) {
    return "Enter at least one billed or free unit.";
  }
  if (!money(value("rate"))) return "Enter a valid purchase rate in rupees.";
  if (!money(value("mrp"))) return "Enter a valid MRP in rupees.";
  if (!GST.has(value("gst"))) return "Enter a recognised GST percent, such as 5, 12, or 18.";
  const loose = columns.loose >= 0 && looseOn(value("loose"));
  if (!loose) return null;
  const pack = Number(value("units_per_pack"));
  if (!Number.isInteger(pack) || pack < 2 || pack > 999) {
    return "For loose stock, enter tablets per strip as a whole number from 2 to 999.";
  }
  return null;
}

function looseOn(value: string): boolean {
  const text = value.trim().toLowerCase();
  return text === "true" || text === "yes" || text === "1";
}

function whole(value: string): boolean {
  return /^\d+$/.test(value);
}

function money(value: string): boolean {
  return /^\d+(\.\d{1,2})?$/.test(value);
}

function columnIndex(header: string[]): Record<Column, number> {
  const columns: Record<Column, number> = {
    product_id: -1,
    batch_no: -1,
    expiry: -1,
    qty: -1,
    free: -1,
    rate: -1,
    mrp: -1,
    gst: -1,
    loose: -1,
    units_per_pack: -1,
  };
  header.forEach((name, index) => {
    const column = COLUMN_ALIASES[name];
    if (column && columns[column] < 0) columns[column] = index;
  });
  return columns;
}

function normalize(value: string): string {
  return value
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9]/g, "");
}

function split(row: string): string[] {
  return row.split(",").map((cell) => cell.trim());
}
