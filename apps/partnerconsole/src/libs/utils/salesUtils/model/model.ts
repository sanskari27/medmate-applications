import { displayDate } from "@/libs/utils/dateUtils";

export type SaleChannel = "counter" | "online";

export type SaleRow = {
  type?: "sale" | "return";
  number: string;
  patientName: string;
  patientPhone: string;
  tender: string | null;
  tenderReference?: string | null;
  channel: string;
  soldAt: string;
  items?: number;
  payable: string;
};

export type SaleLine = {
  position: number;
  productId: string | null;
  name: string;
  composition: string | null;
  batchNo: string;
  expiry: string;
  qty: number;
  returnedQty: number | null;
  mrp: string | null;
  unitPrice: string | null;
  gst: number | null;
  hsn?: string | null;
  amount: string;
};

export type SaleDocument = {
  number: string;
  channel: string;
  patientName: string;
  patientPhone: string;
  prescribedBy: string | null;
  prescriptionNumber: string | null;
  tender: string | null;
  tenderReference?: string | null;
  soldAt: string;
  subtotal: string;
  discount: string;
  fee: string;
  payable: string;
  extraType: string | null;
  extraValue: string | null;
  extraAmount: string | null;
  lines: SaleLine[];
};

export type SaleReturnLine = {
  position: number;
  billPosition: number;
  productId: string;
  name: string;
  batchNo: string;
  qty: number;
  amount: string;
};

export type SaleReturn = {
  number: string;
  billNumber: string;
  patientName: string;
  patientPhone: string;
  amount: string;
  lines: SaleReturnLine[];
};

export type SaleList = {
  bills: SaleRow[];
  salesThisMonth?: string;
  returnsThisMonth?: string;
  netThisMonth?: string;
};

export type SaleOne = {
  bill: SaleDocument;
};

export type SaleReturnBody = {
  saleReturn: SaleReturn;
};

export function canOpenSales(role: string | null | undefined, permissions: string[] | undefined) {
  return role === "owner" || (permissions ?? []).includes("sales:read");
}

export function canReturnSale(role: string | null | undefined, permissions: string[] | undefined) {
  return role === "owner" || (permissions ?? []).includes("sales:return");
}

export function channelLabel(channel: SaleChannel | string | null | undefined) {
  return channel === "online" ? "Online" : "Counter";
}

export function channelTone(channel: SaleChannel | string | null | undefined) {
  return channel === "online" ? "bg-wash text-mid" : "bg-gray-pill text-muted";
}

export function payLabel(mode: string | null | undefined) {
  if (mode === "cash") return "Cash";
  if (mode === "udhaar") return "Udhaar";
  if (mode === "card") return "Card";
  if (mode === "upi") return "UPI";
  if (mode === "cod") return "Cash on delivery";
  return "—";
}

export function visibleBills(
  rows: SaleRow[],
  query: string,
  channel: string,
  from: string,
  to: string,
) {
  return filterSales(rows, query).filter((row) => {
    if (channel && row.channel !== channel) return false;
    const day = row.soldAt.slice(0, 10);
    if (from && day < from) return false;
    if (to && day > to) return false;
    return true;
  });
}

export function filterSales(rows: SaleRow[], query: string): SaleRow[] {
  const needle = query.trim().toLowerCase();
  if (!needle) return rows;
  return rows.filter((row) =>
    [row.number, row.patientName, row.patientPhone, row.tender ?? "", payLabel(row.tender)].some(
      (value) => value.toLowerCase().includes(needle),
    ),
  );
}

export function inr2(amount: string) {
  const negative = amount.startsWith("-");
  const body = (Math.abs(toPaise(amount)) / 100).toLocaleString("en-IN", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  });
  return negative ? `-₹${body}` : `₹${body}`;
}

export function saleDate(iso: string) {
  return displayDate(iso);
}

