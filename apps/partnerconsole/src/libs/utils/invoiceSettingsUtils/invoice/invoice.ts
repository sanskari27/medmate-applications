export type InvoiceLine = {
  name: string;
  hsn: string;
  batchNo: string;
  expiry: string;
  qty: number;
  looseQty?: number;
  loosePrice?: number;
  looseMrp?: number;
  mrp: number;
  price: number;
  gst: number;
};

export type TaxLine = {
  gst: number;
  taxable: number;
  cgst: number;
  sgst: number;
};

export type InvoiceTotals = {
  gross: number;
  discount: number;
  charges: number;
  taxable: number;
  roundOff: number;
  payable: number;
  exact: boolean;
  savings: number;
  lines: TaxLine[];
};

export type InvoiceAdjustments = {
  charges?: number;
  payable?: number;
};

export const SAMPLE_CUSTOMER = {
  name: "Preview",
  phone: "9886012345",
  doctor: "Dr. Rao",
  address: "14 Residency Road, Bengaluru",
};

export const FOOTER_NOTE = "Thank you — get well soon! Powered by Namma MedMate.";

export const SAMPLE_LINES: InvoiceLine[] = [
  {
    name: "Paracetamol 500mg",
    hsn: "300490",
    batchNo: "PRE-12",
    expiry: "12/2027",
    qty: 2,
    mrp: 30,
    price: 24,
    gst: 12,
  },
  {
    name: "Cetirizine 10mg",
    hsn: "300450",
    batchNo: "PRE-7",
    expiry: "06/2027",
    qty: 1,
    mrp: 18,
    price: 15,
    gst: 5,
  },
];

export function sampleNumber(prefix: string) {
  return `${prefix.trim()}PREVIEW`;
}

export function computeInvoice(
  items: InvoiceLine[],
  discount = 0,
  adjustments: InvoiceAdjustments = {},
): InvoiceTotals {
  const gross = items.reduce((sum, item) => sum + invoiceLineNet(item), 0);
  const mrpTotal = items.reduce((sum, item) => sum + invoiceLineMrp(item), 0);
  const discountApplied = Math.min(Math.max(discount, 0), gross);
  const charges = round2(adjustments.charges ?? 0);
  const net = gross - discountApplied + charges;
  const keptShare = gross > 0 ? (gross - discountApplied) / gross : 1;
  const inclusiveByRate = new Map<number, number>();
  for (const item of items) {
    const lineAfterDiscount = invoiceLineNet(item) * keptShare;
    inclusiveByRate.set(item.gst, (inclusiveByRate.get(item.gst) ?? 0) + lineAfterDiscount);
  }
  const lines: TaxLine[] = [];
  let taxable = 0;
  const slabs = [...inclusiveByRate.entries()].sort((left, right) => left[0] - right[0]);
  for (const [gstRate, inclusiveAmount] of slabs) {
    const tax = inclusiveAmount - inclusiveAmount / (1 + gstRate / 100);
    taxable += inclusiveAmount - tax;
    lines.push({ gst: gstRate, taxable: inclusiveAmount - tax, cgst: tax / 2, sgst: tax / 2 });
  }
  const quoted = adjustments.payable;
  const exact = quoted != null;
  const payable = exact ? round2(quoted) : Math.round(net);
  return {
    gross,
    discount: discountApplied,
    charges,
    taxable,
    roundOff: round2(payable - net),
    payable,
    exact,
    savings: mrpTotal - gross + discountApplied,
    lines,
  };
}

export function invoiceLineNet(item: InvoiceLine): number {
  return item.price * item.qty + (item.loosePrice ?? 0) * (item.looseQty ?? 0);
}

export function invoiceLineMrp(item: InvoiceLine): number {
  return item.mrp * item.qty + (item.looseMrp ?? 0) * (item.looseQty ?? 0);
}

export function round2(value: number) {
  return Math.round((value + Number.EPSILON) * 100) / 100;
}

/** Online bills store the customer payable. The gap above the medicine net is delivery and fees. */
export function onlineAdjustments(
  subtotal: string | null,
  discount: string | null,
  payable: string | null,
) {
  const merchandise = Number(subtotal ?? 0);
  const off = Number(discount ?? 0);
  const due = round2(Number(payable ?? 0));
  return {
    discount: off,
    charges: round2(due - (merchandise - off)),
    payable: due,
  };
}

export function formatInr(value: number) {
  return `₹${Math.round(value).toLocaleString("en-IN")}`;
}

export function formatInr2(value: number) {
  return `₹${value.toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
}

export function formatWhen(timestamp: number) {
  return new Date(timestamp).toLocaleString("en-IN", {
    day: "2-digit",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}
