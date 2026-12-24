import type { LineBody, PrepLine } from "@/libs/utils/prep/model";

export type DraftLine = {
  key: string;
  productId: string;
  productName: string;
  batchNo: string;
  expiry: string;
  qty: string;
  free: string;
  rate: string;
  mrp: string;
  gst: string;
};

function moneyText(value: string): string | null {
  if (!value) return null;
  const [whole, frac = ""] = value.split(".");
  return `${whole}.${(frac + "00").slice(0, 2)}`;
}

export function fromServer(line: PrepLine): DraftLine {
  return {
    key: `saved-${line.position}-${line.productId}`,
    productId: line.productId,
    productName: line.productName,
    batchNo: line.batchNo ?? "",
    expiry: line.expiry ?? "",
    qty: line.qty == null ? "" : String(line.qty),
    free: line.free == null ? "" : String(line.free),
    rate: line.rate == null ? "" : String(line.rate),
    mrp: line.mrp == null ? "" : String(line.mrp),
    gst: line.gst == null ? "" : String(line.gst),
  };
}

export function bodyOf(lines: DraftLine[]): LineBody[] {
  return lines.map((line) => ({
    productId: line.productId,
    productName: line.productName,
    batchNo: line.batchNo.trim() || null,
    expiry: line.expiry || null,
    qty: line.qty === "" ? null : Number(line.qty),
    free: line.free === "" ? null : Number(line.free),
    rate: moneyText(line.rate),
    mrp: moneyText(line.mrp),
    gst: line.gst === "" ? null : Number(line.gst),
  }));
}

export function validate(lines: DraftLine[]): string | null {
  const seen = new Set<string>();
  for (let index = 0; index < lines.length; index += 1) {
    const line = lines[index];
    const row = index + 1;
    const batch = line.batchNo.trim();
    if (batch.length > 40) return `Row ${row}: Batch number is not valid`;
    if (line.expiry && !/^\d{4}-(0[1-9]|1[0-2])$/.test(line.expiry))
      return `Row ${row}: Expiry is not valid`;
    if (line.qty && !/^\d+$/.test(line.qty)) return `Row ${row}: Quantity must be a whole number`;
    if (line.free && !/^\d+$/.test(line.free)) return `Row ${row}: Quantity must be a whole number`;
    if (line.rate && !/^(?:\d+|\d+\.\d{1,2})$/.test(line.rate))
      return `Row ${row}: Rate is not valid`;
    if (line.mrp && !/^(?:\d+|\d+\.\d{1,2})$/.test(line.mrp)) return `Row ${row}: MRP is not valid`;
    if (line.gst && !["0", "5", "12", "18"].includes(line.gst)) {
      return `Row ${row}: GST percent is not recognised`;
    }
    const key = `${line.productId}\n${batch}`;
    if (seen.has(key)) return "This product and batch is already on the list";
    seen.add(key);
  }
  return null;
}

export function exportProblem(lines: DraftLine[]): string | null {
  if (lines.length === 0) return "Add at least one row";
  const shape = validate(lines);
  if (shape) return shape;
  for (let index = 0; index < lines.length; index += 1) {
    const line = lines[index];
    const row = index + 1;
    if (!line.batchNo.trim()) return `Row ${row}: Batch number is required`;
    if (!line.expiry) return `Row ${row}: Expiry is not valid`;
    if (line.qty === "" || line.free === "") return `Row ${row}: Quantity must be a whole number`;
    if (Number(line.qty) === 0 && Number(line.free) === 0)
      return `Row ${row}: Add at least one unit`;
    if (!line.rate) return `Row ${row}: Rate is not valid`;
    if (!line.mrp) return `Row ${row}: MRP is not valid`;
    if (!line.gst) return `Row ${row}: GST percent is not recognised`;
  }
  return null;
}

export function focusRow(detail: string) {
  const match = /^Row (\d+)/.exec(detail);
  if (!match) return;
  const row = document.getElementById(`prep-row-${match[1]}`);
  if (typeof row?.scrollIntoView === "function") row.scrollIntoView({ block: "center" });
  const field = row?.querySelector("input, select");
  if (field instanceof HTMLElement) field.focus();
}

export function faultRow(detail: string | null) {
  const match = detail ? /^Row (\d+)/.exec(detail) : null;
  return match ? Number(match[1]) : 0;
}