export function refundAmount(
  lines: Pick<SaleLine, "position" | "qty" | "unitPrice" | "returnedQty">[],
  extraAmount: string,
  requested: { position: number; qty: number }[],
) {
  const ordered = [...lines].sort((left, right) => left.position - right.position);
  const nets = ordered.map((line) => toPaise(line.unitPrice ?? "0") * line.qty);
  const shares = extraShares(nets, toPaise(extraAmount));
  const payable = new Map(
    ordered.map((line, index) => [line.position, nets[index] - shares[index]]),
  );
  let total = 0;
  for (const request of requested) {
    const line = ordered.find((item) => item.position === request.position);
    if (!line || request.qty < 1) continue;
    total += unitRefund(
      payable.get(line.position) as number,
      line.qty,
      line.returnedQty ?? 0,
      request.qty,
    );
  }
  return fromPaise(total);
}

export function returnDraft(lines: SaleLine[], qty: Record<number, string>, extraAmount: string) {
  const rows = lines.map((line) => {
    const remaining = line.qty - (line.returnedQty ?? 0);
    const raw = qty[line.position] ?? "";
    const parsed = raw === "" ? 0 : /^\d+$/.test(raw) ? Number(raw) : Number.NaN;
    return {
      position: line.position,
      qty: Number.isInteger(parsed) ? parsed : 0,
      ok: Number.isInteger(parsed) && parsed >= 0 && parsed <= remaining,
    };
  });
  const active = rows.filter((row) => row.ok && row.qty > 0);
  const ready = rows.every((row) => row.ok) && active.length > 0;
  return {
    rows,
    ready,
    amount: ready
      ? refundAmount(
          lines,
          extraAmount,
          active.map((row) => ({ position: row.position, qty: row.qty })),
        )
      : "0.00",
  };
}

export function returnBlockReason(
  lines: SaleLine[],
  qty: Record<number, string>,
  extraAmount: string,
): string | null {
  const draft = returnDraft(lines, qty, extraAmount);
  if (draft.ready) return null;
  if (draft.rows.some((row) => !row.ok && (qty[row.position] ?? "").trim() !== "")) {
    return "Return qty is more than sold";
  }
  return "Enter a return quantity";
}

function extraShares(nets: number[], extra: number) {
  const shares = nets.map(() => 0);
  const positive: number[] = [];
  let billNet = 0;
  nets.forEach((net, index) => {
    if (net > 0) {
      positive.push(index);
      billNet += net;
    }
  });
  if (positive.length === 0 || extra === 0) return shares;
  let given = 0;
  for (let index = 0; index < positive.length - 1; index += 1) {
    const line = positive[index];
    const share = divideHalfUp(extra * nets[line], billNet);
    shares[line] = share;
    given += share;
  }
  const last = positive[positive.length - 1];
  shares[last] = extra - given;
  return shares;
}

function unitRefund(linePayable: number, qty: number, already: number, take: number) {
  const base = Math.floor(linePayable / qty);
  const remainder = linePayable - base * qty;
  let sum = 0;
  for (let index = already; index < already + take; index += 1) {
    sum += base + (index < remainder ? 1 : 0);
  }
  return sum;
}

function divideHalfUp(numerator: number, denominator: number) {
  const negative = numerator < 0;
  const value = Math.abs(numerator);
  const base = Math.floor(value / denominator);
  const bump = (value % denominator) * 2 >= denominator ? 1 : 0;
  return negative ? -(base + bump) : base + bump;
}

function toPaise(value: string) {
  const negative = value.startsWith("-");
  const [whole, frac = ""] = value.replace("-", "").split(".");
  const paise = Number(whole) * 100 + Number((frac + "00").slice(0, 2));
  return negative ? -paise : paise;
}

function fromPaise(paise: number) {
  const sign = paise < 0 ? "-" : "";
  const abs = Math.abs(paise);
  return `${sign}${Math.floor(abs / 100)}.${String(abs % 100).padStart(2, "0")}`;
}
